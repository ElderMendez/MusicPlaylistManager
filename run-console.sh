#!/bin/sh
# Compile and run the console (text menu) version
mkdir -p out
javac -d out $(find src -name "*.java") && java -cp out app.Main "$@"
