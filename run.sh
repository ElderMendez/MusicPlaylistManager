#!/bin/sh
# Compile and open the window version (macOS / Linux / Git Bash)
mkdir -p out
javac -d out $(find src -name "*.java") && java -cp out gui.MusicApp "$@"
