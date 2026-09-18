# Teslim Dokümanı

Sınav sonuçlarının yönetildiği ve adaylara gösterildiği sistem. Bu doküman
sistemi devralan ekip içindir: neyin nasıl kurulacağı, hangi ayarların
zorunlu olduğu ve **neden** öyle olduğu.

---

## 1. Sistem ne yapıyor

- **Yönetici paneli:** sınav ve sonuç kayıtlarının eklenmesi, düzenlenmesi,
  silinmesi; Excel ile toplu içe aktarma
- **Aday tarafı:** kişinin kendi sınav sonucunu görüntülemesi
- **Denetim kaydı:** kim, ne zaman, hangi kaydı görüntüledi/değiştirdi

Teslim sonrası girişin **e-devlet** üzerinden yapılması planlanmıştır
(bkz. bölüm 6).

---

## 2. Bileşenler

| Bileşen | Teknoloji | Port |
|---------|-----------|------|
| Backend | Java 25 + Spring Boot | 8080 |
| Frontend | React + Vite | 5173 (geliştirme) |
| Veritabanı | PostgreSQL 16 | 5433 (geliştirme) |

---

## 3. Kurulum

### 3.1 Veritabanı

Şema **Flyway** ile otomatik oluşur; elle SQL çalıştırmaya gerek yoktur.
Uygulama ilk açılışta gerekli tabloları kurar.

Geliştirme ortamında veritabanı Docker ile ayağa kaldırılır:

```
docker compose up -d
```

Bu, `uab-postgres` adında bir PostgreSQL 16 kabı başlatır ve veriyi
`pgdata` biriminde saklar — kap silinse bile veri durur.

**Sıra önemlidir:** backend açılırken veritabanına bağlanıp Flyway'i
çalıştırır. Veritabanı ayakta değilse uygulama hiç açılmaz. Günlük
çalıştırma sırası: `docker compose up -d` → backend → frontend.

> **Port neden 5433:** `docker-compose.yaml` veritabanını dışarıya 5433
> olarak açıyor (`"5433:5432"`). Kabın kendi içinde port 5432'dir; 5433
> yalnızca geliştirme makinesinde, zaten kurulu olabilecek bir PostgreSQL
> ile çakışmamak içindir. Üretimde böyle bir kısıt yoktur, olağan 5432
> kullanılabilir.

### 3.2 Zorunlu ortam değişkenleri

Aşağıdakiler **tanımlı değilse uygulama açılmaz**. Bu bilinçli bir
tercihtir: eksik ayarla sessizce yanlış yere bağlanmaktansa hata vermesi
güvenlidir.

| Değişken | Açıklama |
|----------|----------|
| `DB_URL` | `jdbc:postgresql://sunucu:5432/examresult` — geliştirmede `localhost:5433` (bkz. aşağıdaki not) |
| `DB_USERNAME` | Veritabanı kullanıcısı |
| `DB_PASSWORD` | Veritabanı parolası |
| `JWT_SECRET` | Oturum imzalama anahtarı — en az 32 karakter |
| `TC_SEARCH_KEY` | TC arama anahtarı — Base64, en az 32 bayt |
| `TC_CIPHER_KEY` | TC şifreleme anahtarı — Base64, **tam** 32 bayt |

İsteğe bağlı:

| Değişken | Varsayılan | Açıklama |
|----------|-----------|----------|
| `SPRING_PROFILES_ACTIVE` | yok | **Üretimde `prod` olmalı** (aşağıya bakınız) |
| `COOKIE_SECURE` | `false` | **HTTPS'te `true` olmalı** |
| `CORS_ALLOWED_ORIGINS` | localhost | Frontend'in gerçek adresi |
| `RATE_LIMIT_TC_REVEAL_PER_MINUTE` | 60 | TC görüntüleme sınırı |
| `RATE_LIMIT_EXCEL_IMPORT_PER_HOUR` | 30 | İçe aktarma sınırı |

### 3.3 Anahtar üretimi

Üç anahtar da **sunucuyu kuran kişi tarafından, sunucunun kendisinde**
üretilmelidir. Anahtar bir sohbete, e-postaya, mesaja veya bilet sistemine
yazıldığı anda sır olmaktan çıkar — paylaşılarak değil, üretildiği yerde
kalarak korunur.

```
python -c "import base64,secrets; print('JWT_SECRET=' + secrets.token_urlsafe(48)); print('TC_SEARCH_KEY=' + base64.b64encode(secrets.token_bytes(32)).decode()); print('TC_CIPHER_KEY=' + base64.b64encode(secrets.token_bytes(32)).decode())"
```

> ### ⚠️ Anahtarları yedekleyin — kurtarma yolu yoktur
>
> `TC_CIPHER_KEY` kaybolursa veritabanındaki TC kimlik numaraları **bir
> daha çözülemez.** Sıfırlama, kurtarma veya destek yolu yoktur;
> şifreleme zaten tam olarak bunu garanti etmek içindir. Veri yerinde
> durur ama okunamaz.
>
> `TC_SEARCH_KEY` kaybolursa **hiç kimse giriş yapamaz** (giriş, TC'nin
> parmak izi üzerinden eşleşir).
>
> **İki ayrı yerde yedekleyin.** Dosyada değil, sunucunun ortam
> değişkeninde tutun.
>
> Anahtarlar sonradan değiştirilirse mevcut kayıtlar okunamaz hale gelir.
> Değiştirilmesi gerekiyorsa veri önce eski anahtarla çözülüp yenisiyle
> yeniden şifrelenmelidir.

### 3.4 Çalıştırma

```
SPRING_PROFILES_ACTIVE=prod java -jar backend.jar
```

> **Geliştirme ortamında `.env` kullanıyorsanız:** bu dosya çalışma
> dizinine göre aranır, durduğu yere göre değil. Uygulama hem depo
> kökünden hem `backend/` içinden çalıştırılabilsin diye iki yol birden
> aranıyor (`application.yaml` → `spring.config.import`). Dosya yine de
> bulunamazsa uygulama `Could not resolve placeholder 'JWT_SECRET'`
> diyerek açılmaz — bu, eksik ayarla sessizce yanlış çalışmasındansa
> hata vermesi tercih edildiği için böyledir. Üretimde `.env`
> kullanılmaz; değişkenler gerçek ortam değişkeni olarak verilir.

Frontend derlemesi:

```
cd frontend && npm run build
```

Çıktı `frontend/dist/` altına düşer (`index.html` + `assets/`). Bu klasör
bir web sunucusundan statik olarak sunulur.

Frontend, API isteklerini aynı kök adrese `/api/...` olarak gönderir. Bu
yüzden web sunucusunda `/api` yolunun backend'e (8080) yönlendirilmesi
gerekir. Alternatif olarak `VITE_API_BASE_URL` ile backend'in tam adresi
verilebilir — ancak o durumda `CORS_ALLOWED_ORIGINS` ayarının da doğru
olması şarttır.

---

## 4. Üretim kontrol listesi

- [ ] `SPRING_PROFILES_ACTIVE=prod` — **açılmazsa** SQL çıktısı ve Swagger
      arayüzü açık kalır. Swagger, API'nin tamamını tek sayfada listeler:
      geliştirirken faydalı, üretimde saldırgana hazır yol haritası.
- [ ] Üç anahtar üretildi ve **iki yere yedeklendi**
- [ ] `CORS_ALLOWED_ORIGINS` frontend'in gerçek adresine ayarlandı
- [ ] Site HTTPS ile sunuluyor
- [ ] `COOKIE_SECURE=true` — **HTTPS kurulduktan sonra**

> **Sıralama önemli:** `COOKIE_SECURE=true` yapıp site hâlâ `http://` ise
> tarayıcı oturum çerezini hiç göndermez. Kullanıcı giriş yapar, sayfa
> yenilenince dışarı atılır. "Uygulama bozuk" sanılır; sebebi bu ayardır.
>
> Ters durum da risklidir: HTTPS varken bu bayrak `false` bırakılırsa çerez
> şifresiz bağlantıdan da gidebilir ve aynı ağdaki biri (kurum ağı, açık
> wifi) yakalayıp oturumu ele geçirebilir.

---

## 5. Güvenlik tasarımı

Devralan ekibin bilmesi gereken kararlar:

### TC kimlik numarası veritabanında açık durmaz

İki sütunda tutulur:

- `candidate_tc_hash` — aranabilir parmak izi (HMAC-SHA256)
- `candidate_tc_cipher` — gösterim için şifreli hali (AES-256-GCM)

Düz numara hiçbir sütunda yoktur. İki **ayrı** anahtar kullanılır ki
birinin sızması diğerini açmasın. Şifrelemede GCM kipi kullanılır: veriyi
gizlemekle kalmaz, kurcalanmış bir kaydı çözerken hata verir.

Liste uçları TC'yi maskeli döner (`*********34`). Açık numara yalnızca ayrı
bir uçtan alınır; o uç hem denetim kaydına yazılır hem hız sınırına tabidir.

### Denetim kaydında da TC açık yazılmaz

`actor_username` dahil. Denetim tablosu kalıcıdır ve her olayda satır
üretir; TC açık yazılsaydı asıl tablodaki şifrelemenin anlamı kalmazdı —
aynı veritabanında, şifresiz, üstelik tarihçe hâlinde dururdu.

Kayıtlar giriş, çıkış, görüntüleme, ekleme, güncelleme ve silmeyi kapsar.
Silme kaydı, kaydın silinmeden önceki hâlini de tutar — kayıt gittikten
sonra geriye kalan tek delil odur.

### Hız sınırı neyi koruyor

Yönetici uçları zaten yetki ister; dışarıdan gelen biri giremez.
Kapatılan açık bu değildir.

Asıl senaryo: **bir yönetici oturumu ele geçerse** (açık bırakılmış
bilgisayar, oltalama, çalınmış oturum) saldırgan TC görüntüleme ucunu
döngüye sokup bütün numaraları dışarı çıkarabilir. Yetkisi "geçerli"
olduğu için ne kimlik doğrulama ne yetkilendirme onu durdurur — ikisi de
*"bu kişi yetkili mi"* diye sorar, *"bu hızda çalışması normal mi"* diye
sormaz. Denetim kaydı bunu görür ama **durdurmaz**.

Sınır kullanıcı bazındadır, IP bazında değil: aynı kurumdan çalışan
yöneticiler tek IP'nin arkasından gelir, IP'ye bağlansaydı koruma
koruduğu insanları birbirine kilitlerdi.

### Oturum yönetimi

Erişim oturumu 15 dakika ve yalnızca bellekte tutulur. Yenileme bilgisi
`HttpOnly` çerezdedir; JavaScript ile okunamaz. Çalınma tespiti vardır:
kullanılmış bir yenileme kaydı tekrar gelirse o zincirin tamamı kapatılır.

Çıkış yapmak oturumu **gerçekten** geçersiz kılar — sunucu tarafında iptal
edilir, sadece tarayıcıdan silinmez.

---

## 6. Tamamlanmamış iş: e-devlet entegrasyonu

Giriş akışının e-devlet tarafı **hazır değildir.** Şu an yerinde
`StubEDevletAuthProvider` adında sahte bir sağlayıcı vardır.

Hazır olan kısım: e-devletten gelen kimliğin sisteme girdiği sınır
katmanı, TC koruması ve kullanıcı eşleştirmesi yazılmış ve testlerle
korunmuştur.

Eksik olan: e-devletin gerçek servisine bağlanan sağlayıcı ve ona ait
giriş ekranı. Bunlar e-devlet entegrasyon dokümantasyonu olmadan
yazılamaz.

---

## 7. Testler

| Katman | Test sayısı |
|--------|-------------|
| Backend | 204 |
| Frontend | 48 |

```
cd backend && ./mvnw test
cd frontend && npm test
```

Testler yalnızca "çalışıyor mu" diye bakmaz; her korumanın **kasıtlı olarak
kırıldığında testin gerçekten kırmızıya döndüğü** doğrulanmıştır. Bu,
korumanın var sanıldığı hâlde çalışmadığı durumu engellemek içindir.

### Sürekli doğrulama (GitHub Actions)

`main`'e her gönderimde ve her PR'da bütün testler **temiz bir Linux
makinesinde** baştan çalışır (`.github/workflows/ci.yml`).

Geliştirme Windows'ta yapıldı, sistem ise Linux sunucuda çalışacak. İki
ortam arasındaki farklar Windows'ta hiç görünmez ve ancak başka birinin
makinesinde ortaya çıkar:

| Fark | Windows'ta | Linux'ta |
|------|-----------|----------|
| Dosya adında büyük/küçük harf | Önemsiz | **Farklı dosya sayılır** |
| Script çalıştırma izni | Kavram yok | **Yoksa açılmaz** |
| Satır sonu (CRLF/LF) | İkisi de olur | **CRLF'li script açılmaz** |
| Varsayılan kodlama | cp1254 | UTF-8 |

Bu yüzden depoda iki ayar var ve **değiştirilmemelidir**:

- `.gitattributes` — satır sonlarını sabitler; `mvnw` gibi script'lerin
  CRLF ile kaydedilip Linux'ta `bad interpreter` hatası vermesini önler
- `backend/mvnw` çalıştırma izniyle (`100755`) kayıtlıdır; CI bu izni
  ayrıca kontrol eder

CI yeşilse kod yalnızca "bir bilgisayarda" değil, teslim edilecek
ortamda da çalışıyor demektir.

---

## 8. Ayrıntılı dokümantasyon

`README.md` — kurulum, her güvenlik kararının gerekçesi
`docs/` — mimari, veri modeli, API sözleşmesi, denetim kaydı, test stratejisi
