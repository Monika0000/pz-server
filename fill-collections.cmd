@echo off
powershell -NoProfile -Command "Set-Clipboard -Value (Get-Content -Raw -Encoding UTF8 -LiteralPath '%~dp0scripts\fill-collections.js')"
if errorlevel 1 (echo Could not copy the script. & pause & exit /b 1)
start "" "https://steamcommunity.com/sharedfiles/filedetails/?id=3865899251"
echo Script copied. In the opened Steam page press F12, open Console, press Ctrl+V and Enter.
pause
