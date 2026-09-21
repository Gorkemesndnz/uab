@echo off
chcp 65001 >nul
setlocal

REM ============================================================
REM  UAB Sinav Sonuc Sistemi - tek tikla baslatma (GELISTIRME modu)
REM  Bu dosyaya cift tiklayin. Uc pencere acilir:
REM    1) PostgreSQL (Docker, arka planda)
REM    2) Backend  -> http://localhost:8080
REM    3) Frontend -> http://localhost:5173
REM  Kapatmak icin: durdur.cmd
REM
REM  Hepsini kap icinde calistirmak isterseniz bu dosyaya degil,
REM  "docker compose up -d" komutuna ihtiyaciniz var -- o zaman arayuz
REM  ayni adreste -- http://localhost:5173 -- acilir. Ikisi ayni anda
REM  calismaz; ikisi de 8080 portuna ihtiyac duyuyor.
REM ============================================================

cd /d "%~dp0"

echo.
echo  ============================================
echo   UAB Sinav Sonuc Sistemi baslatiliyor...
echo  ============================================
echo.

REM --- 1) Docker calisiyor mu? ---
docker info >nul 2>&1
if errorlevel 1 (
    echo  [HATA] Docker Desktop calismiyor.
    echo         Docker Desktop'i acin, balina simgesi yesil olunca
    echo         bu dosyayi tekrar calistirin.
    echo.
    pause
    exit /b 1
)
echo  [1/3] Docker calisiyor.

REM --- 2) Veritabani ---
REM Sadece "postgres" yaziyor, cunku "docker compose up -d" artik backend
REM ve frontend kaplarini da kaldiriyor. Bu dosya GELISTIRME modu icin:
REM backend ve frontend makinede calisir ki kod degisikligi aninda gorunsun.
REM Hepsini kap icinde calistirmak icin dogrudan: docker compose up -d
echo  [2/3] Veritabani baslatiliyor...
docker compose up -d postgres
if errorlevel 1 (
    echo  [HATA] Veritabani baslatilamadi.
    pause
    exit /b 1
)

REM Postgres'in baglanti kabul etmesini bekle. Container "Up" olsa bile
REM icindeki Postgres birkac saniye sonra hazir oluyor; beklemezsek
REM backend baglanamayip kapaniyor.
echo        Veritabaninin hazir olmasi bekleniyor...
set /a _sayac=0
:bekle
docker exec uab-postgres pg_isready -U examresult_app -d examresult >nul 2>&1
if not errorlevel 1 goto hazir
set /a _sayac+=1
if %_sayac% geq 30 (
    echo  [HATA] Veritabani 30 saniyede hazir olmadi.
    echo         "docker logs uab-postgres" ile bakabilirsiniz.
    pause
    exit /b 1
)
timeout /t 1 /nobreak >nul 2>&1 || ping -n 2 127.0.0.1 >nul
goto bekle
:hazir
echo        Veritabani hazir.

REM --- 3) .env kontrolu ---
if not exist "backend\.env" (
    echo.
    echo  [HATA] backend\.env dosyasi yok. JWT anahtari olmadan backend acilmaz.
    echo         Olusturmak icin:
    echo             cd backend
    echo             copy .env.example .env
    echo         Sonra .env icindeki JWT_SECRET degerini doldurun.
    echo.
    pause
    exit /b 1
)

REM --- 4) Backend ve frontend'i ayri pencerelerde ac ---
echo  [3/3] Backend ve frontend ayri pencerelerde aciliyor...
start "UAB Backend"  "%~dp0backend\calistir.cmd"
start "UAB Frontend" "%~dp0frontend\calistir.cmd"

echo.
echo  ============================================
echo   Basladi. Acilmasi ~15 saniye surer.
echo.
echo   Adres    : http://localhost:5173
echo.
echo   Yonetici : 11111111111  /  111111111
echo   Aday     : 12345678901  /  123456789
echo.
echo   Kapatmak icin durdur.cmd dosyasini calistirin.
echo  ============================================
echo.
echo  Tarayici 20 saniye icinde acilacak...
timeout /t 20 /nobreak >nul 2>&1 || ping -n 21 127.0.0.1 >nul
start "" http://localhost:5173

endlocal
