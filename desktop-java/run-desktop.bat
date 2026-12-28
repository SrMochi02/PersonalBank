@echo off
setlocal
cd /d "%~dp0"

set "JAVA_EXE=java"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
if "%JAVA_EXE%"=="java" (
    for /d %%D in ("C:\Program Files\Java\jdk-21*") do (
        if exist "%%~fD\bin\java.exe" set "JAVA_EXE=%%~fD\bin\java.exe"
    )
)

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
