@echo off
cd /d "%~dp0"
if not exist build mkdir build
javac -encoding UTF-8 -d build src\main\java\chatconnect\*.java
if errorlevel 1 goto fin
xcopy /E /I /Y src\main\resources\web build\web >nul
java -cp build chatconnect.Server
:fin
pause
