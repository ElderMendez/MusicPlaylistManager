@echo off
REM Compile and open the window version (Windows)
if not exist out mkdir out
dir /s /b src\*.java > sources.txt
javac -encoding UTF-8 -d out @sources.txt
del sources.txt
start "" javaw -cp out gui.MusicApp %*
