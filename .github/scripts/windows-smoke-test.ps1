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

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
$started = $false
while (-not $started) {
    if ($process.HasExited) { Stop-WithLog "The app ended by itself with code $($process.ExitCode)" }
    if ((Get-Date) -gt $deadline) { Stop-WithLog 'The app did not start in time' }
    Start-Sleep -Milliseconds 500
    $started = (Test-Path -LiteralPath $log) -and
        (Select-String -LiteralPath $log -Pattern 'Started \w+ in [\d.]+ seconds' -Quiet)
}
# The splash window closes and the main one opens.
Start-Sleep -Seconds 5
$window = Get-AppProcess | Where-Object { $_.MainWindowHandle -ne 0 } | Select-Object -First 1
if (-not $window) { Stop-WithLog 'The app shows no window' }
Write-Host "Window: $($window.MainWindowTitle)"
if ($KeepRunning) { return $window.Id }
$window.CloseMainWindow() | Out-Null
if (-not $process.WaitForExit(60000)) { Stop-WithLog 'The app did not end after its window was closed' }
if ($process.ExitCode -ne 0) { Stop-WithLog "The app ended with code $($process.ExitCode)" }

$errors = Select-String -LiteralPath $log -Pattern ' ERROR ', 'Unsupported JavaFX configuration'
if ($errors) { Stop-WithLog "The log has errors: $($errors[0].Line)" }
if (-not (Test-Path -LiteralPath (Join-Path $Data 'Twister\twister.db'))) { Stop-WithLog 'There is no database' }
Write-Host 'The app started and ended well'
