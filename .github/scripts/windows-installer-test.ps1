# Installs the app for the current user, runs it, installs it again over the running app, runs it on the same data and
# uninstalls it. For a throwaway machine such as a CI runner: it changes the profile of whoever runs it.
#   windows-installer-test.ps1 -Setup <setup file> -Work <empty folder>
param(
    [Parameter(Mandatory)] [string] $Setup,
    [Parameter(Mandatory)] [string] $Work
)
$ErrorActionPreference = 'Stop'

if (-not $env:CI) { throw 'This installs the app into your own profile. Set CI=true if you mean it.' }

$app = Join-Path $env:LOCALAPPDATA 'Programs\Twister Desktop'
$shortcut = Join-Path ([Environment]::GetFolderPath('Programs')) 'Twister.lnk'
# % and letters outside the code page of the system, as a user name may have them.
$data = Join-Path $Work ('100% ' + [string]::Join('', (0x10D2, 0x10D8, 0x10DD | ForEach-Object { [char]$_ })))
$database = Join-Path $data 'Twister\twister.db'
$smokeTest = Join-Path $PSScriptRoot 'windows-smoke-test.ps1'

function Invoke-Setup([string] $file, [string] $log) {
    $arguments = '/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', "/LOG=`"$log`""
    $setup = Start-Process -FilePath $file -ArgumentList $arguments -PassThru -Wait
    if ($setup.ExitCode -ne 0) {
        if (Test-Path $log) { Get-Content $log | Select-Object -Last 60 | Write-Host }
        throw "$file ended with code $($setup.ExitCode)"
    }
}

function Get-ExitCopy {
    Get-ChildItem -LiteralPath (Join-Path $data 'Twister\backups') -Filter '*-exit.db' |
        Sort-Object Name | Select-Object -Last 1 -ExpandProperty Name
}

New-Item -ItemType Directory -Force $Work | Out-Null

Write-Host '== Install and start on an empty data folder'
Invoke-Setup $Setup (Join-Path $Work 'install.log')
if (-not (Test-Path -LiteralPath $shortcut)) { throw 'There is no shortcut in the start menu' }
& $smokeTest -App $app -Data $data

Write-Host '== Start from a folder with letters outside the code page'
$foreign = Join-Path $data 'program'
Copy-Item -Recurse -LiteralPath $app $foreign
& $smokeTest -App $foreign -Data $data
$unpacked = @(Get-Item "$env:TEMP\sqlite-*", "$env:USERPROFILE\.openjfx" -ErrorAction SilentlyContinue)
if ($unpacked) { throw "Libraries were unpacked into the profile: $unpacked" }

Write-Host '== A failed upgrade leaves the version before'
$lock = [IO.File]::Open((Join-Path $app 'app\Twister.cfg'), 'Open', 'Read', 'None')
try {
    $failed = Start-Process -FilePath $Setup -ArgumentList '/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART' -PassThru -Wait
} finally {
    $lock.Dispose()
}
if ($failed.ExitCode -eq 0) { throw 'The upgrade succeeded although a file was in use' }
& $smokeTest -App $app -Data $data

Write-Host '== Finish what a setup that was cut off has left'
New-Item -ItemType Directory (Join-Path $app 'previous') | Out-Null
Move-Item (Join-Path $app 'app') (Join-Path $app 'previous\app')
Invoke-Setup $Setup (Join-Path $Work 'repair.log')
if (Test-Path (Join-Path $app 'previous')) { throw 'The version before was not removed' }
& $smokeTest -App $app -Data $data

Write-Host '== Install over the running app'
$stale = Join-Path $app 'app\old-version.jar'
Set-Content -LiteralPath $stale 'a jar of an earlier version'
$created = (Get-Item -LiteralPath $database).CreationTimeUtc
$copyBefore = Get-ExitCopy
$running = & $smokeTest -App $app -Data $data -KeepRunning
Invoke-Setup $Setup (Join-Path $Work 'upgrade.log')
if (Get-Process -Id $running -ErrorAction SilentlyContinue) { throw 'The running app was not closed' }
# One copy a day is kept, the newest, so their number says nothing.
if (-not ((Get-ExitCopy) -gt $copyBefore)) { throw 'The closed app made no copy of its database' }
if (Test-Path -LiteralPath $stale) { throw 'A file of the earlier version stayed' }
& $smokeTest -App $app -Data $data
if ((Get-Item -LiteralPath $database).CreationTimeUtc -ne $created) { throw 'The database was created anew' }

Write-Host '== Uninstall'
Invoke-Setup (Join-Path $app 'unins000.exe') (Join-Path $Work 'uninstall.log')
if (Test-Path -LiteralPath $app) { throw 'The app is still there' }
if (-not (Test-Path -LiteralPath $database)) { throw 'The data was removed' }
Write-Host 'The installer works'
