@echo off
cd /d "%~dp0"
if not exist build mkdir build
javac -encoding UTF-8 -d build CardDatabase.java CardCollectionApp.java DatabaseTests.java
if errorlevel 1 goto end
java -cp "build;lib/*" DatabaseTests db.properties --test
:end
pause
