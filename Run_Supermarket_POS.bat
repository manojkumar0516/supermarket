@echo off
title ANNACHI SUPERMARKET POS - Retail Billing System
echo ============================================================
echo        ANNACHI SUPERMARKET POS - LAUNCHING SYSTEM...
echo ============================================================
echo.
cd /d "%~dp0"

if exist "target\cooldrinks-erp-1.0.0.jar" (
    java -jar "target\cooldrinks-erp-1.0.0.jar"
) else if exist "cooldrinks-erp-1.0.0.jar" (
    java -jar "cooldrinks-erp-1.0.0.jar"
) else (
    echo [INFO] Building executable JAR...
    call mvn.cmd package -DskipTests
    java -jar "target\cooldrinks-erp-1.0.0.jar"
)

if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Unable to launch application.
    echo Please ensure Java 17 or higher is installed and configured in your PATH.
    echo.
    pause
)
