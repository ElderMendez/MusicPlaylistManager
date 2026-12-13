#!/bin/sh
# Compile and run (macOS / Linux / Git Bash)
mkdir -p out
javac -d out $(find src -name "*.java") && java -cp out app.Main "$@"
