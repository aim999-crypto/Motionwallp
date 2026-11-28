#!/bin/sh
# Minimal launcher. gradle-wrapper.jar is a binary that could not be produced offline.
# Generate it once with:  gradle wrapper --gradle-version 8.9
# The GitHub Actions workflow does not need this file (it uses setup-gradle).
DIR="$(cd "$(dirname "$0")" && pwd)"
JAR="$DIR/gradle/wrapper/gradle-wrapper.jar"
if [ ! -f "$JAR" ]; then
  echo "gradle-wrapper.jar missing. Run: gradle wrapper --gradle-version 8.9" >&2
  exit 1
fi
exec java -classpath "$JAR" org.gradle.wrapper.GradleWrapperMain "$@"
