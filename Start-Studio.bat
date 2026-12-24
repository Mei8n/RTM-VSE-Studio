@echo off
setlocal
where javaw.exe >nul 2>&1
if errorlevel 1 (
  echo Java 8 or later is required. Please add javaw.exe to PATH.
  pause
  exit /b 1
)
set "STUDIO=%~dp0RTM-VSE-Studio.jar"
if not exist "%STUDIO%" (
  echo Please extract the complete ZIP before starting Studio.
  pause
  exit /b 1
)
if "%~1"=="" (
  start "" /D "%TEMP%" javaw.exe -jar "%STUDIO%"
) else (
  start "" /D "%TEMP%" javaw.exe -jar "%STUDIO%" "%~f1"
)
