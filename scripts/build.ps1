$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
if (!(Test-Path (Join-Path $root 'runtime\jdk\bin\java.exe'))) {
    & (Join-Path $PSScriptRoot 'setup.ps1')
}
$env:JAVA_HOME = Join-Path $root 'runtime\jdk'
$maven = 'C:\Program Files\Apache NetBeans\java\maven\bin\mvn.cmd'
if (!(Test-Path $maven)) {
    $command = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if (!$command) { throw 'Maven not found. Build the project in NetBeans or install Maven.' }
    $maven = $command.Source
}
Push-Location $root
try {
    & $maven clean package
    if ($LASTEXITCODE -ne 0) { throw 'Maven build failed.' }
} finally {
    Pop-Location
}
