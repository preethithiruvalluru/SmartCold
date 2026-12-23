@echo off
cd /d "%~dp0"
if "%MYSQL_ARGS%"=="" set "MYSQL_ARGS=-u root -p"
echo Creating the database account for the application. Type your MySQL root password when asked.
echo Copy the "generated password" shown below and keep it private. It is shown only once.
echo If no password table appears, the account already exists and keeps its old password.
mysql %MYSQL_ARGS% --table < app_user.sql
pause
