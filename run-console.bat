@echo off
REM Compile and run the console (text menu) version (Windows)
if not exist out mkdir out
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -d out @sources.txt
del sources.txt
java -cp out app.Main %*
