# Starts the packaged app on an empty data folder, closes its window as a user would and checks that it ended well.
#   windows-smoke-test.ps1 -App <folder with Twister.exe> -Data <folder that stands for the local app data>
# With -KeepRunning it only waits for the window and returns the id of the process.
param(
    [Parameter(Mandatory)] [string] $App,
    [Parameter(Mandatory)] [string] $Data,
    [int] $TimeoutSeconds = 120,
    [switch] $KeepRunning
)
$ErrorActionPreference = 'Stop'

New-Item -ItemType Directory -Force $Data | Out-Null
$log = Join-Path $Data 'Twister\logs\twister.log'
if (Test-Path -LiteralPath $log) { Remove-Item -LiteralPath $log }
$before = $env:LOCALAPPDATA
$env:LOCALAPPDATA = $Data
try {
    $process = Start-Process -FilePath (Join-Path $App 'Twister.exe') -PassThru
} finally {
    $env:LOCALAPPDATA = $before
}

function Stop-WithLog([string] $reason) {
    Get-ChildItem -LiteralPath $Data -Recurse -Filter '*.log' | ForEach-Object {
        Write-Host "--- $($_.FullName)"
        Get-Content -LiteralPath $_.FullName -Encoding UTF8 | Select-Object -Last 80 | Write-Host
    }
    if (-not $process.HasExited) { taskkill /PID $process.Id /T /F | Out-Null }
    throw $reason
}

# The launcher may run the program in a child process of the same name, so the window can belong to either.
function Get-AppProcess {
    Get-CimInstance Win32_Process -Filter "ProcessId = $($process.Id) OR ParentProcessId = $($process.Id)" |
        ForEach-Object { Get-Process -Id $_.ProcessId -ErrorAction SilentlyContinue }
}

# The splash window has the same title but no title bar. Closing it does not end the app, which then opens its main one.
Add-Type -Namespace SmokeTest -Name User32 -MemberDefinition @'
[DllImport("user32.dll")] public static extern int GetWindowLong(IntPtr window, int index);
'@
function Test-MainWindow($candidate) {
    $style = -16
    $caption = 0x00C00000
    $candidate.MainWindowHandle -ne 0 -and
        ([SmokeTest.User32]::GetWindowLong($candidate.MainWindowHandle, $style) -band $caption) -eq $caption
}

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$started = $false
while (-not $started) {
    if ($process.HasExited) { Stop-WithLog "The app ended by itself with code $($process.ExitCode)" }
    if ((Get-Date) -gt $deadline) { Stop-WithLog 'The app did not start in time' }
    Start-Sleep -Milliseconds 500
    $started = (Test-Path -LiteralPath $log) -and
        (Select-String -LiteralPath $log -Pattern 'Started \w+ in [\d.]+ seconds' -Quiet)
}
$window = $null
while (-not $window) {
    if ($process.HasExited) { Stop-WithLog "The app ended by itself with code $($process.ExitCode)" }
    if ((Get-Date) -gt $deadline) { Stop-WithLog 'The app does not show its main window' }
    Start-Sleep -Milliseconds 500
    $window = Get-AppProcess | Where-Object { Test-MainWindow $_ } | Select-Object -First 1
}
# Time for what fails right after the window has opened.
Start-Sleep -Seconds 3
Write-Host "Window: $($window.MainWindowTitle)"
if ($KeepRunning) { return $window.Id }
$window.CloseMainWindow() | Out-Null
if (-not $process.WaitForExit(60000)) { Stop-WithLog 'The app did not end after its window was closed' }
if ($process.ExitCode -ne 0) { Stop-WithLog "The app ended with code $($process.ExitCode)" }

$errors = Select-String -LiteralPath $log -Pattern ' ERROR ', 'Unsupported JavaFX configuration'
if ($errors) { Stop-WithLog "The log has errors: $($errors[0].Line)" }
if (-not (Test-Path -LiteralPath (Join-Path $Data 'Twister\twister.db'))) { Stop-WithLog 'There is no database' }
Write-Host 'The app started and ended well'
