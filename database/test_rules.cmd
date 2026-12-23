@echo off
cd /d "%~dp0"
if "%MYSQL_ARGS%"=="" set "MYSQL_ARGS=-u root -p"
echo Testing the database rules. Every test should show an ERROR. Type your MySQL root password when asked.
mysql %MYSQL_ARGS% --default-character-set=utf8mb4 --force --table < test_rules.sql
pause
