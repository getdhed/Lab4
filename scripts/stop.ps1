param([switch]$KeepKafka)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$tomcat = Join-Path $root 'runtime\apache-tomcat-9.0.111'
$java = Join-Path $root 'runtime\jdk\bin\java.exe'
& $java "-Dcatalina.home=$tomcat" "-Dcatalina.base=$tomcat" `
    -classpath "$tomcat\bin\bootstrap.jar;$tomcat\bin\tomcat-juli.jar" `
    org.apache.catalina.startup.Bootstrap stop
if ($LASTEXITCODE -ne 0) { throw 'Could not stop the laboratory Tomcat.' }
for ($i = 0; $i -lt 30; $i++) {
    $client = [Net.Sockets.TcpClient]::new()
    try { $client.Connect('127.0.0.1', 8079); Start-Sleep -Milliseconds 500 }
    catch { Write-Host 'Laboratory Tomcat stopped.'; break }
    finally { $client.Dispose() }
}
$tomcatPidFile = Join-Path $root 'runtime\tomcat.pid'
if (Test-Path $tomcatPidFile) {
    $tomcatPid = [int](Get-Content -LiteralPath $tomcatPidFile)
    $tomcatProcess = Get-Process -Id $tomcatPid -ErrorAction SilentlyContinue
    if ($tomcatProcess -and $tomcatProcess.Path -eq (Join-Path $root 'runtime\jdk\bin\javaw.exe')) {
        $details = Get-CimInstance Win32_Process -Filter "ProcessId=$tomcatPid"
        if ($details.CommandLine.Contains($tomcat) -and !$tomcatProcess.WaitForExit(30000)) {
            throw 'Tomcat is still shutting down. Deployment was not started.'
        }
    }
}
if (!$KeepKafka -and (Test-Path (Join-Path $root 'runtime\kafka.pid'))) {
    & (Join-Path $PSScriptRoot 'kafka-stop.ps1')
}
