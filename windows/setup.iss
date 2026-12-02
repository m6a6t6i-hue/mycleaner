#ifndef MyVersion
#define MyVersion "0.5.3"
#endif
[Setup]
AppId={{CD29D33D-9AE0-409A-82F9-03DCB503F252}
AppName=Mylean
AppVersion={#MyVersion}
DefaultDirName={localappdata}\Programs\Mylean
DefaultGroupName=Mylean
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
OutputDir=..\out
OutputBaseFilename=Myleaner-Setup
Compression=lzma2
SolidCompression=yes
UninstallDisplayIcon={app}\Myleaner.exe
SetupIconFile=mylean.ico
WizardStyle=modern
[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"
Name: "polish"; MessagesFile: "compiler:Languages\Polish.isl"
[Files]
Source: "..\out\Myleaner.exe"; DestDir: "{app}"; Flags: ignoreversion
Source: "..\out\licenses\*"; DestDir: "{app}\licenses"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "{tmp}\mylean-tsk\*"; DestDir: "{app}\recovery\sleuthkit"; Flags: external ignoreversion recursesubdirs createallsubdirs
Source: "{tmp}\mylean-photo\*"; DestDir: "{app}\recovery\photorec"; Flags: external ignoreversion recursesubdirs createallsubdirs
[Icons]
Name: "{autoprograms}\Mylean"; Filename: "{app}\Myleaner.exe"
[Run]
Filename: "{app}\Myleaner.exe"; Description: "{cm:LaunchProgram,Mylean}"; Flags: nowait postinstall skipifsilent
[Code]
var Downloads: TDownloadWizardPage;
procedure InitializeWizard;
begin
  Downloads := CreateDownloadPage('Recovery components', 'Downloading verified recovery components', nil);
end;
function ExtractZip(FileName, Destination: String): Boolean;
var ExitCode: Integer; Params: String;
begin
  ForceDirectories(Destination);
  StringChangeEx(FileName, Chr(39), Chr(39) + Chr(39), True);
  StringChangeEx(Destination, Chr(39), Chr(39) + Chr(39), True);
  Params := '-NoProfile -NonInteractive -Command "Expand-Archive -ErrorAction Stop -LiteralPath ' + Chr(39) + FileName + Chr(39) + ' -DestinationPath ' + Chr(39) + Destination + Chr(39) + ' -Force"';
  Result := Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'), Params, '', SW_HIDE, ewWaitUntilTerminated, ExitCode) and (ExitCode = 0);
end;
function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  Result := '';
  Downloads.Clear;
  Downloads.Add('https://github.com/sleuthkit/sleuthkit/releases/download/sleuthkit-4.15.0/sleuthkit-4.15.0-win32.zip', 'mylean-tsk.zip', 'c2ebab8105b893d97bd8ce35b88e01985e2a106efc97f03adf95840a631b20ce');
  Downloads.Add('https://www.cgsecurity.org/testdisk-7.2.win64.zip', 'mylean-photo.zip', 'e97e203ce77b6b1a3a37d01beccf069dc6c4632b579ffbb82ae739cdda229f38');
  Downloads.Show;
  try
    try
      Downloads.Download;
      if not ExtractZip(ExpandConstant('{tmp}\mylean-tsk.zip'), ExpandConstant('{tmp}\mylean-tsk')) then RaiseException('Cannot extract recovery components.');
      if not ExtractZip(ExpandConstant('{tmp}\mylean-photo.zip'), ExpandConstant('{tmp}\mylean-photo')) then RaiseException('Cannot extract recovery components.');
      if not FileExists(ExpandConstant('{tmp}\mylean-tsk\sleuthkit-4.15.0-win32\bin\fls.exe')) or not FileExists(ExpandConstant('{tmp}\mylean-tsk\sleuthkit-4.15.0-win32\bin\icat.exe')) or not FileExists(ExpandConstant('{tmp}\mylean-photo\testdisk-7.2\photorec_win.exe')) then RaiseException('Missing recovery components.');
    except
      Result := GetExceptionMessage;
    end;
  finally
    Downloads.Hide;
  end;
end;
