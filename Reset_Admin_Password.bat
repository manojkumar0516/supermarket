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
if /i not "%ok%"=="YES" (
    echo Cancelled. Nothing was changed.
    pause
    exit /b
)

if exist "target\cooldrinks-erp-1.0.0.jar" (
    java -jar "target\cooldrinks-erp-1.0.0.jar" --reset-admin-password
) else (
    java -jar "cooldrinks-erp-1.0.0.jar" --reset-admin-password
)
echo.
pause
