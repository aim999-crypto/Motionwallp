@echo off
if not exist "%~dp0gradle\wrapper\gradle-wrapper.jar" (
  echo gradle-wrapper.jar missing. Run: gradle wrapper --gradle-version 8.9
  exit /b 1
)
java -classpath "%~dp0gradle\wrapper\gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain %*
