@echo off
rem Creates the MQTT passwords. Run it once. Your Wi-Fi details in secrets.h are kept.
setlocal
cd /d "%~dp0"
where python >nul 2>nul || (echo Python was not found. See documentation\setup.md & pause & exit /b 1)
python setup_iot.py %*
echo.
pause
