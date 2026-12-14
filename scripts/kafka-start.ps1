$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$kafkaHome = Join-Path $root 'runtime\kafka_2.13-4.2.2'
$java = Join-Path $root 'runtime\jdk\bin\java.exe'
$listenAddress = '127.0.0.1'
$advertisedAddress = '127.0.0.1'
$brokerSettingsFile = Join-Path $root 'config\kafka-broker.properties'
if (Test-Path -LiteralPath $brokerSettingsFile) {
    $brokerSettings = Get-Content -LiteralPath $brokerSettingsFile -Raw | ConvertFrom-StringData
    $listenAddress = $brokerSettings['listen.address']
    $advertisedAddress = $brokerSettings['advertised.address']
    $parsedAddress = $null
    if (![Net.IPAddress]::TryParse($listenAddress, [ref]$parsedAddress) -or
        ![Net.IPAddress]::TryParse($advertisedAddress, [ref]$parsedAddress)) {
        throw 'Invalid IP address in config/kafka-broker.properties.'
    }
}
if (!(Test-Path (Join-Path $kafkaHome 'libs\kafka_2.13-4.2.2.jar'))) {
    & (Join-Path $PSScriptRoot 'kafka-setup.ps1')
}
if ($listenAddress -ne '127.0.0.1' -and $listenAddress -ne '::1') {
    $rule = Get-NetFirewallRule -Name 'Lab4-Kafka-Yurec-9092' -ErrorAction SilentlyContinue
    $addresses = if ($rule) { $rule | Get-NetFirewallAddressFilter }
    $ports = if ($rule) { $rule | Get-NetFirewallPortFilter }
    if (!$rule -or $rule.Enabled -ne 'True' -or $rule.Action -ne 'Allow' -or
        $addresses.LocalAddress -notcontains $listenAddress -or
        $addresses.RemoteAddress -notcontains '10.175.219.149' -or
        $ports.LocalPort -notcontains '9092') {
        throw 'Run scripts/kafka-allow-yurec.ps1 in an Administrator PowerShell before starting the LAN broker.'
    }
}
$pidFile = Join-Path $root 'runtime\kafka.pid'
if (Test-Path $pidFile) {
    $kafkaPid = [int](Get-Content -LiteralPath $pidFile)
    $existing = Get-Process -Id $kafkaPid -ErrorAction SilentlyContinue
    if ($existing -and $existing.Path -eq (Join-Path $root 'runtime\jdk\bin\javaw.exe')) {
        $details = Get-CimInstance Win32_Process -Filter "ProcessId=$kafkaPid"
        if ($details.CommandLine.Contains((Join-Path $root 'runtime\kafka-server.properties'))) {
            Write-Host 'The local Kafka process is already running.'
            return
        }
    }
}
foreach ($port in @(9092, 9093)) {
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, $port)
    try { $listener.Start() } catch { throw "Port $port is occupied. Local Kafka was not started." }
    finally { $listener.Stop() }
}
$data = Join-Path $root 'runtime\kafka-data'
$logs = Join-Path $root 'runtime\kafka-logs'
New-Item -ItemType Directory -Force -Path $data, $logs | Out-Null
$dataPath = $data.Replace('\', '/')
$config = Join-Path $root 'runtime\kafka-server.properties'
$settings = @"
process.roles=broker,controller
node.id=1
controller.quorum.bootstrap.servers=127.0.0.1:9093
controller.listener.names=CONTROLLER
listeners=PLAINTEXT://${listenAddress}:9092,CONTROLLER://127.0.0.1:9093
advertised.listeners=PLAINTEXT://${advertisedAddress}:9092
listener.security.protocol.map=CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT
inter.broker.listener.name=PLAINTEXT
log.dirs=$dataPath
num.partitions=2
default.replication.factor=1
offsets.topic.replication.factor=1
transaction.state.log.replication.factor=1
transaction.state.log.min.isr=1
group.initial.rebalance.delay.ms=0
auto.create.topics.enable=false
log.retention.hours=24
"@
$settings = [regex]::Replace($settings, '[^\x00-\x7F]', { param($match) '\u{0:x4}' -f [int][char]$match.Value })
[IO.File]::WriteAllText($config, $settings, [Text.ASCIIEncoding]::new())
$logging = Join-Path $root 'runtime\kafka-log4j2.yaml'
$logPath = (Join-Path $logs 'server.log').Replace('\', '/')
$yaml = @"
Configuration:
  status: WARN
  Appenders:
    File:
      name: File
      fileName: '$logPath'
      PatternLayout:
        pattern: '%d{ISO8601} %-5p %c - %m%n'
  Loggers:
    Root:
      level: INFO
      AppenderRef:
        ref: File
"@
[IO.File]::WriteAllText($logging, $yaml, [Text.UTF8Encoding]::new($false))
if (!(Test-Path (Join-Path $data 'meta.properties'))) {
    $clusterId = [Convert]::ToBase64String([Guid]::NewGuid().ToByteArray()).TrimEnd('=').Replace('+', '-').Replace('/', '_')
    & $java '-Xmx256m' "-Dlog4j2.configurationFile=$logging" '-cp' "$kafkaHome\libs\*" `
        kafka.tools.StorageTool format --standalone -t $clusterId -c $config
    if ($LASTEXITCODE -ne 0) { throw 'Kafka storage initialization failed. See runtime/kafka-logs/server.log.' }
}
$arguments = '-Xms128m -Xmx512m -Dfile.encoding=UTF-8 -Djava.net.preferIPv4Stack=true ' +
    '-Dlog4j2.configurationFile="' + $logging + '" -cp "' + $kafkaHome + '\libs\*" kafka.Kafka "' + $config + '"'
$process = Start-Process -FilePath (Join-Path $root 'runtime\jdk\bin\javaw.exe') `
    -ArgumentList $arguments -WorkingDirectory $kafkaHome -WindowStyle Hidden -PassThru
$process.Id | Set-Content -LiteralPath $pidFile
for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Seconds 1
    $client = [Net.Sockets.TcpClient]::new()
    try {
        $probeAddress = if ($listenAddress -eq '0.0.0.0') { '127.0.0.1' } else { $listenAddress }
        $client.Connect($probeAddress, 9092)
        Write-Host "Kafka started: ${advertisedAddress}:9092. KRaft; ZooKeeper is not used."
        return
    } catch { }
    finally { $client.Dispose() }
    if ($process.HasExited) { break }
}
throw 'Kafka did not start. See runtime/kafka-logs/server.log.'
