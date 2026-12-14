$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$runtime = Join-Path $root 'runtime'
$version = '4.2.2'
$kafkaHome = Join-Path $runtime "kafka_2.13-$version"
if (!(Test-Path (Join-Path $runtime 'jdk\bin\java.exe'))) {
    & (Join-Path $PSScriptRoot 'setup.ps1')
}
if (!(Test-Path (Join-Path $kafkaHome "libs\kafka_2.13-$version.jar"))) {
    $name = "kafka_2.13-$version.tgz"
    $archive = Join-Path $runtime $name
    $url = "https://downloads.apache.org/kafka/$version/$name"
    Write-Host "Downloading Apache Kafka $version (KRaft, no ZooKeeper)..."
    & curl.exe --ipv4 --http1.1 --fail --location --silent --show-error --connect-timeout 20 --max-time 1800 --retry 2 --output $archive $url
    if ($LASTEXITCODE -ne 0) { throw 'Kafka download failed.' }
    $checksumFile = "$archive.sha512"
    & curl.exe --fail --location --silent --show-error --max-time 60 --output $checksumFile "https://downloads.apache.org/kafka/$version/$name.sha512"
    if ($LASTEXITCODE -ne 0) { throw 'Kafka checksum download failed.' }
    $checksumText = [IO.File]::ReadAllText($checksumFile)
    $expected = [regex]::Match($checksumText, '(?i)\b[a-f0-9]{128}\b').Value
    if (!$expected -and $checksumText.Contains(':')) {
        $expected = ($checksumText.Substring($checksumText.IndexOf(':') + 1) -replace '\s', '').Trim()
    }
    if (!$expected -or (Get-FileHash -LiteralPath $archive -Algorithm SHA512).Hash -ne $expected) {
        throw 'Kafka checksum mismatch.'
    }
    & tar.exe -xzf $archive -C $runtime
    if ($LASTEXITCODE -ne 0) { throw 'Cannot unpack Kafka.' }
    Remove-Item -LiteralPath $archive, $checksumFile
}
Write-Host "Apache Kafka is ready: $kafkaHome"
