@echo off
setlocal EnableExtensions EnableDelayedExpansion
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

set "JAVA_EXE="
for /f "delims=" %%J in ('where java 2^>nul') do (
    if not defined JAVA_EXE set "JAVA_EXE=%%J"
)
if not defined JAVA_EXE (
    for %%R in ("%ProgramFiles%\Eclipse Adoptium" "%ProgramFiles%\Java" "%ProgramFiles%\Microsoft" "%ProgramFiles%\Zulu") do (
        if exist "%%~R" (
            for /d %%D in ("%%~R\*") do (
                if not defined JAVA_EXE if exist "%%~D\bin\java.exe" set "JAVA_EXE=%%~D\bin\java.exe"
            )
        )
    )
)
if not defined JAVA_EXE (
    echo [ERROR] Java 17 or higher is not installed or not in PATH.
    pause
    exit /b 1
)

if exist "cooldrinks-erp-1.0.0.jar" (
    "%JAVA_EXE%" -jar "cooldrinks-erp-1.0.0.jar" --reset-admin-password
) else if exist "target\cooldrinks-erp-1.0.0.jar" (
    "%JAVA_EXE%" -jar "target\cooldrinks-erp-1.0.0.jar" --reset-admin-password
) else (
    echo [ERROR] cooldrinks-erp-1.0.0.jar not found in this folder.
)
echo.
pause
