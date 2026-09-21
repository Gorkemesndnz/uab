# Kurulum ve Üretime Alma

Sistemi kuracak ya da devralacak ekip için: neyin nasıl kurulacağı, hangi
ayarların zorunlu olduğu ve **neden** öyle olduğu.

Sistemin ne yaptığı ve hızlı başlangıç için [README](../README.md);
güvenlik kararlarının gerekçeleri için [10-SECURITY.md](10-SECURITY.md).

---

## 1. Bileşenler

| Bileşen | Teknoloji | Docker ile | Geliştirme modunda |
|---------|-----------|-----------|--------------------|
| Frontend | React + Vite, nginx ile sunulur | 5173 | 5173 (Vite dev sunucusu) |
| Backend | Java 25 + Spring Boot | 8080 | 8080 |
| Veritabanı | PostgreSQL 16 | 5433 | 5433 |

Üçü de `docker-compose.yaml` içinde tanımlıdır; `docker compose up -d`
hepsini birlikte ayağa kaldırır. Geliştirme modunda yalnızca veritabanı
kapta çalışır, diğer ikisi doğrudan makinede — sebebi [§2.2](#22-geliştirme-modu).

---

## 2. Kurulum

### 2.1 Docker ile ayağa kaldırma

```
docker compose up -d
```

Üç kap birlikte kalkar ve **birbirini doğru sırada bekler**: backend,
PostgreSQL bağlantı kabul edene kadar başlamaz; frontend'in nginx'i de
backend ayağa kalkana kadar beklemek zorundadır, çünkü `backend` adını
açılışta bir kez çözer ve bulamazsa hiç açılmaz.

Şema **Flyway** ile otomatik oluşur; elle SQL çalıştırmaya gerek yoktur.
Veri `pgdata` biriminde durur — kap silinse bile veri kalır. Denetim kaydı
(`audit.log`) da ayrı bir birimde tutulur, aynı nedenle.

Tarayıcıda açılacak adres **http://localhost:5173** — geliştirme modundakiyle
aynı. Bilinçli: sistemi hangi yolla çalıştırdığından bağımsız olarak akılda
tutulacak tek bir adres var.

> **Neden frontend'in önünde nginx var:** derlenmiş React yalnızca statik
> dosyalardır, sunucuda Node'a ihtiyaç yoktur. nginx ayrıca `/api`
> isteklerini backend'e iletir; böylece tarayıcı açısından her şey tek
> adresten gelir, CORS hiç devreye girmez ve oturum çerezi sorunsuz taşınır.

> **Vekil arkasında gerçek istemci IP'si:** bütün istekler nginx üzerinden
> geçtiği için backend'in gördüğü adres herkes için aynı olurdu — ve IP
> bazlı giriş kilidi (20 başarısız deneme) tek bir kullanıcının hatasıyla
> **herkesi** 15 dakika dışarıda bırakırdı. Bu yüzden compose, nginx'e sabit
> bir adres verir ve backend'e `TRUSTED_PROXIES` ile "yalnızca bu adresten
> gelen `X-Forwarded-For` başlığına güven" der. nginx başlığı her seferinde
> `$remote_addr` ile sıfırdan yazar; istemcinin gönderdiği değer korunmaz,
> yoksa başlık uydurularak kilit atlanabilirdi.

> **Port neden 5433:** `docker-compose.yaml` veritabanını dışarıya 5433
> olarak açıyor (`"5433:5432"`). Kabın kendi içinde port 5432'dir; 5433
> yalnızca geliştirme makinesinde, zaten kurulu olabilecek bir PostgreSQL
> ile çakışmamak içindir. Üretimde böyle bir kısıt yoktur, olağan 5432
> kullanılabilir.

**Bu compose dosyası yerel kullanım içindir.** Üretim için eksikleri:
HTTPS yoktur, `prod` profili kapalıdır (Swagger ve SQL çıktısı açık kalır)
ve veritabanı parolası dosyanın içinde durur. Üretim kontrol listesi
[§3](#3-üretim-kontrol-listesi).

### 2.2 Geliştirme modu

Kap içindeki kod anında yenilenmez; bir satır değiştirip sonucu görmek için
imajı baştan derlemek gerekir. Geliştirirken bu yüzden yalnızca veritabanı
kapta bırakılır:

```
docker compose up -d postgres
cd backend && ./mvnw spring-boot:run
cd frontend && npm run dev
```

**Sıra önemlidir:** backend açılırken veritabanına bağlanıp Flyway'i
çalıştırır. Veritabanı ayakta değilse uygulama hiç açılmaz.

İki yol **aynı anda çalışmaz** — ikisi de 8080 portunu kullanır. Geçiş
yaparken önce çalışanı kapatın.

### 2.3 Zorunlu ortam değişkenleri

Aşağıdakiler **tanımlı değilse uygulama açılmaz**. Bu bilinçli bir
tercihtir: eksik ayarla sessizce yanlış yere bağlanmaktansa hata vermesi
güvenlidir.

| Değişken | Açıklama |
|----------|----------|
| `DB_URL` | `jdbc:postgresql://sunucu:5432/examresult` — yalnızca `prod` profilinde zorunlu |
| `DB_USERNAME` | Veritabanı kullanıcısı — yalnızca `prod` profilinde zorunlu |
| `DB_PASSWORD` | Veritabanı parolası — yalnızca `prod` profilinde zorunlu |
| `JWT_SECRET` | Oturum imzalama anahtarı — en az 32 karakter |
| `TC_SEARCH_KEY` | TC arama anahtarı — Base64, en az 32 bayt |
| `TC_CIPHER_KEY` | TC şifreleme anahtarı — Base64, **tam** 32 bayt |

> **Yereldeki compose dosyası bu üç `DB_*` değişkenini kullanmaz.** `prod`
> profili kapalı olduğu için veritabanı adresi `application.yaml`'dan gelir;
> compose onu `SPRING_DATASOURCE_URL` ile ezer, çünkü oradaki varsayılan
> (`localhost:5433`) geliştirme makinesine göre yazılmıştır ve kabın içinde
> `localhost` kabın kendisidir. Üç anahtar ise her iki durumda da zorunludur;
> compose onları `backend/.env` dosyasından okur.

İsteğe bağlı:

| Değişken | Varsayılan | Açıklama |
|----------|-----------|----------|
| `SPRING_PROFILES_ACTIVE` | yok | **Üretimde `prod` olmalı** (aşağıya bakınız) |
| `COOKIE_SECURE` | `false` | **HTTPS'te `true` olmalı** |
| `CORS_ALLOWED_ORIGINS` | localhost | Frontend'in gerçek adresi |
| `RATE_LIMIT_TC_REVEAL_PER_MINUTE` | 60 | TC görüntüleme sınırı |
| `RATE_LIMIT_EXCEL_IMPORT_PER_HOUR` | 30 | İçe aktarma sınırı |

### 2.4 Anahtar üretimi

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

### 2.5 Üretimde çalıştırma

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

Üçüncü bir iş daha var: `docker compose up --build` ile **üç katmanı birden**
ayağa kaldırır ve arayüzün gerçekten açıldığını, `/api` yolunun backend'e
ulaştığını ve React Router adreslerinin 404 vermediğini kontrol eder.

Bu, kaynak kodu doğrulayan iki işin göremediği hataları yakalar: testler
geçse bile imaj derlenmeyebilir (eksik dosya, `.dockerignore`'a takılan bir
yol) ya da imajlar derlenip kaplar birbirini bulamayabilir. Bu hataların
hiçbiri `mvnw test` veya `npm test` ile görünmez — sistemi kurmaya çalışan
kişi görür.

CI yeşilse kod yalnızca "bir bilgisayarda" değil, teslim edilecek
ortamda da çalışıyor demektir.

---

## 7. Ayrıntılı dokümantasyon

- [README.md](../README.md) — sistem ne yapıyor, hızlı başlangıç
- [10-SECURITY.md](10-SECURITY.md) — her güvenlik kararının gerekçesi
- [00-ARCHITECTURE.md](00-ARCHITECTURE.md) — mimari ve bütün doküman listesi
- [adr/](adr/README.md) — mimari karar kayıtları
