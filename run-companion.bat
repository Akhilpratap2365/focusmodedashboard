@echo off
echo Compiling and launching FocusMode Windows Desktop Companion...
call mvnw.cmd -q test-compile
if errorlevel 1 (
  echo Build failed. Make sure Java 17+ is installed.
  pause
  exit /b 1
)
java -cp target\classes com.focusmode.companion.FocusCompanionApp
