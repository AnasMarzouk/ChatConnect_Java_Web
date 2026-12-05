@echo off
cd /d "%~dp0"
if not exist build mkdir build
javac -encoding UTF-8 -d build src\main\java\chatconnect\*.java
if errorlevel 1 goto fin
java -cp build chatconnect.Client
:fin
pause
