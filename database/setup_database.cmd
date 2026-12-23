@echo off
cd /d "%~dp0"
if "%MYSQL_ARGS%"=="" set "MYSQL_ARGS=-u root -p"
echo Setting up the SmartCold database. Type your MySQL root password when asked.
mysql %MYSQL_ARGS% --default-character-set=utf8mb4 --table -e "source run_all.sql"
if errorlevel 1 (echo Setup stopped. Read the message above.) else (echo Setup finished.)
pause
