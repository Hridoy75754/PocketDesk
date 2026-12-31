; Build: ISCC /DAppVersion=1.2.3 /DSource=<published exe> PocketDesk.iss
#ifndef AppVersion
  #define AppVersion "0.0.0"
#endif

[Setup]
AppId={{7C1E5B8A-4D2F-4E6B-9A31-5F0D8C2B7E14}
AppName=PocketDesk
AppVersion={#AppVersion}
AppPublisher=PocketDesk
DefaultDirName={autopf}\PocketDesk
DisableProgramGroupPage=yes
PrivilegesRequired=admin
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputBaseFilename=PocketDesk-Setup
UninstallDisplayIcon={app}\PocketDesk.exe
SetupIconFile=..\Receiver.Desktop\app.ico
Compression=lzma2
SolidCompression=yes
WizardStyle=modern

[Tasks]
Name: "desktopicon"; Description: "Create a desktop shortcut"
Name: "startup"; Description: "Start PocketDesk when Windows starts"; Flags: unchecked

[Files]
Source: "{#Source}"; DestDir: "{app}"; DestName: "PocketDesk.exe"; Flags: ignoreversion

[Icons]
Name: "{autoprograms}\PocketDesk"; Filename: "{app}\PocketDesk.exe"
Name: "{autodesktop}\PocketDesk"; Filename: "{app}\PocketDesk.exe"; Tasks: desktopicon
Name: "{commonstartup}\PocketDesk"; Filename: "{app}\PocketDesk.exe"; Tasks: startup

[Run]
; Allow only devices on the local network, on networks marked Private.
Filename: "{sys}\netsh.exe"; Parameters: "advfirewall firewall delete rule name=PocketDesk"; Flags: runhidden
Filename: "{sys}\netsh.exe"; Parameters: "advfirewall firewall add rule name=PocketDesk dir=in action=allow program=""{app}\PocketDesk.exe"" protocol=TCP localport=47800 profile=private remoteip=localsubnet"; Flags: runhidden
Filename: "{app}\PocketDesk.exe"; Description: "Start PocketDesk now"; Flags: nowait postinstall skipifsilent

[UninstallRun]
Filename: "{sys}\netsh.exe"; Parameters: "advfirewall firewall delete rule name=PocketDesk"; Flags: runhidden; RunOnceId: "firewall"
