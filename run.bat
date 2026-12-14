@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

where javac >nul 2>&1
if errorlevel 1 (
    echo Error: Java 17+ JDK was not found in PATH.
    echo Install JDK 17 or newer, or open this folder in Eclipse and run src\com\denguewatch\Main.java.
    pause
    exit /b 1
)

if not exist bin mkdir bin

set "SRC_LIST=%TEMP%\denguewatch_sources_%RANDOM%.txt"
if exist "%SRC_LIST%" del "%SRC_LIST%"
for /R src %%F in (*.java) do (
    set "SRC_PATH=%%~fF"
    set "SRC_PATH=!SRC_PATH:\=/!"
    >>"%SRC_LIST%" echo "!SRC_PATH!"
)

javac --release 17 -d bin "@%SRC_LIST%"
set "COMPILE_ERR=%errorlevel%"
if exist "%SRC_LIST%" del "%SRC_LIST%"
if not "%COMPILE_ERR%"=="0" (
    echo Compilation failed.
    pause
    exit /b %COMPILE_ERR%
)

java -cp "bin;resources" com.denguewatch.Main
