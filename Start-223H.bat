@echo off
setlocal
cd /d "%~dp0"
set "p=%~1"
if not defined p set "p=projects\Q-223H.rtmstudio"
java -jar "RTM-VSE-Studio-0.9.5.jar" "%p%"
if errorlevel 1 pause
