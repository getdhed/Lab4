# Run as Administrator on Nazar's laptop. Allow only Yurec's current Wi-Fi IP.
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$parameters = @{
    Name = 'Lab4-Kafka-Yurec-9092'
    DisplayName = 'Lab4 Kafka from Yurec (10.175.219.149)'
    Direction = 'Inbound'
    Action = 'Allow'
    Protocol = 'TCP'
    LocalAddress = '10.175.219.201'
    LocalPort = 9092
    RemoteAddress = '10.175.219.149'
    Program = (Join-Path $root 'runtime\jdk\bin\javaw.exe')
    Profile = 'Any'
    Enabled = 'True'
}
$existing = Get-NetFirewallRule -Name $parameters.Name -ErrorAction SilentlyContinue
if ($existing) {
    Write-Host 'The Kafka firewall rule already exists.'
} else {
    New-NetFirewallRule @parameters | Out-Null
    Write-Host 'Kafka TCP 9092 is allowed only from Yurec: 10.175.219.149.'
}
