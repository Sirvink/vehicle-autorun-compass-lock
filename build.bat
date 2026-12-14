@echo off
rem Builds dist\mods\headinglock\headinglock.jar against your Wurm Unlimited install.
rem Usage: build.bat "C:\Program Files (x86)\Steam\steamapps\common\Wurm Unlimited\WurmLauncher"
setlocal
if "%~1"=="" (echo Pass the path to your WurmLauncher folder & exit /b 1)
set WL=%~1
set CP=%WL%\client-patched.jar;%WL%\common.jar;%WL%\modlauncher.jar;%WL%\javassist.jar
if exist build rmdir /s /q build
mkdir build\classes 2>nul
mkdir dist\mods\headinglock 2>nul
dir /s /b src\main\java\*.java > build\sources.txt
javac --release 8 -cp "%CP%" -d build\classes @build\sources.txt || exit /b 1
jar cf dist\mods\headinglock\headinglock.jar -C build\classes . || exit /b 1
echo Built dist\mods\headinglock\headinglock.jar
