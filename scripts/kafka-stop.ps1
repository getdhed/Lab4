$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$pidFile = Join-Path $root 'runtime\kafka.pid'
if (!(Test-Path $pidFile)) { Write-Host 'Local Kafka was not started by this project.'; return }
$kafkaPid = [int](Get-Content -LiteralPath $pidFile)
$process = Get-Process -Id $kafkaPid -ErrorAction SilentlyContinue
if ($process) {
    $expected = Join-Path $root 'runtime\jdk\bin\javaw.exe'
    $details = Get-CimInstance Win32_Process -Filter "ProcessId=$kafkaPid"
    $ownConfig = Join-Path $root 'runtime\kafka-server.properties'
    if ($process.Path -ne $expected -or !$details.CommandLine.Contains($ownConfig)) {
        throw 'PID does not belong to the local Kafka process. Nothing was stopped.'
    }
    # Windows Stop-Process stops this local demo broker; committed Kafka data is kept.
    Stop-Process -Id $kafkaPid -Force
    $process.WaitForExit(10000) | Out-Null
}
Remove-Item -LiteralPath $pidFile
Write-Host 'Local Kafka stopped. Its data was preserved.'
