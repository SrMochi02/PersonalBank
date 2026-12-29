$ErrorActionPreference = 'Stop'
$desktopDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$projectRoot = Split-Path -Parent $desktopDir

function Resolve-JdkBin {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\jpackage.exe'))) {
        return (Join-Path $env:JAVA_HOME 'bin')
    }
    $found = Get-ChildItem 'C:\Program Files\Java' -Directory -Filter 'jdk-21*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($found -and (Test-Path (Join-Path $found.FullName 'bin\jpackage.exe'))) {
        return (Join-Path $found.FullName 'bin')
    }
    return ''
}

$jdkBin      = Resolve-JdkBin
$jarExe      = if ($jdkBin) { Join-Path $jdkBin 'jar.exe' } else { 'jar' }
$jpackageExe = if ($jdkBin) { Join-Path $jdkBin 'jpackage.exe' } else { 'jpackage' }

# 1. Compilar y correr todas las pruebas automatizadas
& (Join-Path $desktopDir 'build.ps1')
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

# 2. Preparar carpeta de entrada con JAR principal + dependencias SQLite
$stageDir = Join-Path $desktopDir 'out\jpackage-input'
if (Test-Path $stageDir) { Remove-Item -Recurse -Force $stageDir }
New-Item -ItemType Directory -Force -Path $stageDir | Out-Null

$mainJar = Join-Path $stageDir 'personalbank-2.1.0.jar'
& $jarExe --create --file $mainJar --main-class com.bovedalocal.Main -C (Join-Path $desktopDir 'out\main') .
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Copy-Item (Join-Path $desktopDir 'lib\*.jar') $stageDir

# 3. Usar el ícono oficial del proyecto (multi-resolución)
$icoPath = Join-Path $desktopDir 'src\main\resources\icons\bovedalocal.ico'
if (-not (Test-Path $icoPath)) {
    $icoPath = Join-Path $projectRoot 'assets\branding\desktop\bovedalocal.ico'
}

# 4. Empaquetar aplicación Windows nativa SIN consola (PersonalBank.exe v2.1.0)
$releaseRoot = Join-Path $projectRoot 'release'
$appOutDir = Join-Path $releaseRoot 'PersonalBank'
$tempDest = Join-Path $env:TEMP 'personalbank-jpackage-out'
if (Test-Path $tempDest) { Remove-Item -Recurse -Force $tempDest }
New-Item -ItemType Directory -Force -Path $tempDest | Out-Null

Write-Host "Generando ejecutable oficial PersonalBank.exe v2.1.0 (sin terminal)..." -ForegroundColor Cyan
& $jpackageExe `
    --type app-image `
    --name PersonalBank `
    --app-version 2.1.0 `
    --vendor "PersonalBank" `
    --description "ERP Financiero Personal Offline-First" `
    --input $stageDir `
    --main-jar personalbank-2.1.0.jar `
    --main-class com.bovedalocal.Main `
    --icon $icoPath `
    --dest $tempDest `
    --add-modules 'java.base,java.desktop,java.sql,java.logging,java.naming,java.net.http,jdk.httpserver,jdk.crypto.ec' `
    --java-options '-Dfile.encoding=UTF-8'
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

if (Test-Path $appOutDir) { Remove-Item -Recurse -Force $appOutDir }
New-Item -ItemType Directory -Force -Path $releaseRoot | Out-Null
Copy-Item -Recurse -Force (Join-Path $tempDest 'PersonalBank') $appOutDir
Remove-Item -Recurse -Force $tempDest -ErrorAction SilentlyContinue

Write-Host ""
Write-Host "============================================================" -ForegroundColor Green
Write-Host "  EJECUTABLE OFICIAL GENERADO (SIN CONSOLA):" -ForegroundColor Green
Write-Host "  $appOutDir\PersonalBank.exe" -ForegroundColor White
Write-Host "============================================================" -ForegroundColor Green
