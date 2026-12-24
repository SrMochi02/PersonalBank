@echo off
setlocal
cd /d "%~dp0"

set "JAVA_EXE=C:\Program Files\Java\jdk-21.0.11\bin\java.exe"
if not exist "%JAVA_EXE%" set "JAVA_EXE=java"

if not exist "%~dp0out\main\com\bovedalocal\Main.class" (
    call "%~dp0build.bat"
    if errorlevel 1 (
        pause
        exit /b 1
    )
)

"%JAVA_EXE%" -cp "lib\*;out\main" com.bovedalocal.Main %*
if errorlevel 1 (
    echo.
    echo [PersonalBank] Ocurrio un error al iniciar la app de escritorio.
    pause
)
