@echo off
title ANNACHI SUPERMARKET POS - Retail Billing System
echo ============================================================
echo        ANNACHI SUPERMARKET POS - LAUNCHING SYSTEM...
echo ============================================================
echo.
cd /d "%~dp0"

where java >nul 2>nul
if %errorlevel% neq 0 (
    echo [ERROR] Java 17 or higher is not installed or not in PATH.
    echo Please install Java 17 (e.g. from https://adoptium.net) and try again.
    echo.
    pause
    exit /b 1
)

if exist "cooldrinks-erp-1.0.0.jar.new" (
    echo [INFO] Applying staged software update...
    if exist "cooldrinks-erp-1.0.0.jar" move /y "cooldrinks-erp-1.0.0.jar" "cooldrinks-erp-1.0.0.jar.bak" >nul
    move /y "cooldrinks-erp-1.0.0.jar.new" "cooldrinks-erp-1.0.0.jar" >nul
)

if exist "cooldrinks-erp-1.0.0.jar" (
    java -jar "cooldrinks-erp-1.0.0.jar"
) else if exist "target\cooldrinks-erp-1.0.0.jar" (
    java -jar "target\cooldrinks-erp-1.0.0.jar"
) else (
    where mvn >nul 2>nul
    if %errorlevel% equ 0 (
        echo [INFO] Building executable JAR...
        call mvn package -DskipTests
        java -jar "target\cooldrinks-erp-1.0.0.jar"
    ) else (
        echo [ERROR] cooldrinks-erp-1.0.0.jar not found and Maven is not installed.
        echo Please place cooldrinks-erp-1.0.0.jar in this folder and run again.
        pause
        exit /b 1
    )
)

if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Application exited with an error.
    echo Please ensure Java 17 or higher is installed.
    echo.
    pause
)
