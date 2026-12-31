# Windows receiver

Console host with TLS pairing, mouse and Unicode text injection. **Unverified on a real PC.**

1. Download `PocketDesk-receiver` from Actions and run `Receiver.App.exe`. Allow it on **Private** networks only.
2. On the phone, enter one of the shown IP addresses, compare the Security ID, then type the code.

For USB tethering, if the new network shows as Public, set it to Private in Windows settings. While tethered the PC may use the phone's mobile data.

`--test` runs the local typing and mouse test; `--stdin` reads protocol messages. Neither opens a port.

Build: `dotnet test windows-receiver/PocketDesk.slnx`
