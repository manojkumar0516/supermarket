@echo off
title MALLIKA AGENCY - Business Billing & Stock Management ERP
echo ============================================================
echo           MALLIKA AGENCY ERP - STARTING...
echo ============================================================
echo.
java -jar cooldrinks-erp-1.0.0.jar
if %errorlevel% neq 0 (
    echo.
    echo [ERROR] Unable to launch application.
    echo Please make sure Java 17 or higher is installed on this PC.
    echo Download Java 17: https://adoptium.net/temurin/releases/?version=17
    echo.
    pause
)
