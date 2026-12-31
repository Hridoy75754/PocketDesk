# Windows receiver

Milestones 1-2: protocol parsing, mouse and Unicode text injection in a console host. **No network connection yet**, so the phone cannot connect. Mouse and typing behaviour on a real PC are unverified.

## Test on Windows 11
1. In GitHub, open Actions, pick the latest successful run and download the `PocketDesk-receiver` artifact.
2. Unzip it and run `Receiver.App.exe`. It is unsigned, so SmartScreen may warn.
3. Choose 1 (typing, in Notepad) or 2 (mouse) and follow the on-screen steps.

`Receiver.App.exe --stdin` reads one protocol message per line.

## Build
```
dotnet test windows-receiver/PocketDesk.slnx
```
