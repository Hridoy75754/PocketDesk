# Roadmap

Each milestone is committed separately. "Done" means the exit check passed. Anything needing a real phone or PC stays "unverified" until the owner tests it.

| # | Milestone | Deliverable | Exit check |
|---|---|---|---|
| 0 | Foundation | Structure, spec, architecture, roadmap | Owner review |
| 1 | Receiver core | Solution, protocol parsing, input interface, `SendInput` mouse, console host | CI builds and unit tests pass on `windows-latest`; manual mouse test |
| 2 | Text insertion | Unicode injection, key commands | Bengali and emoji checked in Notepad, Word, Chrome, VS Code, Windows Terminal |
| 3 | Security and pairing | TLS, pairing, trusted devices, discovery | Automated pairing and rejection tests |
| 4 | Android shell | Theme, five screens, connect by manual IP | CI produces a debug APK; connects on a device |
| 5 | Keyboard | Phone's own IME (including its voice typing), commit and diff engine | Redmi Keyboard and Gboard checklist |
| 6 | Mouse | Gestures, coalescing, sensitivity | Gesture unit tests and device checklist |
| 7 | Connectivity | QR, discovery, reconnect, USB tethering guide | Wi-Fi and USB checklist |
| 8 | Release | Tray UI, installer, animations, latency report | Clean install on Windows 11; measured results published |

Text insertion comes early because it carries the highest risk. The owner asked for the keyboard before the mouse.
