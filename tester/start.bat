@echo off
set "JAVA=%LOCALAPPDATA%\RuneLite\jre\bin\java.exe"
set "JAR=%~dp0sanity-submissions.jar"
if not exist "%JAVA%" (
	echo RuneLite was not found. Install it from runelite.net first.
	pause
	exit /b 1
)
if not exist "%JAR%" (
	echo The plugin file is missing. Unzip the whole folder first, then run start.bat from it.
	pause
	exit /b 1
)
"%JAVA%" -ea -jar "%JAR%" --developer-mode
if errorlevel 1 pause
