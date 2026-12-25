@echo off
setlocal EnableExtensions EnableDelayedExpansion
title ANNACHI SUPERMARKET POS - Safe Install / Update
echo ============================================================
echo   ANNACHI SUPERMARKET POS - SAFE INSTALL ^& UPDATE WIZARD
echo ============================================================
echo.
cd /d "%~dp0"

rem --- Step 1: Unblock files extracted from ZIP ---
powershell -NoProfile -ExecutionPolicy Bypass -Command "try { Get-ChildItem -LiteralPath '%~dp0' -Force | Unblock-File -ErrorAction SilentlyContinue } catch {}" >nul 2>nul

rem --- Step 2: Check and preserve existing database ---
set "DB_DIR=%APPDATA%\SupermarketPOS\database"
set "DB_FILE=%DB_DIR%\supermarket_pos.db"
set "BACKUP_DIR=%APPDATA%\SupermarketPOS\backups"

if exist "%DB_FILE%" (
    echo [OK] Existing store database detected:
    echo      %DB_FILE%
    if not exist "%BACKUP_DIR%" mkdir "%BACKUP_DIR%" >nul 2>nul
    for /f %%T in ('powershell -NoProfile -Command "Get-Date -Format yyyyMMdd_HHmmss"') do set "STAMP=%%T"
    copy /y "%DB_FILE%" "%BACKUP_DIR%\pre_install_!STAMP!.db" >nul
    echo [OK] Automatic safety backup saved:
    echo      %BACKUP_DIR%\pre_install_!STAMP!.db
    echo      Your bills, products, customers ^& settings will NOT be overwritten.
) else (
    echo [INFO] Fresh installation detected. A new database will be created on first launch.
)
echo.

rem --- Step 3: Verify JAR file is present alongside this script ---
if not exist "cooldrinks-erp-1.0.0.jar" (
    echo [ERROR] cooldrinks-erp-1.0.0.jar is missing in this folder!
    echo Please extract the ENTIRE ZIP file before running Install_POS.bat.
    pause
    exit /b 1
)

rem --- Step 4: Check Java 17+ or install automatically ---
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
    echo [ACTION REQUIRED] Java 17+ is required to run Annachi Supermarket POS.
    where winget >nul 2>nul
    if !errorlevel! equ 0 (
        echo [INFO] Installing Eclipse Temurin Java 17 LTS automatically...
        winget install --id EclipseAdoptium.Temurin.17.JDK -e --accept-package-agreements --accept-source-agreements
        for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-17*") do (
            if exist "%%~D\bin\java.exe" set "JAVA_EXE=%%~D\bin\java.exe"
        )
    )
    if not defined JAVA_EXE (
        echo [INFO] Opening Adoptium Java 17 installer download in your browser...
        start "" "https://adoptium.net/temurin/releases/?os=windows&arch=x64&package=jdk&version=17"
        echo Install Java 17 ^(Next -^> Finish^), then double-click Install_POS.bat or Run_Supermarket_POS.bat.
        pause
        exit /b 1
    )
) else (
    echo [OK] Java runtime ready: !JAVA_EXE!
)

rem --- Step 5: Create Desktop Shortcut with Annachi Logo ---
set "ICON_FILE=%~dp0annachi_logo.ico"
powershell -NoProfile -ExecutionPolicy Bypass -Command "try { $ws = New-Object -ComObject WScript.Shell; $desk = [Environment]::GetFolderPath('Desktop'); $sc = $ws.CreateShortcut((Join-Path $desk 'Annachi Supermarket POS.lnk')); $sc.TargetPath = '%~dp0Run_Supermarket_POS.bat'; $sc.WorkingDirectory = '%~dp0'; if (Test-Path '%ICON_FILE%') { $sc.IconLocation = '%ICON_FILE%' }; $sc.Description = 'Annachi Supermarket POS'; $sc.Save(); Write-Host '[OK] Desktop shortcut created: Annachi Supermarket POS' } catch { Write-Host '[WARN] Could not create Desktop shortcut automatically.' }"

echo.
echo [INFO] Starting Annachi Supermarket POS...
call "%~dp0Run_Supermarket_POS.bat"
