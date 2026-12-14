param([switch]$SkipBuild, [switch]$OpenBrowser, [switch]$SkipLocalKafka)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$tomcat = Join-Path $root 'runtime\apache-tomcat-9.0.111'
if (!(Test-Path (Join-Path $tomcat 'bin\bootstrap.jar')) -or
    !(Test-Path (Join-Path $root 'runtime\jdk\bin\java.exe'))) {
    & (Join-Path $PSScriptRoot 'setup.ps1')
}
if (!$SkipBuild) { & (Join-Path $PSScriptRoot 'build.ps1') }
$war = Join-Path $root 'target\TimeService.war'
if (!(Test-Path $war)) { throw 'Build target/TimeService.war first.' }
$kafkaConfig = Join-Path $root 'config\kafka.properties'
if (Test-Path $kafkaConfig) {
    $clientSettings = Get-Content -LiteralPath $kafkaConfig -Raw | ConvertFrom-StringData
    $localBroker = if ($clientSettings.ContainsKey('start.local.broker')) {
        $clientSettings['start.local.broker'] -eq 'true'
    } else {
        $clientSettings['bootstrap.servers'] -match '^(127\.0\.0\.1|localhost):9092$'
    }
    if ($localBroker -and !$SkipLocalKafka) { & (Join-Path $PSScriptRoot 'kafka-start.ps1') }
}

$url = 'http://localhost:8079/TimeService/'
$running = $false
try {
    $response = Invoke-WebRequest 'http://127.0.0.1:8079/TimeService/api/time' -UseBasicParsing -TimeoutSec 2
    $running = $response.StatusCode -eq 200
} catch { }
if ($running) {
    Write-Host 'Restarting the laboratory Tomcat before deployment.'
    & (Join-Path $PSScriptRoot 'stop.ps1') -KeepKafka
}
$listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 8079)
try { $listener.Start() } catch { throw 'Port 8079 is occupied. Stop the other server first.' }
finally { $listener.Stop() }
Copy-Item -LiteralPath $war -Destination (Join-Path $tomcat 'webapps\TimeService.war') -Force
# Also deploy the compiled endpoint to the exact examples path from the assignment.
$exampleClasses = Join-Path $tomcat 'webapps\examples\WEB-INF\classes\websocket\chat'
Copy-Item -LiteralPath (Join-Path $root 'target\classes\websocket\chat\ChatAnnotation.class') -Destination $exampleClasses -Force
Copy-Item -LiteralPath (Join-Path $root 'target\classes\websocket\chat\CalculatorClient.class') -Destination $exampleClasses -Force
Copy-Item -LiteralPath (Join-Path $root 'src\main\webapp\websocket\chat.xhtml') -Destination (Join-Path $tomcat 'webapps\examples\websocket\chat.xhtml') -Force
$env:JAVA_HOME = Join-Path $root 'runtime\jdk'
$env:CATALINA_HOME = $tomcat
$env:CATALINA_BASE = $tomcat
# Launch directly without opening an extra console window.
$arguments = '-Duser.timezone=Europe/Minsk -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true ' +
    '-Dlab4.kafka.config="' + $kafkaConfig + '" ' +
    '-Dlab4.ejb.config="' + (Join-Path $root 'config\ejb.properties') + '" ' +
    '-Dcatalina.home="' + $tomcat + '" -Dcatalina.base="' + $tomcat + '" ' +
    '-Djava.io.tmpdir="' + (Join-Path $tomcat 'temp') + '" ' +
    '-Djava.util.logging.config.file="' + (Join-Path $tomcat 'conf\logging.properties') + '" ' +
    '-Djava.util.logging.manager=org.apache.juli.ClassLoaderLogManager ' +
    '-classpath "' + (Join-Path $tomcat 'bin\bootstrap.jar') + ';' +
    (Join-Path $tomcat 'bin\tomcat-juli.jar') + '" org.apache.catalina.startup.Bootstrap start'
$process = Start-Process -FilePath (Join-Path $env:JAVA_HOME 'bin\javaw.exe') -ArgumentList $arguments `
    -WorkingDirectory $tomcat -WindowStyle Hidden -PassThru
$process.Id | Set-Content (Join-Path $root 'runtime\tomcat.pid')
$ready = $false
for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Seconds 1
    try {
        $response = Invoke-WebRequest 'http://127.0.0.1:8079/TimeService/api/time' -UseBasicParsing -TimeoutSec 2
        if ($response.StatusCode -eq 200) { $ready = $true; break }
    } catch { }
    if ($process.HasExited) { break }
}
if (!$ready) { throw "Tomcat did not start. See $tomcat\logs\catalina.*.log" }
Write-Host "Laboratory started: $url"
if ($OpenBrowser) { Start-Process $url }
