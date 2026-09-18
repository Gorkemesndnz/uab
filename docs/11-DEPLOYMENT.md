# Kurulum ve Üretime Alma

Sistemi kuracak ya da devralacak ekip için: neyin nasıl kurulacağı, hangi
ayarların zorunlu olduğu ve **neden** öyle olduğu.

Sistemin ne yaptığı ve hızlı başlangıç için [README](../README.md);
güvenlik kararlarının gerekçeleri için [10-SECURITY.md](10-SECURITY.md).

---

## 1. Bileşenler

| Bileşen | Teknoloji | Port |
|---------|-----------|------|
| Backend | Java 25 + Spring Boot | 8080 |
| Frontend | React + Vite | 5173 (geliştirme) |
| Veritabanı | PostgreSQL 16 | 5433 (geliştirme) |

---

## 2. Kurulum

### 2.1 Veritabanı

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

### 2.2 Zorunlu ortam değişkenleri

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

### 2.3 Anahtar üretimi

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

### 2.4 Çalıştırma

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

## 3. Üretim kontrol listesi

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

## 4. Güvenlik tasarımı

Devralan ekibin bilmesi gereken kararlar ayrı bir dosyada, gerekçeleriyle
birlikte duruyor: **[10-SECURITY.md](10-SECURITY.md)**

Üretim açısından kritik dört başlık:

| Karar | Pratik sonucu |
|---|---|
| TC veritabanında şifreli durur | `TC_SEARCH_KEY` ve `TC_CIPHER_KEY` **kaybolursa veriler okunamaz hale gelir** — yedekleyin, değiştirmeyin |
| Denetim kaydında da TC açık yazılmaz | Log ve denetim tablosu sızsa bile kimlik numaraları çıkmaz |
| Hassas uçlarda hız sınırı var | Ele geçmiş bir yönetici oturumu bütün TC'leri toplu çekemez |
| Oturum sunucu tarafında iptal edilebilir | Çıkış yapmak token'ı gerçekten geçersiz kılar |

---

## 5. Tamamlanmamış iş: e-devlet entegrasyonu

Giriş akışının e-devlet tarafı **hazır değildir.** Şu an yerinde
`StubEDevletAuthProvider` adında sahte bir sağlayıcı vardır.

Hazır olan kısım: e-devletten gelen kimliğin sisteme girdiği sınır
katmanı, TC koruması ve kullanıcı eşleştirmesi yazılmış ve testlerle
korunmuştur.

Eksik olan: e-devletin gerçek servisine bağlanan sağlayıcı ve ona ait
giriş ekranı. Bunlar e-devlet entegrasyon dokümantasyonu olmadan
yazılamaz.

---

## 6. Testler

| Katman | Test sayısı |
|--------|-------------|
| Backend | 203 |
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

## 7. Ayrıntılı dokümantasyon

- [README.md](../README.md) — sistem ne yapıyor, hızlı başlangıç
- [10-SECURITY.md](10-SECURITY.md) — her güvenlik kararının gerekçesi
- [00-ARCHITECTURE.md](00-ARCHITECTURE.md) — mimari ve bütün doküman listesi
- [adr/](adr/README.md) — mimari karar kayıtları
