@echo off
chcp 65001 >nul
REM Frontend'i baslatir. baslat.cmd bunu ayri bir pencerede cagirir,
REM ama dogrudan cift tiklayarak da calistirabilirsiniz.
cd /d "%~dp0"
echo Frontend baslatiliyor... (http://localhost:5173)
echo.
call npm run dev
echo.
echo Frontend kapandi. Pencereyi kapatabilirsiniz.
pause
