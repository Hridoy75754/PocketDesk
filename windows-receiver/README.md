# Windows receiver

Milestone 1: protocol parsing and mouse injection in a console host. **No network connection yet**, so the phone cannot connect. Mouse behaviour on a real PC is unverified.

## Test on Windows 11
1. In GitHub, open Actions, pick the latest successful run and download the `PocketDesk-receiver` artifact.
2. Unzip it and run `Receiver.App.exe`. It is unsigned, so SmartScreen may warn.
3. Follow the on-screen steps: scroll, square movement, right click, left click, drag selection.

`Receiver.App.exe --stdin` reads one protocol message per line.

## Build
```
dotnet test windows-receiver/PocketDesk.slnx
```
