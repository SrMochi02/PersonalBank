$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$jdkBin = 'C:\Program Files\Java\jdk-21.0.11\bin'
$java  = if (Test-Path "$jdkBin\java.exe") { "$jdkBin\java.exe" } else { 'java' }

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
