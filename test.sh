#!/bin/sh
# Compile and run the test suite
mkdir -p out
javac -d out $(find src test -name "*.java") && java -cp out TestRunner
