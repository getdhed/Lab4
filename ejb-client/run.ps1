[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidatePattern('^[a-zA-Z0-9][a-zA-Z0-9.-]*$')]
    [string]$ServerHost,

    [Parameter(Mandatory)]
    [string]$Expression,

    [Parameter(Mandatory)]
    [string]$GlassFishDir,

    [string]$JdkDir = $env:JAVA_HOME,

    [ValidateRange(1, 65535)]
    [int]$Port = 3700,

    [ValidateRange(1, 300)]
    [int]$TimeoutSeconds = 25
)

$ErrorActionPreference = 'Stop'
$gf = (Resolve-Path -LiteralPath $GlassFishDir).Path
$gfClient = Join-Path $gf 'lib\gf-client.jar'
$bootstrap = Join-Path $gf 'lib\bootstrap'
$modules = Join-Path $gf 'modules'
if (!(Test-Path -LiteralPath $gfClient -PathType Leaf) -or
    !(Test-Path -LiteralPath $bootstrap -PathType Container) -or
    !(Test-Path -LiteralPath $modules -PathType Container)) {
    throw 'Set -GlassFishDir to the GlassFish 8 directory that contains lib and modules.'
}

if ($JdkDir) {
    $jdk = (Resolve-Path -LiteralPath $JdkDir).Path
    $javac = Join-Path $jdk 'bin\javac.exe'
    $java = Join-Path $jdk 'bin\java.exe'
    if (!(Test-Path -LiteralPath $javac -PathType Leaf) -or
        !(Test-Path -LiteralPath $java -PathType Leaf)) {
        throw 'Set -JdkDir to a JDK 21 directory that contains bin\java.exe and bin\javac.exe.'
    }
} else {
    $javac = (Get-Command javac.exe -CommandType Application).Source
    $java = Join-Path (Split-Path -Parent $javac) 'java.exe'
}

$source = Join-Path (Split-Path -Parent $PSScriptRoot) 'src\main\java\com\example\ejb'
$tempRoot = (Resolve-Path -LiteralPath ([IO.Path]::GetTempPath())).Path
$work = Join-Path $tempRoot "lab4-ejb-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Path $work | Out-Null
$process = $null
try {
    $sources = (Join-Path $source 'CalculatorRemote.java'), (Join-Path $source 'RemoteEjbRunner.java')
    & $javac --release 21 -encoding UTF-8 -d $work @sources
    if ($LASTEXITCODE -ne 0) { throw 'Client compilation failed. Use JDK 21.' }

    $settings = Join-Path $work 'ejb.properties'
    $resultFile = Join-Path $work 'result.txt'
    $logging = Join-Path $work 'logging.properties'
    $jndi = 'java:global/RemoteCalculator/CalculatorBean!com.example.ejb.CalculatorRemote'
    [IO.File]::WriteAllLines($settings, @("host=$ServerHost", "port=$Port", "jndi.name=$jndi"))
    [IO.File]::WriteAllLines($logging, @('.level=WARNING', 'handlers=java.util.logging.ConsoleHandler'))

    $javaArgs = @(
        '--add-opens', 'java.base/java.lang=ALL-UNNAMED'
        '-Djava.net.preferIPv4Stack=true'
        '-Dstdout.encoding=UTF-8'
        '-Dstderr.encoding=UTF-8'
        "-Djava.util.logging.config.file=$logging"
        '--module-path', $bootstrap
        '--add-modules', 'ALL-MODULE-PATH'
        '-cp', "$work;$gfClient;$modules\*"
        'com.example.ejb.RemoteEjbRunner', $settings, $resultFile
    )
    $start = New-Object System.Diagnostics.ProcessStartInfo
    $start.FileName = $java
    $start.Arguments = ($javaArgs | ForEach-Object { '"' + $_ + '"' }) -join ' '
    $start.UseShellExecute = $false
    $start.RedirectStandardInput = $true
    $start.RedirectStandardError = $true
    $start.RedirectStandardOutput = $true
    $start.StandardErrorEncoding = [Text.Encoding]::UTF8
    $start.StandardOutputEncoding = [Text.Encoding]::UTF8

    Write-Host "Remote EJB $($ServerHost):$Port"
    $process = [Diagnostics.Process]::Start($start)
    $stdout = $process.StandardOutput.ReadToEndAsync()
    $stderr = $process.StandardError.ReadToEndAsync()
    $inputBytes = [Text.Encoding]::UTF8.GetBytes($Expression)
    $inputStream = $process.StandardInput.BaseStream
    $inputStream.Write($inputBytes, 0, $inputBytes.Length)
    $process.StandardInput.Close()

    if (!$process.WaitForExit($TimeoutSeconds * 1000)) {
        $process.Kill()
        $process.WaitForExit()
        throw "Remote EJB timed out after $TimeoutSeconds s.`n$($stderr.Result)"
    }
    if ($process.ExitCode -ne 0 -or !(Test-Path -LiteralPath $resultFile)) {
        throw "Remote EJB failed (exit $($process.ExitCode)).`n$($stderr.Result)$($stdout.Result)"
    }
    $result = [IO.File]::ReadAllText($resultFile)
    Write-Output "$Expression = $result"
} finally {
    if ($process) {
        if (!$process.HasExited) { $process.Kill() }
        $process.Dispose()
    }
    $resolvedWork = (Resolve-Path -LiteralPath $work).Path
    if ((Split-Path -Parent $resolvedWork).TrimEnd('\') -eq $tempRoot.TrimEnd('\') -and
        (Split-Path -Leaf $resolvedWork) -match '^lab4-ejb-[0-9a-f]{32}$') {
        Remove-Item -LiteralPath $resolvedWork -Recurse -Force
    }
}
