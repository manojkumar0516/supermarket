@echo off
setlocal EnableExtensions EnableDelayedExpansion
title ANNACHI SUPERMARKET POS - Retail Billing System
echo ============================================================
echo        ANNACHI SUPERMARKET POS - LAUNCHING SYSTEM...
echo ============================================================
echo.
cd /d "%~dp0"

rem --- Unblock downloaded files if extracted from a web ZIP ---
powershell -NoProfile -ExecutionPolicy Bypass -Command "try { Get-ChildItem -LiteralPath '%~dp0' -Force | Unblock-File -ErrorAction SilentlyContinue } catch {}" >nul 2>nul

rem --- Locate Java 17+ (PATH first, then standard Windows JDK folders) ---
set "JAVA_EXE="
for /f "delims=" %%J in ('where java 2^>nul') do (
    if not defined JAVA_EXE set "JAVA_EXE=%%J"
)
if not defined JAVA_EXE if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
)
if not defined JAVA_EXE (
    for %%R in (
        "%ProgramFiles%\Eclipse Adoptium"
        "%ProgramFiles%\Java"
        "%ProgramFiles%\Microsoft"
        "%ProgramFiles%\Zulu"
        "%ProgramFiles%\BellSoft"
        "%LocalAppData%\Programs\Eclipse Adoptium"
    ) do (
        if exist "%%~R" (
            for /d %%D in ("%%~R\*") do (
                if not defined JAVA_EXE if exist "%%~D\bin\java.exe" set "JAVA_EXE=%%~D\bin\java.exe"
            )
        )
    )
)

if not defined JAVA_EXE (
    echo [ERROR] Java 17 or higher is NOT installed on this PC.
    echo Your store database in %%APPDATA%%\SupermarketPOS is safe.
    echo.
    set /p INSTALL_JAVA=Install Java 17 LTS automatically now? ^(Y/N^): 
    if /i "!INSTALL_JAVA!"=="Y" (
        where winget >nul 2>nul
        if !errorlevel! equ 0 (
            echo [INFO] Installing Eclipse Temurin Java 17 LTS via winget...
            winget install --id EclipseAdoptium.Temurin.17.JDK -e --accept-package-agreements --accept-source-agreements
            for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-17*") do (
                if exist "%%~D\bin\java.exe" set "JAVA_EXE=%%~D\bin\java.exe"
            )
        )
        if not defined JAVA_EXE (
            echo [INFO] Opening Java 17 download page... Please install and run again.
            start "" "https://adoptium.net/temurin/releases/?os=windows&arch=x64&package=jdk&version=17"
            pause
            exit /b 1
        )
    ) else (
        echo Please install Java 17+ from https://adoptium.net and run again.
        pause
        exit /b 1
    )
)

rem --- Apply staged in-app update safely (and back up database first) ---
set "DB_FILE=%APPDATA%\SupermarketPOS\database\supermarket_pos.db"
set "BACKUP_DIR=%APPDATA%\SupermarketPOS\backups"
if exist "cooldrinks-erp-1.0.0.jar.new" (
    echo [INFO] Applying staged software update...
    if exist "%DB_FILE%" (
        if not exist "%BACKUP_DIR%" mkdir "%BACKUP_DIR%" >nul 2>nul
        for /f %%T in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd_HHmmss"') do set "STAMP=%%T"
        copy /y "%DB_FILE%" "%BACKUP_DIR%\pre_update_!STAMP!.db" >nul
        echo [OK] Database backed up to %BACKUP_DIR%\pre_update_!STAMP!.db
    )
    if exist "cooldrinks-erp-1.0.0.jar" move /y "cooldrinks-erp-1.0.0.jar" "cooldrinks-erp-1.0.0.jar.bak" >nul
    move /y "cooldrinks-erp-1.0.0.jar.new" "cooldrinks-erp-1.0.0.jar" >nul
)

rem --- Launch POS ---
if exist "cooldrinks-erp-1.0.0.jar" (
    "%JAVA_EXE%" -jar "cooldrinks-erp-1.0.0.jar"
) else if exist "target\cooldrinks-erp-1.0.0.jar" (
    "%JAVA_EXE%" -jar "target\cooldrinks-erp-1.0.0.jar"
) else (
    echo [ERROR] cooldrinks-erp-1.0.0.jar was not found in %~dp0.
    echo Please extract ALL files from Anachi_Supermarket_POS_Windows.zip into one folder.
    pause
    exit /b 1
)

if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Application exited with error code %errorlevel%.
    echo Your database in %%APPDATA%%\SupermarketPOS\database\supermarket_pos.db is untouched.
    pause
)
