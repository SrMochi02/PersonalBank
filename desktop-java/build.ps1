$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

function Resolve-JdkBin {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) {
        return (Join-Path $env:JAVA_HOME 'bin')
    }
    $found = Get-ChildItem 'C:\Program Files\Java' -Directory -Filter 'jdk-21*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($found -and (Test-Path (Join-Path $found.FullName 'bin\javac.exe'))) {
        return (Join-Path $found.FullName 'bin')
    }
    return ''
}

$jdkBin = Resolve-JdkBin
$javac = if ($jdkBin) { Join-Path $jdkBin 'javac.exe' } else { 'javac' }
$java  = if ($jdkBin) { Join-Path $jdkBin 'java.exe' }  else { 'java' }

$outMain = Join-Path $root 'out\main'
$outTest = Join-Path $root 'out\test'
New-Item -ItemType Directory -Force -Path $outMain, $outTest | Out-Null

$libs = (Get-ChildItem (Join-Path $root 'lib\*.jar') | ForEach-Object { $_.FullName }) -join ';'
$mainSources = Get-ChildItem -Recurse (Join-Path $root 'src\main\java') -Filter '*.java' | ForEach-Object { $_.FullName }
$testSources = Get-ChildItem -Recurse (Join-Path $root 'src\test\java') -Filter '*.java' | ForEach-Object { $_.FullName }

Write-Host "Compilando PersonalBank Desktop (Java 21)..." -ForegroundColor Cyan
& $javac -encoding UTF-8 -cp $libs -d $outMain $mainSources
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$resDir = Join-Path $root 'src\main\resources'
if (Test-Path $resDir) {
    Copy-Item -Recurse -Force (Join-Path $resDir '*') $outMain
}

if ($testSources.Count -gt 0) {
    Write-Host "Compilando pruebas automatizadas..." -ForegroundColor Cyan
    & $javac -encoding UTF-8 -cp "$libs;$outMain" -d $outTest $testSources
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    Write-Host "Ejecutando suite de criterios de aceptación..." -ForegroundColor Green
    & $java -cp "$libs;$outMain;$outTest" com.bovedalocal.AcceptanceTests
    exit $LASTEXITCODE
}
