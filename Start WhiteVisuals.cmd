@echo off
cd /d "%~dp0launcher"
if not exist "node_modules\electron\dist\electron.exe" (
  echo Electron fehlt. Im Ordner "launcher" einmal "npm install" ausfuehren.
  pause
  exit /b 1
)
start "" "node_modules\electron\dist\electron.exe" .
