$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

function Resolve-JavaExe {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
        return (Join-Path $env:JAVA_HOME 'bin\java.exe')
    }
    $found = Get-ChildItem 'C:\Program Files\Java' -Directory -Filter 'jdk-21*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($found -and (Test-Path (Join-Path $found.FullName 'bin\java.exe'))) {
        return (Join-Path $found.FullName 'bin\java.exe')
    }
    return 'java'
}

$java = Resolve-JavaExe
$outMain = Join-Path $root 'out\main'
if (-not (Test-Path "$outMain\com\bovedalocal\Main.class")) {
    & (Join-Path $root 'build.ps1')
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

$libs = (Get-ChildItem (Join-Path $root 'lib\*.jar') | ForEach-Object { $_.FullName }) -join ';'
Push-Location $root
try {
    & $java -cp "$libs;$outMain" com.bovedalocal.Main @args
} finally {
    Pop-Location
}
