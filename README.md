# UAB — Sınav Sonuç Görüntüleme Platformu

Adayların kendi sınav sonuçlarını görüntüleyebildiği, adminlerin sınav ve
sonuç kayıtlarını (Excel toplu yükleme dahil) yönetebildiği bir platform.

Bu proje **öğrenme amaçlı** geliştirildi — backend, Spring Boot ve Spring
Security'yi sıfırdan öğrenmek için adım adım elle yazıldı. Mimari kararların
gerekçeleri [docs/adr/](docs/adr/README.md) altında ADR (Architecture Decision
Record) olarak kayıtlıdır.

## Teknoloji Yığını

| Katman   | Teknoloji |
|----------|-----------|
| Backend  | Java 25, Spring Boot 4.1.1, Maven, Spring Data JPA, Spring Security (JWT), Flyway |
| Veritabanı | PostgreSQL 16 (Docker) |
| Frontend | React (Vite, Node 24.19.0) — bkz. `frontend/` |
| Test     | JUnit 5, Mockito, Testcontainers |
| API Dokümantasyonu | springdoc-openapi (Swagger UI) |

## Ön Gereksinimler

- [Docker Desktop](https://www.docker.com/products/docker-desktop/)
- JDK 25 ([Oracle](https://www.oracle.com/java/technologies/downloads/) veya eşdeğeri)
- Node.js 24.19.0 (frontend için)
- IntelliJ IDEA (backend) / VS Code (frontend) — opsiyonel ama önerilir

## Kurulum

### Hizli baslangic: `baslat.cmd`

Windows'ta en pratik yol: proje kok dizinindeki **`baslat.cmd`** dosyasina
cift tiklayin. Bu dosya sirasiyla:

1. Docker'in calisip calismadigini kontrol eder,
2. veritabanini baslatir ve **hazir olmasini bekler**,
3. `backend/.env` dosyasinin varligini dogrular,
4. backend ve frontend'i ayri pencerelerde acar,
5. tarayiciyi `http://localhost:5173` adresinde acar.

Kapatmak icin **`durdur.cmd`** dosyasini calistirin; ucunu birden kapatir
(veritabanindaki veriler silinmez).

Servisleri tek tek calistirmak isterseniz `backend\calistir.cmd` ve
`frontend\calistir.cmd` dosyalari da ayni isi tek servis icin yapar.

Asagidaki adimlar bu betiklerin arka planda ne yaptigini anlatir; ilk
kurulumda `.env` dosyasini olusturmak icin **2. adimi** bir kez yapmaniz
gerekir.

---

### 1. Veritabanını ayağa kaldır

Proje kök dizininde:

```bash
docker compose up -d
```

Bu, `uab-postgres` adında bir PostgreSQL 16 container'ı başlatır (host port
`5433`, container içi standart `5432` — 5432 zaten kullanımdaysa diye
kaydırıldı). `docker ps` ile `uab-postgres`'in `Up` durumda olduğunu
doğrulayabilirsin.

### 2. `.env` dosyasını oluştur

Backend, JWT imzalama anahtarını **kaynak koduna gömmez**. Yerel
geliştirmede bu anahtar `backend/.env` dosyasından okunur; o dosya
`.gitignore`'da olduğu için depoya girmez.

```bash
cd backend
cp .env.example .env
```

Sonra `.env` içindeki üç anahtarı da kendi değerlerinle değiştir:

- `JWT_SECRET` — token imzalama anahtarı
- `TC_SEARCH_KEY` — TC arama parmak izi anahtarı
- `TC_CIPHER_KEY` — TC şifreleme anahtarı

`JWT_SECRET` için rastgele bir değer üretmek için:

```bash
python -c "import secrets; print(secrets.token_urlsafe(48))"
```

TC anahtarları Base64 ve 32 baytlık olmalı; her biri için ayrı ayrı:

```bash
python -c "import base64,secrets; print(base64.b64encode(secrets.token_bytes(32)).decode())"
```

### TC kimlik numarası koruması

TC veritabanında **açık tutulmaz**. İki sütuna ayrılır: aranabilir bir
parmak izi (HMAC-SHA256) ve gösterim için geri çözülebilen şifreli hali
(AES-256-GCM). Şifre gibi BCrypt kullanılamıyor, çünkü BCrypt her çağrıda
farklı sonuç verir ve aranamaz — oysa giriş yapan aday kendi kaydını
TC ile buluyor.

Bunun günlük kullanımdaki iki görünür sonucu var:

- **TC ile arama tam 11 hane ister.** Parmak izi TC'nin tamamından
  üretildiği için parçası aranamaz; bu matematiksel bir sınır. Ad ve
  sınav adında parça arama eskisi gibi çalışır.
- **Listede TC maskeli görünür** (`*********01`). Tamamını görmek ayrı
  bir işlem ve o işlem denetim kaydına düşer.

**Anahtarlar kaybolursa veriler okunamaz hale gelir**: parmak izleri
tutmaz (kimse giriş yapamaz) ve kayıtlı TC'ler çözülemez. Üretimde bu
iki anahtarı yedekleyin ve değiştirmeyin.

Bir kez yaptıktan sonra backend'i çalıştırırken her seferinde anahtar
girmen gerekmez — `application.yaml` içindeki `spring.config.import`
satırı `.env` dosyasını kendiliğinden okur.

`JWT_EXPIRATION_MS` (opsiyonel, varsayılan `3600000` = 1 saat) token
geçerlilik süresini milisaniye cinsinden belirler.

**Üretimde `.env` dosyası bulunmaz** — import satırı `optional:` ile
işaretli olduğu için dosya yoksa uygulama yine açılır ve değerler
gerçek ortam değişkenlerinden okunur.

### 3. Backend'i çalıştır

```bash
cd backend
./mvnw spring-boot:run
```

Proje **Java 25** ile derlenir (`pom.xml` içinde `<java.version>25</java.version>`).
Komut satırından derlerken Maven, `JAVA_HOME` değişkeninin gösterdiği JDK'yı
kullanır; bu değişken daha eski bir sürümü gösteriyorsa
`release version 25 not supported` hatası alırsın. Kontrol etmek için:

```bash
java -version
```

Backend `http://localhost:8080` üzerinde ayağa kalkar. İlk çalıştırmada
Flyway migration'ları (`V1__init_schema.sql`, `V2__seed_users.sql`,
`V3__audit_logs_actor_nullable.sql`) otomatik uygulanır ve iki sabit
kullanıcı seed edilir (bkz. Test Kullanıcıları).

### 4. API dokümantasyonu (Swagger UI)

Backend ayaktayken: **http://localhost:8080/swagger-ui.html**

Sağ üstteki **Authorize** butonuna, `/api/auth/login`'den aldığın token'ı
(başına `Bearer` yazmadan, sadece token'ın kendisini) yapıştırarak korumalı
endpoint'leri doğrudan Swagger UI üzerinden deneyebilirsin.

> Swagger üretimde **kapalıdır** — aşağıdaki üretim profiline bakın.

## Üretime Alma

Yukarıdaki adımlar geliştirme içindir. Üretimde uygulama **`prod` profiliyle**
çalıştırılmalıdır:

```bash
java -jar backend.jar --spring.profiles.active=prod
```

Ortam değişkeniyle de verilebilir: `SPRING_PROFILES_ACTIVE=prod`

**Profili açmayı unutmak, aşağıdaki korumaların hiçbirinin uygulanmaması
demektir.** `prod` profili (`application-prod.yaml`) şunları değiştirir:

| Ayar | Geliştirme | Üretim | Neden |
|------|-----------|--------|-------|
| `show-sql` | açık | **kapalı** | Sorgu metinleri tablo/sütun yapısını dışarı verir |
| Swagger / OpenAPI | açık | **kapalı** | API'nin tamamını tek sayfada listeler |
| Hibernate SQL log | debug | **info** | Sorgu parametrelerinde TC parmak izi geçebilir |
| DB bilgileri | dosyada sabit | **ortam değişkeni** | Parola dosyada durmamalı |

Üretimde ayrıca şu ortam değişkenleri **zorunludur** — tanımsızsa uygulama
açılmaz (sessizce yerel veritabanına bağlanmasındansa hata vermesi tercih
edildi):

| Değişken | Açıklama |
|----------|----------|
| `DB_URL` | Veritabanı adresi (`jdbc:postgresql://sunucu:5432/veritabani`) |
| `DB_USERNAME` | Veritabanı kullanıcısı |
| `DB_PASSWORD` | Veritabanı parolası |
| `JWT_SECRET` | Token imzalama anahtarı (en az 32 karakter) |
| `TC_SEARCH_KEY` | TC arama anahtarı (Base64, 32 bayt) |
| `TC_CIPHER_KEY` | TC şifreleme anahtarı (Base64, 32 bayt) |
| `CORS_ALLOWED_ORIGINS` | Frontend'in gerçek adresi |

`CORS_ALLOWED_ORIGINS` verilmezse `localhost:5173` varsayılır; üretimde bu
neredeyse kesinlikle yanlıştır ve frontend backend'e bağlanamaz.

### Giriş deneme sınırı

Ard arda başarısız giriş denemeleri sayılır ve eşiği aşan **geçici olarak**
kilitlenir; süre dolunca kilit kendiliğinden açılır. İki ayrı sayaç çalışır:
hesap bazında (tek bir hesabı hedef alan denemeler) ve IP bazında (tek
kaynaktan çok sayıda farklı hesap denenmesi).

| Değişken | Varsayılan | Açıklama |
|----------|-----------|----------|
| `LOGIN_MAX_ACCOUNT_FAILURES` | 5 | Bir hesap için üst üste hatalı deneme sınırı |
| `LOGIN_MAX_IP_FAILURES` | 20 | Bir IP için hatalı deneme sınırı |
| `LOGIN_LOCK_MINUTES` | 15 | Kilit süresi (dakika) |
| `TRUSTED_PROXIES` | *(boş)* | `X-Forwarded-For` başlığının okunacağı vekil adresleri |

Kilitli bir hesapta **doğru şifre de kabul edilmez** — aksi halde saldırgan
şifreyi bulduğu anda kilidi aşardı.

> **`TRUSTED_PROXIES` neden boş varsayılan:** `X-Forwarded-For` başlığı
> istemci tarafından uydurulabilir. Vekil sunucu yokken bu başlığa güvenmek,
> saldırganın her istekte başlığı değiştirerek IP sınırını tamamen atlaması
> demektir. Uygulama bir vekil/yük dengeleyici **arkasındaysa** vekilin
> adresi buraya yazılmalıdır; yazılmazsa bütün istekler vekilin IP'sinden
> gelmiş görünür ve IP sayacı herkesi tek kovaya koyar.

Sayaçlar **bellekte** tutulur: uygulama yeniden başlarsa sıfırlanır. Bu
bilinçli bir tercih — kilit bilgisi kısa ömürlü ve her başarısız denemede
veritabanına yazmak, saldırı anında en çok yükü en kötü zamanda bindirirdi.
Uygulama birden fazla sunucuda çalıştırılacaksa her sunucunun kendi sayacı
olacağı için eşik pratikte sunucu sayısıyla çarpılır; o durumda sayaçların
paylaşılan bir depoya (Redis vb.) taşınması gerekir.

### Hız sınırı (yetkili çağrılar)

Yukarıdaki giriş sınırıyla **karıştırılmamalı.** O, kim olduğunu
bilmediğimiz *başarısız* denemeleri sayıyor. Bu ise kimliği doğrulanmış,
**yetkisi olan** çağrıları sayıyor — ölçtüğü şey yetkinin *kullanım hızı*.

**Hangi açığı kapatıyor:** hassas uçlar zaten `ROLE_ADMIN` istiyor, yani
dışarıdan gelen biri giremiyor. Kapatılan açık bu değil. Senaryo şu: bir
yönetici oturumu **ele geçerse** (açık bırakılmış bilgisayar, oltalama,
çalınmış token) saldırgan TC açma ucunu döngüye sokup bütün kimlik
numaralarını tek tek dışarı çıkarabilir. Yetkisi "geçerli" olduğu için ne
kimlik doğrulama ne yetkilendirme onu durdurur — ikisi de *"bu kişi yetkili
mi"* diye soruyor, *"bu hızda çalışması normal mi"* diye sormuyor.

Denetim kaydı bu çağrıların hepsini görüyor ama **durdurmuyor** — olay
bittikten sonra okunacak bir kayıt bırakıyor. Hız sınırı, kaydın görmekle
yetindiği şeyi kesen katman.

İkinci fayda **içeriden sızıntı**: yetkisi gerçekten olan bir yönetici de
veriyi toplu çekmeye kalkabilir. "On dakikada dört bin TC açmak" işin
normal akışı değil.

| Uç | Varsayılan sınır | Neyi engelliyor |
|----|------------------|-----------------|
| `GET /api/admin/exam-results/{id}/tc-no` | dakikada 60 | Çalınmış oturumla toplu TC çekme |
| `POST /api/admin/exam-results/import` | saatte 30 | Kaynak tüketme (5 MB × 10.000 satır) |

| Değişken | Varsayılan | Açıklama |
|----------|-----------|----------|
| `RATE_LIMIT_TC_REVEAL_PER_MINUTE` | 60 | TC açma ucu, dakikada |
| `RATE_LIMIT_EXCEL_IMPORT_PER_HOUR` | 30 | Excel içe aktarma, saatte |

**İçe aktarma sınırı neden 30:** ilk yazdığımda 10 koymuştum, düşüktü.
İçe aktarma tek seferlik bir iş değil: yönetici dosyayı yüklüyor, dönen
satır hatalarını görüyor, tabloyu düzeltip tekrar yüklüyor. Tek bir dosya
için bu döngü beş altı denemeyi rahat buluyor; üst üste iki üç sınav
girilen bir öğleden sonra 10 sınırına takılırdı — yani koruma, koruması
gereken insanı bir saat boyunca dışarıda bırakırdı. 30 ile en kötü durum
hâlâ sınırlı: saatte 150 MB / 300.000 satır.

**Eşikler neden bu kadar geniş:** yönetici panelde bir kaydın TC'sini
görmek için tek tek tıklıyor. Dakikada 60 tıklama, gerçek bir insanın elle
yapabileceğinin çok üzerinde — yani normal kullanımı hiç engellemiyor.
Buna karşılık veritabanını boşaltmak isteyen bir script'i saatler süren bir
işe çevirir; o süre içinde denetim kaydındaki `VIEW_TC` yığılması fark
edilebilir hale gelir.

**Sınır kullanıcı bazında, IP bazında değil.** Buradaki tehdit "dışarıdan
gelen yabancı" değil, ele geçmiş ya da kötüye kullanılan bir *yönetici
oturumu*. Aynı kurumda çalışan yöneticiler tek bir dış IP'nin arkasından
görünebilir; IP'ye göre sınırlasaydık birinin yoğun çalışması diğerlerini
de kilitlerdi.

**Sınır yetkilendirmenin yerini almaz.** Yetkisiz istek 401/403 alır, 429
değil — karışsaydı saldırgan "durum kodu 429, demek ki yetkim var" diye
yanlış bilgi edinirdi.

Sayaçlar giriş sınırındaki gibi **bellekte** ve aynı ölçekleme sınırı
geçerli: birden fazla sunucuda eşik sunucu sayısıyla çarpılır.

### Oturum sonlandırma

`POST /api/auth/logout` token'ı iptal listesine alır; o token süresi
dolmadan da geçersiz hale gelir.

Bu uç **kimlik doğrulaması ister**. Kimliği doğrulanmamış bir isteğin
iptal listesine kayıt düşürebilmesi, saldırganın listeyi şişirmesine
izin verirdi; üstelik iptal edilecek oturumu olmayanın çıkış yapacak bir
şeyi de yok.

İptal **token bazında**, kullanıcı bazında değil: telefonundan çıkış
yapan biri bilgisayarındaki oturumunun da düşmesini beklemez.

Listede token'ın kendisi değil, içine gömülü rastgele oturum kimliği
(`jti`) durur. Token bir kimlik bilgisidir; kopyasını veritabanında
tutmak, çalınabilecek şeyin bir örneğini daha üretmek olurdu. `jti`
sızsa bile imzalı token olmadan hiçbir işe yaramaz.

| Değişken | Varsayılan | Açıklama |
|----------|-----------|----------|
| `TOKEN_CLEANUP_MS` | 3600000 (1 saat) | Süresi geçmiş iptal kayıtlarının temizlenme sıklığı |

Liste hem bellekte hem veritabanında tutulur. Bellekteki kopya hız için:
iptal kontrolü her korumalı istekte yapılıyor, her seferinde veritabanına
gitmek en sık çalışan yola bir sorgu eklerdi. Veritabanı ise kalıcı
kaynak — bu olmadan uygulamanın yeniden başlaması bütün iptalleri
unuttururdu, yani çıkış yapılmış bir token yeniden çalışır hale gelirdi.

> **Not:** Giriş deneme sayacı bilinçli olarak yalnızca bellekte tutuluyor
> (yukarı bakınız), burada ise veritabanı da var. Fark şu: sayacın
> kaybolması en fazla saldırgana birkaç deneme hakkı verir; iptal
> bilgisinin kaybolması ise iptal edilmiş token'ı yeniden geçerli kılar.

**Çıkış denetim kaydına yazılır.** Önceden yalnızca girişler
kaydediliyordu; bu, "bu kişi ne zamandan **ne zamana kadar** TC verisine
erişebildi" sorusunun ikinci yarısını cevapsız bırakıyordu. Oturumun
başladığı an biliniyor, bittiği an bilinmiyordu — bir olay incelemesinde
erişim penceresinin üst sınırını koyamamak, alt sınırını bilmek kadar
önemli bir eksik. Giriş e-devletle yapılacağı ve kimlik gerçek bir
vatandaşa karşılık geldiği için bu daha da önemli.

```
LOGIN_SUCCESS | *********11 | b09faff0... | Giriş başarılı | 22:13:46
LOGOUT        | *********11 | b09faff0... | Çıkış yapıldı  | 22:13:54
```

TC burada da **açık yazılmaz** (giriş kayıtlarındaki gerekçenin aynısı:
denetim tablosu kalıcı ve her olayda satır üretiyor; TC açık yazılsaydı
asıl tablodaki şifrelemenin anlamı kalmazdı). İki satırı aynı kişiye
bağlayan şey **arama parmak izi** — maskeli TC ile `*********11` ile biten
herkes aynı görünürdü, parmak izi olmasa oturumun başı ile sonu
birbirine bağlanamazdı.

Kayıt, iptal işlemlerinden **önce** yazılır. Sona konsaydı iptal sırasında
bir hata oluştuğunda denetim izi hiç yazılmazdı — yani en çok bilgi
istediğimiz durumda kayıt sessiz kalırdı.

> **Anahtarları yedekleyin.** `TC_SEARCH_KEY` ve `TC_CIPHER_KEY` kaybolursa
> kayıtlı veriler okunamaz hale gelir: kimse giriş yapamaz ve saklanan TC
> kimlik numaraları çözülemez.

### Güvenlik başlıkları

Backend her yanıta bir dizi başlık ekler. Bunların ortak özelliği: kodu
değiştirmezler, **tarayıcıya "şu davranışa izin verme" derler.** Yani bir
açığı kapatmazlar, açığın sömürülme yolunu kapatırlar.

| Başlık | Değer | Neyi engeller |
|--------|-------|---------------|
| `X-Frame-Options` | `DENY` | Panelin başka bir sayfanın çerçevesine gömülmesi |
| `Content-Security-Policy` | `default-src 'none'; frame-ancestors 'none'` | Aynı korumanın modern karşılığı + API yanıtından kaynak yüklenmesi |
| `X-Content-Type-Options` | `nosniff` | Tarayıcının içerik türünü kendi tahmin etmesi |
| `Referrer-Policy` | `no-referrer` | Dış siteye gidilirken adresimizin sızması |
| `Strict-Transport-Security` | **yalnızca üretimde** | Bağlantının HTTP'ye düşürülmesi |

**Çerçeve koruması neden önemli:** yönetici paneli saldırganın sayfasında
görünmez bir çerçeveye gömülebilseydi, kullanıcıya "buraya tıkla" dedirtip
aslında bizim panelimizdeki bir düğmeye — kendi oturumuyla, kendi
yetkisiyle — bastırabilirdi. Buna tıklama hırsızlığı deniyor. Hem eski
başlığı hem CSP karşılığını gönderiyoruz; eski tarayıcılar CSP'yi, yeni
tarayıcılar eski başlığı yok sayabiliyor.

**HSTS neden sadece üretimde:** bu başlık tarayıcıya "bu adrese bundan
sonra sadece HTTPS ile gel" der ve bunu **hatırlar**. Geliştirmede
gönderilseydi tarayıcı `localhost`'u kalıcı olarak HTTPS'e zorlardı;
`http://localhost` bir daha açılmaz, geri almak için tarayıcı ayarlarından
kayıt temizlemek gerekirdi.

| Değişken | Varsayılan | Açıklama |
|----------|-----------|----------|
| `app.security.headers.hsts-enabled` | `false` (üretimde `true`) | HSTS başlığını açar |

> **Ön koşul:** HSTS, sitenin üretimde **gerçekten HTTPS ile sunulduğunu**
> varsayar. HTTPS yokken bu başlık gönderilirse siteye hiç girilemez hale
> gelir.

### Oturum yenileme (refresh token)

Erişim token'ı **15 dakika** yaşıyor. Tek başına bu kullanılamaz bir
uygulama üretirdi — kullanıcı 15 dakikada bir dışarı atılırdı. İkinci bir
token devreye giriyor.

**Otel benzetmesi:** erişim token'ı oda anahtarı gibidir — kapıları açar,
ama kısa ömürlüdür. Yenileme token'ı resepsiyon kartıdır — hiçbir kapıyı
açmaz, sadece yeni oda anahtarı verdirir, ve 12 saat yaşar.

| | Erişim token'ı | Yenileme token'ı |
|---|---|---|
| Nerede durur | **Yalnızca bellekte** (JS değişkeni) | HttpOnly çerez |
| Ömrü | 15 dakika | 12 saat |
| Ne yapar | Korumalı uçlara girer | Sadece yeni erişim token'ı alır |
| Nereye gider | Her isteğe `Authorization` başlığında | Sadece `/api/auth/refresh` yoluna |
| JavaScript okuyabilir mi | Evet (ama sekme kapanınca yok olur) | **Hayır** |

**Erişim token'ı neden localStorage'da değil:** localStorage'ı JavaScript
okuyabilir; sayfadaki herhangi bir XSS açığı token'ı doğrudan çalardı.
Bellekteki değişken sekme kapanınca kaybolur, kalıcı kopya bırakmaz.
Sayfa yenilendiğinde oturumun düşmemesi, çerezden sessizce yeni token
alınmasıyla sağlanıyor.

**Yenileme token'ı neden çerezde:** 12 saatlik bir token'ı JavaScript'in
okuyabileceği yere koymak korumayı tersine çevirirdi. `HttpOnly` çerezi
JavaScript **hiç göremez** — XSS olsa bile okunamaz.

**Yenileme token'ı neden 12 saat (önce 7 gündü):** 7 gün, oturumun
geceleyip ertesi gün açık bulunması demekti — tarayıcı kapatılıp tekrar
açıldığında yönetici paneli doğrudan geliyor, giriş ekranı hiç
görünmüyordu. Bu panel bütün adayların TC kimlik numaralarına eriştiği
için, ortak veya kurumsal bir bilgisayarda o makineye oturan herkes aynı
yetkiyi şifre sorulmadan devralıyordu.

12 saat bir çalışma gününü tam kapsar: gün içinde tekrar şifre sorulmaz,
ertesi sabah sorulur. Yani koruma, koruduğu insanı gün içinde dışarıda
bırakmıyor.

Değer `JWT_REFRESH_EXPIRATION_MS` ile değiştirilebilir; uzatmadan önce
yukarıdaki senaryonun geri geleceğini hesaba katın.
`RefreshTokenIntegrationTest.yenilemeCerezi_onIkiSaatiAsmaz` bu sınırı
korur — süre uzatılırsa test kırmızıya döner.

**CSRF karşılığı:** çerez `SameSite=Strict` ile işaretli. Saldırganın
sayfasından bizim yenileme ucumuza istek atılsa bile tarayıcı çerezi
**eklemez**; o istek yeni token alamaz. `Path` kısıtı da çerezin her
istekte değil, yalnızca `/api/auth/refresh` yolunda taşınmasını sağlıyor.

#### Hırsızlık tespiti (rotasyon + zincir)

Her yenilemede token **değişiyor**: eskisi `used_at` ile işaretleniyor,
yenisi veriliyor. Kullanılmış bir token ikinci kez gelirse bu tek bir şey
anlamına gelir — **birinde kopyası var.**

O anda hangisinin hırsız olduğunu ayırt etmek mümkün değil (ikisi de aynı
token'ı taşıyor). Bu yüzden `family_id` ile bağlı **bütün zincir**
kapatılıyor: hem saldırgan hem gerçek kullanıcı dışarı atılıyor. Gerçek
kullanıcı tekrar giriş yapar; saldırgan yapamaz.

```
giris     -> T1 verildi
yenileme  -> T1 kullanildi, T2 verildi
T1 tekrar -> HIRSIZLIK: zincirin tamami iptal          (401)
T2 ile    -> zincir kapali oldugu icin bu da reddedilir (401)
```

Token'lar veritabanında **SHA-256 özeti** olarak duruyor, BCrypt ile
değil. BCrypt şifreler için kasıtlı olarak yavaştır — çünkü şifreler kısa
ve tahmin edilebilir. 256-bit rastgele bir token zaten kaba kuvvetle
bulunamaz, ve yenileme her oturum döngüsünde çalışır.

#### Eşzamanlı yenileme

Rotasyon, aynı anda giden iki yenileme isteğini **kendi kendini yıkar**
hale getirir: ikincisi artık kullanılmış token'ı taşır, backend bunu
hırsızlık sayar, kullanıcı sebepsiz dışarı atılır. Frontend bu yüzden
süren isteği bir `ref` içinde tutup eşzamanlı çağrıları **tek isteğe**
indiriyor (`AuthContext > surenYenileme`).

Bu tarayıcıda gerçekten yaşandı: React StrictMode açılış effect'ini iki
kez çalıştırdığı için sayfa yenilemede iki `/refresh` gitti.

| Değişken | Varsayılan | Açıklama |
|----------|-----------|----------|
| `JWT_EXPIRATION_MS` | `900000` (15 dk) | Erişim token'ı ömrü |
| `JWT_REFRESH_EXPIRATION_MS` | `43200000` (12 saat) | Yenileme token'ı ömrü |
| `COOKIE_SECURE` | `false` (üretimde `true`) | Çerez yalnızca HTTPS ile gitsin |
| `REFRESH_CLEANUP_MS` | `3600000` (1 saat) | Süresi dolmuş kayıtların silinme aralığı |

> **Ön koşul:** `COOKIE_SECURE=true` sitenin **gerçekten HTTPS ile
> sunulduğunu** varsayar. HTTPS yokken tarayıcı çerezi hiç göndermez;
> yenileme sessizce çalışmaz ve kullanıcı 15 dakikada bir dışarı atılır.

### E-devlet ile giriş

> **DURUM: sınır katmanı hazır, gerçek entegrasyon bekliyor.**
> E-devlet entegrasyon dokümanı elimizde olmadığı için gerçek doğrulama
> çağrısı **yazılmadı**. Sınır çizildi; sınırın üzerindeki her şey
> (TC koruması, kayıt açma, yetkilendirme, denetim) gerçek ve test edilmiş
> durumda. Doküman geldiğinde tek bir sınıf yazılır.

**Doküman geldiğinde ne yapılacak:** `EDevletAuthProvider` arayüzünün
gerçek bir gerçekleştirimi yazılır ve `StubEDevletAuthProvider` silinir.
Uygulamanın geri kalanı değişmez — arayüzün arkasında HTTP mi, OAuth2 mi,
SAML mi olduğunu hiçbir yer bilmiyor.

| Sınıf | Görev |
|-------|-------|
| `EDevletAuthProvider` | Sınır. Doğrulama kodunu kimliğe çevirir. **Değişecek tek yer.** |
| `StubEDevletAuthProvider` | Geliştirme/test için sahte sağlayıcı. **Üretimde çalışmaz.** |
| `EDevletLoginService` | Kimliği sistemdeki kullanıcıya bağlar, gerekirse kayıt açar |
| `EDevletIdentity` | Doğrulanmış kimlik. `toString()` TC'yi maskeler |

**Uç:** `POST /api/auth/edevlet/login` — gövde: `{"authorizationCode": "..."}`

#### Sahte sağlayıcı üretimde çalışmaz

İki katmanlı koruma var:
1. `@Profile("!prod")` — prod profilinde bean hiç oluşmaz.
2. Açılış kontrolü — prod profili aktifse **uygulama açılmaz**.

İkincisi fazladan görünebilir ama bedeli yok, kazancı büyük: sahte
doğrulayıcının üretimde çalışması, kimlik doğrulamanın tamamen ortadan
kalkması demek olurdu — herkes istediği TC ile girerdi. Sessizce çalışan
bir felaket yerine hiç açılmasın.

Geliştirmede sahte kodun biçimi: `tc:ad:soyad` (örn. `12345678901:Ahmet:Yılmaz`).

#### Kayıt ilk girişte açılır

Aday sonuçları `exam_results` tablosuna yükleniyor, `users`'a değil. Yani
e-devletle giren adayların çoğu sistemde kayıtlı olmayacak. E-devlet kimliği
doğruladıysa kişi gerçektir; kaydı açmamak doğrulanmış bir kullanıcıyı
dışarıda bırakmak olurdu. Sınavı olmayan biri girerse boş liste görür.

Yeni kayıtlarda rol **her zaman** `CANDIDATE`. Dışarıdan gelen bir giriş
asla yönetici hesabı oluşturamaz. Mevcut yönetici hesapları e-devlet
yoluna geçirilmez — bir yöneticinin giriş yolunu dışarıdan gelen bir
istekle değiştirebilmek, yetki yükseltmeye açık kapı bırakırdı.

#### Adaylar şifreyle giremez

E-devlet hesaplarının `login_method` alanı `EDEVLET`; şifre doğrulaması
her hâlükârda reddedilir. `password_hash` sütununda ise BCrypt biçimine
**uymayan** bir işaret değer durur, dolayısıyla hiçbir şifre — boş şifre
dahil — eşleşemez.

Sütunu `NULL`'a açmak yerine bu tercih edildi: `null`'ı "kontrol
gerekmiyor" diye okuyan tek bir kod yolu bütün korumayı devre dışı
bırakabilirdi. Böylece koruma iki katmanlı olur ve birinin unutulması
diğerini düşürmez.

Şifreyle giriş denemesi, hesap e-devlet hesabı olsa bile **şifre hatasıyla
aynı** mesajı döner. "Bu TC e-devlet hesabı" demek, saldırgana hangi
TC'lerin sistemde kayıtlı olduğunu söylerdi.

#### TC bu kapıdan da sızmaz

Yeni bir giriş yolu, TC'nin sisteme girdiği yeni bir kapı demek. Önceki
aşamalarda kapatılan sızıntılar bu kapıdan geri gelmemeli:

| Nokta | Önlem |
|-------|-------|
| Veritabanı | Yalnızca parmak izi + şifreli biçim yazılır; açık sütun yok |
| Denetim kaydı | Maskeleme bu kapıda da geçerli (testle doğrulanıyor) |
| Log satırları | TC maskeli geçer; `EDevletIdentity.toString()` de maskeler |
| Hata mesajları | TC, doğrulama kodu ya da e-devlet'in ham yanıtı geçmez |
| Doğrulama kodu | `EDevletLoginRequest.toString()` değeri yazmaz |

Açık TC yalnızca `EDevletLoginService.authenticate()` içinde, tek bir
metodun ömrü boyunca yaşar. Alan olarak saklanmaz, oturuma konmaz.

Önceki aşamaların korumaları bu kapıda da işler: deneme sınırı (IP bazında)
ve oturum iptali. Yeni bir kapı açıp eski korumaları es geçmek, üç
aşamalık işi tek noktadan boşa çıkarırdı.

## Test Kullanıcıları

Register ekranı yok — sabit iki kullanıcı DB seed migration'ı ile önceden
tanımlı (bkz. [ADR-0011](docs/adr/0011-tc-no-only-login-no-registration.md)):

| Rol      | TC No         | Şifre       |
|----------|---------------|-------------|
| Admin    | `11111111111` | `111111111` |
| Aday     | `12345678901` | `123456789` |

## Testleri Çalıştırma

```bash
cd backend
./mvnw test
```

Unit testler (Mockito, mock repository) ve integration testler
(Testcontainers ile gerçek bir PostgreSQL container'ına karşı) birlikte
çalışır — integration testler için **Docker Desktop'ın açık olması gerekir**.

## Proje Yapısı

```
uab/
├── docker-compose.yaml     # PostgreSQL container tanımı
├── docs/                   # Mimari dokümantasyon + ADR'ler
├── backend/                # Spring Boot uygulaması
│   └── src/main/java/com/uab/backend/
│       ├── entity/         # JPA entity'leri (User, Exam, ExamResult, AuditLog)
│       ├── repository/     # Spring Data JPA repository'leri
│       ├── dto/            # İstek/cevap veri taşıma nesneleri
│       ├── service/        # İş mantığı katmanı
│       ├── controller/     # REST endpoint'leri
│       ├── security/       # JWT üretimi/doğrulaması, filtreler
│       ├── audit/          # AOP + Event tabanlı audit loglama
│       ├── exception/      # Custom exception'lar + merkezi hata yönetimi
│       └── config/         # Spring Security, OpenAPI ayarları
└── frontend/                # React uygulaması (Vite)
```

## Mimari Dokümantasyon

Detaylı mimari kararlar, domain modeli, API sözleşmesi ve test stratejisi
için [docs/](docs/) klasörüne bakabilirsin — özellikle:

- [docs/00-ARCHITECTURE.md](docs/00-ARCHITECTURE.md) — genel mimari
- [docs/01-DOMAIN-MODEL.md](docs/01-DOMAIN-MODEL.md) — entity'ler ve ilişkiler
- [docs/02-API-CONTROLLER-DTO.md](docs/02-API-CONTROLLER-DTO.md) — API katmanı tasarımı
- [docs/09-ROADMAP.md](docs/09-ROADMAP.md) — fazlı geliştirme planı
- [docs/adr/](docs/adr/README.md) — tüm mimari kararların gerekçeleri
