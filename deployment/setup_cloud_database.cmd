@echo off
rem Creates the SmartCold tables in a cloud database. Guide: documentation\deploy-render-vercel.md
setlocal
cd /d "%~dp0"
where python >nul 2>nul || (echo Python was not found. See documentation\setup.md & pause & exit /b 1)
python setup_cloud_database.py %*
echo.
pause
