@echo off
start "" "https://steamcommunity.com/sharedfiles/filedetails/?id=3865899251"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\copy-fill-script.ps1"
pause
