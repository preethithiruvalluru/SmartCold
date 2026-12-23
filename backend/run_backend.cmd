@echo off
rem Builds and starts the SmartCold backend. Stop it with Ctrl+C.
setlocal
cd /d "%~dp0"
where java >nul 2>nul || (echo Java was not found. Install JDK 21 or newer. & pause & exit /b 1)
where mvn >nul 2>nul || (echo Maven was not found. See documentation\setup.md & pause & exit /b 1)
echo Building the backend. The first time can take a few minutes...
call mvn -B -ntp -q -DskipTests package
if errorlevel 1 (
  echo.
  echo The build failed. If the backend is already running in another window, stop it there with Ctrl+C first.
  pause
  exit /b 1
)
echo Starting...
java -jar target\smartcold-backend.jar
echo.
echo The backend has stopped. If you did not stop it yourself, look above for "Access denied",
echo which means the database password was wrong. Other causes are in documentation\phase3-backend.md
pause
