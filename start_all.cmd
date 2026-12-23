@echo off
rem Opens SmartCold in five windows: MQTT broker, prediction service, backend, website and simulator.
rem Type the database password in the window "SmartCold backend".
setlocal
cd /d "%~dp0"
if not exist iot\private\broker_passwords.txt (echo Run iot\setup_iot.cmd first. & pause & exit /b 1)
start "SmartCold broker" cmd /c iot\run_broker.cmd
start "SmartCold predictions" cmd /c ml-model\run_ml.cmd
start "SmartCold backend" cmd /c backend\run_backend.cmd
start "SmartCold website" cmd /c frontend\run_frontend.cmd
start "SmartCold simulator" cmd /c iot\run_simulator.cmd
