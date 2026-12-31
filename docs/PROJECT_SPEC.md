# Project specification

## Goal
Turn an Android phone into a fast, smooth, easy-to-use Windows 11 mouse, touchpad and keyboard over Wi-Fi and USB tethering.

## Stack
- Android: Kotlin, Jetpack Compose, Material 3
- Windows receiver: C# and .NET; mouse input through `SendInput`
- Transport: persistent WebSocket
- USB: network transport over USB tethering. Direct USB HID is **not** claimed.
- GitHub monorepo with GitHub Actions CI

## Keyboard
- Use the phone's native IME through a real text field (Gboard, Redmi Keyboard and others).
- Bengali Unicode, English, emoji, suggestions, autocorrect, voice typing where the IME supports it, punctuation, cursor editing, backspace, enter, copy and paste.
- Preserve IME composition and committed text; handle Bengali conjuncts and Unicode correctly.
- Never send Bengali as individual physical key presses.
- Use a reliable Windows text insertion strategy and test it in common applications.

## Mouse
One-finger movement, tap to click, double-click, two-finger right-click, two-finger scroll, drag and drop, adjustable sensitivity, smooth movement. Coalesce high-frequency pointer events without losing clicks or button transitions.

## Connection
LAN discovery, QR/code pairing, manual IP fallback, persistent WebSocket, automatic reconnect, USB tethering with clear setup steps, secure pairing, trusted devices, disconnect controls. No public internet exposure by default.

## Design
Premium dark navy/black with blue and violet accents, polished animation, simple icons, large touch targets, beginner-friendly navigation. Screens: Home, Mouse, Keyboard, Connection, Settings. Main actions obvious, setup simple.

## Windows receiver
Lightweight background app, simple connection status, secure pairing, mouse and keyboard input, Unicode text insertion, start/stop, Windows 11 support, installer.

## Performance
Minimise latency, keep the UI thread unblocked, process events efficiently over persistent connections, avoid unnecessary allocations and requests, measure real end-to-end latency. Never promise zero latency; report measured results.

## Testing
Bengali and English typing, emoji, cursor movement, clicking, scrolling, reconnect, Wi-Fi, USB tethering, latency. Automated tests where possible plus a manual device checklist.

## Repository rules
Inspect before changing. Work on a feature branch. Commit each working milestone. Build and test in GitHub Actions. Never expose secrets. Document all setup steps. Ask before destructive changes. Never claim untested features are complete.
