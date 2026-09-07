@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion

REM ============================================================
REM  UAB Backend baslatici
REM  baslat.cmd bunu ayri bir pencerede cagirir; dogrudan cift
REM  tiklayarak da calistirabilirsiniz.
REM ============================================================

cd /d "%~dp0"

REM --- Java 25 kontrolu -------------------------------------------------
REM Proje Java 25 ile derleniyor (bkz. pom.xml). JAVA_HOME daha eski bir
REM JDK'yi gosteriyorsa Maven onu kullanir ve uygulama su hatayla kapanir:
REM   UnsupportedClassVersionError ... class file version 69.0
REM Bu yuzden Java 25'i once kurulu yerlerde ariyoruz; bulamazsak
REM JAVA_HOME'da ne varsa onunla devam edip Maven'in karar vermesine
REM birakiyoruz.

for %%d in (
    "C:\Program Files\Java\jdk-25.0.4"
    "C:\Program Files\Java\jdk-25"
    "C:\Program Files\Eclipse Adoptium\jdk-25"
) do (
    if not defined _java25 (
        if exist "%%~d\bin\java.exe" set "_java25=%%~d"
    )
)

REM Yukaridaki sabit yollar tutmazsa, jdk-25* ile baslayan klasorleri tara.
if not defined _java25 (
    for /d %%d in ("C:\Program Files\Java\jdk-25*" "C:\Program Files\Eclipse Adoptium\jdk-25*") do (
        if exist "%%~fd\bin\java.exe" set "_java25=%%~fd"
    )
)

if defined _java25 (
    set "JAVA_HOME=!_java25!"
) else (
    echo  [UYARI] Java 25 bulunamadi, JAVA_HOME'daki surum denenecek.
    echo          Hata alirsaniz https://adoptium.net adresinden JDK 25 kurun.
    echo.
)

if not exist "%JAVA_HOME%\bin\java.exe" (
    echo.
    echo  [HATA] Calistirilabilir bir Java bulunamadi.
    echo         JDK 25 kurun ^(https://adoptium.net^) veya JAVA_HOME'u ayarlayin.
    echo.
    pause
    exit /b 1
)

echo  Java    : %JAVA_HOME%
echo  Backend baslatiliyor... ^(http://localhost:8080^)
echo.

call ".\mvnw.cmd" spring-boot:run

echo.
echo  Backend kapandi. Pencereyi kapatabilirsiniz.
pause
endlocal
