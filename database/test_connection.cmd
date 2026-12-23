@echo off
cd /d "%~dp0"
set "JAR=%USERPROFILE%\.m2\repository\com\mysql\mysql-connector-j\9.7.0\mysql-connector-j-9.7.0.jar"
if not exist "%JAR%" (echo MySQL Java driver not found: "%JAR%" & pause & exit /b 1)
java -cp "%JAR%" TestConnection.java
pause
