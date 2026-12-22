@echo off
title SUPERMARKET POS - Reset Admin Password
cd /d "%~dp0"
echo ============================================================
echo   RESET ADMIN PASSWORD
echo   The "admin" password will be set back to: admin123
echo   Bills, products and customers are NOT changed.
echo   Close the POS app before continuing.
echo ============================================================
echo.
set /p ok=Type YES and press Enter to reset:
if /i "%ok%"=="Y" set ok=YES
if /i not "%ok%"=="YES" (
    echo Cancelled. Nothing was changed.
    pause
    exit /b
)

where java >nul 2>nul
if %errorlevel% neq 0 (
    echo [ERROR] Java 17 or higher is not installed or not in PATH.
    pause
    exit /b 1
)

if exist "cooldrinks-erp-1.0.0.jar" (
    java -jar "cooldrinks-erp-1.0.0.jar" --reset-admin-password
) else if exist "target\cooldrinks-erp-1.0.0.jar" (
    java -jar "target\cooldrinks-erp-1.0.0.jar" --reset-admin-password
) else (
    echo [ERROR] cooldrinks-erp-1.0.0.jar not found in this folder.
)
echo.
pause
