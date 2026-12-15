#!/bin/bash
# Builds dist/golgi-tumor-study-0.1.0.jar (plain JDK 21+, no dependencies), runs the checks and the synthetic demo.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p out dist
work=$(mktemp -d "$PWD/out/build.XXXXXX")
trap 'rm -rf "$work"' EXIT
javac -encoding UTF-8 -d "$work/classes" src/golgi/study/*.java
printf 'Main-Class: golgi.study.Main\nImplementation-Version: 0.1.0\n' > "$work/manifest"
jar cfm dist/golgi-tumor-study-0.1.0.jar "$work/manifest" -C "$work/classes" golgi
javac -encoding UTF-8 -cp dist/golgi-tumor-study-0.1.0.jar -d "$work/tests" tests/*.java
java -ea -cp "$work/tests:dist/golgi-tumor-study-0.1.0.jar" golgi.study.Check
java -cp "$work/tests:dist/golgi-tumor-study-0.1.0.jar" golgi.study.MakeDemo demo/input
java -jar dist/golgi-tumor-study-0.1.0.jar demo/input/study.properties demo/report
