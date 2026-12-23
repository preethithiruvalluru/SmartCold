@echo off
rem Starts the SmartCold website and opens it in the browser. Stop it with Ctrl+C.
setlocal
cd /d "%~dp0"
where npm >nul 2>nul || (echo Node.js was not found. See documentation\setup.md & pause & exit /b 1)
if not exist node_modules (
  echo Downloading the libraries. This happens only the first time...
  call npm ci --no-fund
  if errorlevel 1 (
    echo.
    echo The download failed. Check your internet connection and try again.
    pause
    exit /b 1
  )
)
echo The backend must be running too: backend\run_backend.cmd
call npm run dev -- --open
echo.
echo The website has stopped. If it says "Port 5173 is already in use", it is already running in another window.
pause
