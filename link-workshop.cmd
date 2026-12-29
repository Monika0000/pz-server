@echo off
chcp 65001 >nul
rem Игра видит свои моды в Zomboid\Workshop. Ссылка вместо копии: игра сама записывает ID в workshop.txt репозитория.
for /d %%M in ("%~dp0workshop\*") do (
    if exist "%USERPROFILE%\Zomboid\Workshop\%%~nxM" (
        echo Уже есть: %%~nxM
    ) else (
        mklink /J "%USERPROFILE%\Zomboid\Workshop\%%~nxM" "%%~fM"
    )
)
pause
