@echo off
chcp 65001 >nul
setlocal

REM ============================================================
REM  UAB Sinav Sonuc Sistemi - durdurma
REM  baslat.cmd ile acilan her seyi kapatir.
REM  NOT: Veritabanindaki veriler SILINMEZ, sadece durur.
REM ============================================================

cd /d "%~dp0"

echo.
echo  Durduruluyor...
echo.

REM --- Backend (8080) ve frontend (5173) sureclerini portlarindan bul ---
REM Pencereleri elle kapatmak yerine portu dinleyen sureci kapatiyoruz;
REM boylece hangi pencere hangisiydi diye ugrasmiyorsunuz.

call :portu_kapat 8080 Backend
call :portu_kapat 5173 Frontend

REM --- Veritabani ---
echo  Veritabani durduruluyor...
docker compose down >nul 2>&1
if errorlevel 1 (
    echo    [not] Veritabani durdurulamadi ^(Docker kapali olabilir^).
) else (
    echo    Veritabani durduruldu. Veriler korundu.
)

echo.
echo  Hepsi kapandi.
echo.
timeout /t 3 /nobreak >nul 2>&1 || ping -n 4 127.0.0.1 >nul
endlocal
exit /b 0


:portu_kapat
REM %1 = port numarasi, %2 = ekranda gorunecek ad
set "_bulundu="
for /f "tokens=5" %%p in ('netstat -ano ^| findstr /r /c:":%1 .*LISTENING"') do (
    taskkill /PID %%p /F /T >nul 2>&1
    set "_bulundu=1"
)
if defined _bulundu (
    echo  %2 durduruldu ^(port %1^).
) else (
    echo  %2 zaten calismiyordu.
)
exit /b 0
