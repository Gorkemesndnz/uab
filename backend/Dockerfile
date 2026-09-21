# Backend imaji -- iki asamali.
#
# NEDEN IKI ASAMA: derlemek icin JDK, Maven ve butun kaynak kod gerekiyor;
# calistirmak icin yalnizca bir JRE ve tek bir jar gerekiyor. Tek asamali
# yazilsaydi derleyici ve kaynak kod da imaja girer, sunucuya tasinan paket
# birkac kat buyurdu -- ustelik icinde calisma aninda hic kullanilmayan bir
# derleyici tasiyarak. Asagidaki "FROM ... AS derleme" asamasi imaja girmez;
# ondan yalnizca uretilen jar kopyalanir.

# --- 1. asama: derleme ----------------------------------------------------
FROM eclipse-temurin:25-jdk AS derleme

WORKDIR /derleme

# mvnw (Maven sarmalayicisi): Maven'in kendisini indirir, yani makinede
# Maven kurulu olmasi gerekmez. Surumu depoda sabit
# (.mvn/wrapper/maven-wrapper.properties), boylece herkes ayni Maven'i kullanir.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/ src/

# --mount=type=cache: indirilen bagimliliklar imajin icine degil Docker'in
# onbellegine yazilir. Ilk derleme yavas, sonrakiler hizli; buna karsilik
# ~/.m2 klasoru imajda tasinmaz.
#
# -DskipTests: testler burada calismaz. Onlari CI calistiriyor
# (.github/workflows/ci.yml) ve orada calismalari gerekiyor. Imaj
# derlenirken de calistirmak ayni isi ikinci kez yapip her
# "docker compose up" komutunu dakikalarca uzatirdi.
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -DskipTests package

# --- 2. asama: calisma ----------------------------------------------------
FROM eclipse-temurin:25-jre-alpine

# Uygulama root olarak calismaz. Kapta bir acik bulunursa saldirgan
# dogrudan root yetkisiyle degil, hicbir seye yetkisi olmayan bir
# kullaniciyla baslar.
RUN addgroup -S uab && adduser -S -G uab uab

WORKDIR /uygulama

# Denetim kaydi (audit.log) buraya yazilir -- bkz. logback-spring.xml.
# Klasoru onceden acip sahipligini veriyoruz: uab kullanicisinin /uygulama
# altinda klasor yaratma yetkisi yok, dosya acilamayinca uygulama patlardi.
RUN mkdir -p /uygulama/logs && chown -R uab:uab /uygulama

COPY --from=derleme --chown=uab:uab /derleme/target/*.jar uygulama.jar

# Logback bu yolu okur. Varsayilani "logs" -- yani CALISMA DIZININE goreli.
# Burada mutlak yazmak, kabin nereden baslatildigindan bagimsiz olarak
# denetim kaydinin compose'un bagladigi birime dusmesini garanti eder.
ENV LOG_DIR=/uygulama/logs

USER uab
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "uygulama.jar"]
