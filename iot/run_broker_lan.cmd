@echo off
rem Starts the MQTT broker for the real ESP32. Devices in your Wi-Fi network can connect.
setlocal
set "PATH=%PATH%;C:\Program Files\mosquitto"
cd /d "%~dp0broker"
where mosquitto >nul 2>nul || (echo Mosquitto was not found. See documentation\phase5-iot.md & pause & exit /b 1)
if not exist ..\private\broker_passwords.txt (echo Run setup_iot.cmd first. & pause & exit /b 1)
echo The MQTT broker accepts devices in your Wi-Fi network, on port 1884.
echo Keep this window open. Stop it with Ctrl+C.
echo.
mosquitto -c lan.conf
echo.
echo The broker has stopped. If you see "Only one usage of each socket address", it is already running in another window.
pause
