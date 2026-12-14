$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$classes = Join-Path $root 'target\classes'
$javaBin = Join-Path $root 'runtime\jdk\bin'
if (!(Test-Path (Join-Path $classes 'com\example\ejb\CalculatorRemote.class'))) {
    throw 'Build the project in NetBeans first.'
}
$destination = Join-Path $root 'target\remote-ejb'
$serverClasses = Join-Path $destination 'server-classes'
New-Item -ItemType Directory -Force -Path $destination, $serverClasses | Out-Null
& (Join-Path $javaBin 'jar.exe') --create --file (Join-Path $destination 'calculator-remote-api.jar') `
    -C $classes com/example/ejb/CalculatorRemote.class
if ($LASTEXITCODE -ne 0) { throw 'Cannot package the shared interface.' }
$gfModules = 'C:\GlassFish8\glassfish8\glassfish\modules'
$ejbApi = Get-ChildItem -LiteralPath $gfModules -Filter '*ejb*.jar' | Where-Object { $_.Name -eq 'jakarta.ejb-api.jar' } | Select-Object -First 1
if (!$ejbApi) { throw 'GlassFish 8 jakarta.ejb-api.jar not found. The interface JAR is already prepared.' }
& (Join-Path $javaBin 'javac.exe') --release 17 -encoding UTF-8 -cp "$classes;$($ejbApi.FullName)" `
    -d $serverClasses (Join-Path $root 'remote-ejb\server-example\CalculatorBean.java')
if ($LASTEXITCODE -ne 0) { throw 'Server example compilation failed.' }
& (Join-Path $javaBin 'jar.exe') --create --file (Join-Path $destination 'RemoteCalculator.jar') `
    -C $serverClasses com/example/ejb/CalculatorBean.class `
    -C $classes com/example/ejb/CalculatorRemote.class `
    -C $classes com/example/service/Calculator.class
if ($LASTEXITCODE -ne 0) { throw 'Cannot package the server example.' }
Write-Host "Prepared interface and example EJB for your teammate: $destination"
