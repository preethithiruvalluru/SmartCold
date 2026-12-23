@echo off
rem Starts the simulated devices. Type help in the window to see what you can do.
setlocal
cd /d "%~dp0simulator"
where python >nul 2>nul || (echo Python was not found. See documentation\setup.md & pause & exit /b 1)
python -c "import paho.mqtt" >nul 2>nul
if errorlevel 1 (
  echo Downloading the MQTT library for Python. This happens only the first time...
  python -m pip install --user --disable-pip-version-check -q -r requirements.txt
  if errorlevel 1 (echo The download failed. Check your internet connection. & pause & exit /b 1)
)
python simulator.py %*
echo.
pause
