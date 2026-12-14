$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$runtime = Join-Path $root 'runtime'
New-Item -ItemType Directory -Force -Path $runtime | Out-Null

function Download-File($url, $destination) {
    Write-Host "Downloading $url"
    $ProgressPreference = 'SilentlyContinue'
    & curl.exe --fail --location --silent --show-error --connect-timeout 20 --max-time 300 --retry 2 --output $destination $url
    if ($LASTEXITCODE -ne 0) { throw "Download failed: $url" }
}

if (!(Test-Path (Join-Path $runtime 'jdk\bin\java.exe'))) {
    $archive = Join-Path $runtime 'jdk.zip'
    Download-File 'https://corretto.aws/downloads/latest/amazon-corretto-17-x64-windows-jdk.zip' $archive
    $checksum = (Invoke-WebRequest 'https://corretto.aws/downloads/latest_sha256/amazon-corretto-17-x64-windows-jdk.zip' -UseBasicParsing -TimeoutSec 30).Content
    if ($checksum -is [byte[]]) { $checksum = [Text.Encoding]::UTF8.GetString($checksum) }
    $expected = [regex]::Match($checksum, '[a-fA-F0-9]{64}').Value
    if (!$expected -or (Get-FileHash $archive -Algorithm SHA256).Hash -ne $expected) {
        throw 'JDK checksum mismatch.'
    }
    Expand-Archive -LiteralPath $archive -DestinationPath $runtime -Force
    $jdkFolder = Get-ChildItem $runtime -Directory | Where-Object { Test-Path (Join-Path $_.FullName 'bin\javac.exe') } | Select-Object -First 1
    # Rename only the newly unpacked JDK within this project's runtime directory.
    Rename-Item -LiteralPath $jdkFolder.FullName -NewName 'jdk'
    Remove-Item -LiteralPath $archive
}

$tomcat = Join-Path $runtime 'apache-tomcat-9.0.111'
if (!(Test-Path (Join-Path $tomcat 'bin\bootstrap.jar'))) {
    $archive = Join-Path $runtime 'tomcat.zip'
    $url = 'https://archive.apache.org/dist/tomcat/tomcat-9/v9.0.111/bin/apache-tomcat-9.0.111.zip'
    Download-File $url $archive
    $checksum = (Invoke-WebRequest "$url.sha512" -UseBasicParsing -TimeoutSec 30).Content
    if ($checksum -is [byte[]]) { $checksum = [Text.Encoding]::UTF8.GetString($checksum) }
    $expected = [regex]::Match($checksum, '[a-fA-F0-9]{128}').Value
    if (!$expected -or (Get-FileHash $archive -Algorithm SHA512).Hash -ne $expected) {
        throw 'Tomcat checksum mismatch.'
    }
    Expand-Archive -LiteralPath $archive -DestinationPath $runtime -Force
    Remove-Item -LiteralPath $archive
}

$config = Join-Path $tomcat 'conf\server.xml'
$content = [IO.File]::ReadAllText($config)
$content = $content.Replace('port="8080"', 'port="8079"')
$content = $content.Replace('port="8005"', 'port="8078"')
if (!$content.Contains('redirectPort="8443" address="127.0.0.1"')) {
    $content = $content.Replace('redirectPort="8443"', 'redirectPort="8443" address="127.0.0.1"')
}
[IO.File]::WriteAllText($config, $content, [Text.UTF8Encoding]::new($false))
$setenv = @'
@echo off
set "JAVA_HOME=%CATALINA_HOME%\..\jdk"
set "JAVA_OPTS=-Duser.timezone=Europe/Minsk -Dfile.encoding=UTF-8"
'@
[IO.File]::WriteAllText((Join-Path $tomcat 'bin\setenv.bat'), $setenv, [Text.ASCIIEncoding]::new())
Write-Host "Ready: JDK 17 and Tomcat 9.0.111 ($tomcat), HTTP port 8079."
