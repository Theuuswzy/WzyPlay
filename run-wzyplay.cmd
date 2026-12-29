@echo off
setlocal
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-wzyplay.ps1" %*
exit /b %ERRORLEVEL%
