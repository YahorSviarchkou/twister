; The installer of the Windows app for one user, without administrator rights (tw-docs/adr/0011). The Gradle task
; `installer` compiles it and passes AppVersion, AppImage and OutputDir.

[Setup]
; Identifies the installation to later versions: never change it. The legacy app has none and is called Twister too.
AppId={{6E0F2C0B-3C52-4B0E-9D0F-6B1C7C1F2A11}
AppName=Twister
AppVersion={#AppVersion}
AppPublisher=Twister
VersionInfoVersion={#AppVersion}
; Not "Twister", where the legacy installer puts its app and its database. The data of this app is in
; %LOCALAPPDATA%\Twister, which the installer never touches.
DefaultDirName={localappdata}\Programs\Twister Desktop
DisableDirPage=yes
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
; The first Windows that reads the code page from the manifest of Twister.exe.
MinVersion=10.0.18362
; A running app is closed as by its own close button, so it still makes its copy of the database.
CloseApplications=yes
RestartApplications=no
SetupIconFile=twister.ico
UninstallDisplayIcon={app}\Twister.exe
UninstallDisplayName=Twister
OutputDir={#OutputDir}
OutputBaseFilename=Twister-{#AppVersion}-setup
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
ShowLanguageDialog=auto

[Languages]
Name: "en"; MessagesFile: "compiler:Default.isl"
Name: "ru"; MessagesFile: "compiler:Languages\Russian.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"

[InstallDelete]
; The jars carry their version in the name, so those of the version before would stay.
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"
Type: filesandordirs; Name: "{app}\licenses"

[Files]
Source: "{#AppImage}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\Twister"; Filename: "{app}\Twister.exe"
Name: "{autodesktop}\Twister"; Filename: "{app}\Twister.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\Twister.exe"; Description: "{cm:LaunchProgram,Twister}"; Flags: nowait postinstall skipifsilent
