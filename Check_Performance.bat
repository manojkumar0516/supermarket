@echo off
setlocal EnableExtensions EnableDelayedExpansion
title ANNACHI SUPERMARKET POS - Speed Check
cd /d "%~dp0"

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
    echo [ERROR] Java 17+ not found.
    pause
    exit /b 1
)

if exist "cooldrinks-erp-1.0.0.jar" (
    "%JAVA_EXE%" -jar "cooldrinks-erp-1.0.0.jar" --perf-check
) else if exist "target\cooldrinks-erp-1.0.0.jar" (
    "%JAVA_EXE%" -jar "target\cooldrinks-erp-1.0.0.jar" --perf-check
) else (
    echo [ERROR] cooldrinks-erp-1.0.0.jar not found.
)
echo.
pause
