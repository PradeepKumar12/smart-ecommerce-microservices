@ECHO OFF
SETLOCAL
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0mvnw.ps1" %*
EXIT /B %ERRORLEVEL%
