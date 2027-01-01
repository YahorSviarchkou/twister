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
; The Restart Manager gives up on the launcher of jpackage, a second process without a window. See CloseApp below.
CloseApplications=no
SetupIconFile=twister.ico
UninstallDisplayIcon={app}\Twister.exe
UninstallDisplayName=Twister
; One setup at a time, as both would move the same folders.
SetupMutex=TwisterDesktopSetup
OutputDir={#OutputDir}
OutputBaseFilename=Twister-{#AppVersion}-setup
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
ShowLanguageDialog=auto

[Languages]
Name: "en"; MessagesFile: "compiler:Default.isl"
Name: "ru"; MessagesFile: "compiler:Languages\Russian.isl"

[CustomMessages]
en.StillRunning=Twister is still running. Finish what is open in it, close it and run this setup again.
ru.StillRunning=Twister ещё работает. Закончите в нём начатое, закройте его и запустите установку снова.
en.FilesInUse=Another program is using the files of Twister. Close it or restart the computer, then run this setup again. Nothing has been changed.
ru.FilesInUse=Файлы Twister заняты другой программой. Закройте её или перезагрузите компьютер и запустите установку снова. Ничего не изменилось.

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"

[Files]
Source: "{#AppImage}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\Twister"; Filename: "{app}\Twister.exe"
Name: "{autodesktop}\Twister"; Filename: "{app}\Twister.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\Twister.exe"; Description: "{cm:LaunchProgram,Twister}"; Flags: nowait postinstall skipifsilent

[Code]
{ Closes the app as its own close button does and waits for it to end, as it still makes its copy of the database then.
  Never by force. An app with an open dialog does not close. }
function CloseApp(): Boolean;
var
  Exe, Script: String;
  ExitCode: Integer;
begin
  Exe := ExpandConstant('{app}\Twister.exe');
  if not FileExists(Exe) then
  begin
    Result := True;
    Exit;
  end;
  StringChangeEx(Exe, '''', '''''', True);
  Script := '$exe = ''' + Exe + '''; ' +
    'function running { @(Get-Process Twister -ErrorAction SilentlyContinue | Where-Object { $_.Path -eq $exe }) }; ' +
    'running | ForEach-Object { [void] $_.CloseMainWindow() }; ' +
    '$end = (Get-Date).AddSeconds(60); ' +
    'while ((running).Count -gt 0) { if ((Get-Date) -gt $end) { exit 1 }; Start-Sleep -Milliseconds 300 }; ' +
    'exit 0';
  Result := Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'),
    '-NoProfile -NonInteractive -Command "' + Script + '"', '', SW_HIDE, ewWaitUntilTerminated, ExitCode)
    and (ExitCode = 0);
end;

{ An upgrade first moves the version before aside: its jars have other names and would stay, and Setup cannot undo what
  it replaces or deletes. It comes back when the installation fails or is cancelled, or with the next setup when the
  computer went off. It also cannot be started meanwhile. }
const
  PartCount = 4;

var
  Installed: Boolean;

function Part(Index: Integer): String;
begin
  case Index of
    0: Result := 'Twister.exe';
    1: Result := 'app';
    2: Result := 'runtime';
  else
    Result := 'licenses';
  end;
end;

function Previous(): String;
begin
  Result := ExpandConstant('{app}\previous');
end;

function Exists(const Path: String): Boolean;
begin
  Result := FileExists(Path) or DirExists(Path);
end;

{ Only what was moved, so it also undoes a move that stopped half way. }
procedure RestorePrevious();
var
  Index: Integer;
  Current, Saved: String;
begin
  for Index := 0 to PartCount - 1 do
  begin
    Current := ExpandConstant('{app}\') + Part(Index);
    Saved := Previous() + '\' + Part(Index);
    if Exists(Saved) then
    begin
      if DirExists(Current) then
        DelTree(Current, True, True, True)
      else
        DeleteFile(Current);
      if not RenameFile(Saved, Current) then
        Log('Could not restore ' + Current);
    end;
  end;
  RemoveDir(Previous());
end;

function MovePrevious(): Boolean;
var
  Index: Integer;
  Current: String;
begin
  Result := True;
  for Index := 0 to PartCount - 1 do
  begin
    Current := ExpandConstant('{app}\') + Part(Index);
    if Result and Exists(Current) then
      Result := ForceDirectories(Previous()) and RenameFile(Current, Previous() + '\' + Part(Index));
  end;
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  Result := '';
  if not CloseApp() then
  begin
    Result := CustomMessage('StillRunning');
    Exit;
  end;
  { Left by a setup that was cut off. }
  RestorePrevious();
  if not MovePrevious() then
  begin
    RestorePrevious();
    Result := CustomMessage('FilesInUse');
  end;
end;

procedure CurStepChanged(CurStep: TSetupStep);
var
  Replaced: String;
begin
  if CurStep = ssPostInstall then
  begin
    Installed := True;
    { Under another name first: if a file of it cannot be deleted, a later setup must not bring it back. }
    Replaced := ExpandConstant('{app}\replaced');
    DelTree(Replaced, True, True, True);
    if RenameFile(Previous(), Replaced) then
      DelTree(Replaced, True, True, True);
  end;
end;

procedure DeinitializeSetup();
begin
  { Without a folder the setup ended before it came to PrepareToInstall. }
  if not Installed and (WizardForm <> nil) then
    if (WizardDirValue() <> '') and DirExists(WizardDirValue() + '\previous') then
      RestorePrevious();
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
begin
  if CurUninstallStep = usPostUninstall then
  begin
    DelTree(ExpandConstant('{app}\previous'), True, True, True);
    DelTree(ExpandConstant('{app}\replaced'), True, True, True);
    RemoveDir(ExpandConstant('{app}'));
  end;
end;

function InitializeUninstall(): Boolean;
begin
  Result := CloseApp();
  if not Result then
    SuppressibleMsgBox(CustomMessage('StillRunning'), mbError, MB_OK, IDOK);
end;
