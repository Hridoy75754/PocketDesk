# Architecture (proposed, awaiting review)

## Overview
```
Android app                                   Windows receiver (tray app)
UI (Compose) -> gesture / text engines        TLS WebSocket server (Kestrel)
             -> send queue  ===== wss =====>   -> auth -> dispatcher
             <- acks, status <=============    -> input injector (SendInput)
```
The phone is always the client. The receiver is a per-user tray app, not a Windows service, because a service cannot inject input into the user's desktop.

## Components
| Android module | Role |
|---|---|
| `ui` | Home, Mouse, Keyboard, Connection, Settings |
| `gesture` | Touch to pointer, click, scroll, drag |
| `text` | IME text field and edit diffing |
| `net` | Discovery, pairing, WebSocket (OkHttp), reconnect |
| `store` | Trusted PCs; tokens protected by Android Keystore |

| Receiver project | Role |
|---|---|
| `Receiver.Core` | Protocol, sessions, pairing; platform-neutral and unit tested |
| `Receiver.Input` | `SendInput` wrapper behind an interface |
| `Receiver.App` | Tray icon, status, start/stop, QR code |

Targets: .NET 10, Android minSdk 26.

## Protocol
See [`shared/protocol.md`](../shared/protocol.md). Versioned JSON messages for v1; a binary pointer frame only if measurements show a need.

## Pointer pipeline
- Movement deltas accumulate and flush about every 8 ms; fractions are carried over.
- A button or scroll event first flushes pending movement, so order is preserved. Button events are never merged or dropped.
- On disconnect or heartbeat timeout the receiver releases every held button and key.
- Windows pointer speed and acceleration affect relative movement; sensitivity must be tuned with that in mind.

## Text pipeline
- **Default: send committed text.** Composing text stays visible on the phone and is sent when the IME commits it. This avoids rewriting half-formed Bengali words on the PC.
- **Optional live mode:** send diffs while composing. Experimental, because Backspace removes a whole grapheme in some Windows apps and a single code point in others.
- Primary insertion: `SendInput` with `KEYEVENTF_UNICODE`, one event pair per UTF-16 code unit, surrogate halves kept in one batch.
- Fallback per app: clipboard paste, off by default, restoring the previous plain-text clipboard. Rich clipboard content may not be restorable.
- Enter, Backspace, arrows, Ctrl+C/V are sent as key commands.
- Moving the cursor inside the phone field does not move the PC cursor; the keyboard screen has separate PC arrow keys.

## Discovery and connection
- UDP probe broadcast on every active interface; receivers reply with name, port and certificate fingerprint. Replies are hints only and are not trusted.
- Fallback: manual IP and port.
- Reconnect with exponential backoff (0.5 s to 10 s) and a heartbeat.

## Security
- TLS with a self-signed certificate generated on first run; the phone pins its SHA-256 fingerprint.
- QR pairing carries address, fingerprint and a one-time code that expires in 2 minutes, with limited attempts.
- Manual pairing: the user compares 16 hex characters of the fingerprint on both screens before entering the code.
- After pairing the device gets a random token; the PC stores only its hash. Devices can be revoked.
- The receiver accepts only private-network source addresses and adds a firewall rule for local use. No port forwarding, no relay, no cloud.
- Typed text is never logged.

## USB tethering
Turn on USB tethering on the phone; Windows gets a network adapter and the same protocol runs over it. Points to verify on real devices:
- The subnet varies between phones, so use discovery or manual IP.
- Windows may mark the adapter as a Public network, which can block the receiver.
- The PC may use the phone's mobile data for internet while tethered. The setup screen must warn about this.

## Known Windows limits
- A non-elevated receiver cannot control apps running as administrator.
- UAC prompts and the lock screen cannot be controlled.
- Some games and apps ignore injected input.

## Latency measurement
1. Round trip: ping/pong timestamps.
2. Receive-to-inject time on the PC.
3. True touch-to-screen: high-speed camera, manual.

Report median and 95th percentile per transport, with device and network noted.

## Open decisions for review
1. Committed-text default, or live typing by default?
2. Run the receiver non-elevated (recommended), accepting the administrator-app limit?
3. Installer: Inno Setup (proposed).
