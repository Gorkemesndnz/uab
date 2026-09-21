# Test Stratejisi

**203 backend testi** (118 entegrasyon + 85 birim) ve **48 frontend testi**.
Her ikisi de her push ve pull request'te Linux üzerinde yeniden koşuyor
(bkz. [11-DEPLOYMENT.md](11-DEPLOYMENT.md#sürekli-doğrulama-github-actions)).

## 1. Felsefe

Sorulan soru "çalışıyor mu" değil, **"bu nasıl bozulur?"**. Happy-path testi
bir şeyin bir kez çalıştığını gösterir; asıl değer yetkisiz erişim, geçersiz
veri, sınır değerler ve iş kuralı ihlallerinde. Bu yüzden testlerin çoğunluğu
negatif senaryo.

İkinci kural: **test, davranışı sınar, gerçekleştirimi değil.** "Şu metot şu
metodu çağırdı mı" diye soran test, kod her yeniden düzenlendiğinde kırılır ama
hiçbir hatayı yakalamaz. Gerekçe:
[ADR-0010](adr/0010-behavior-focused-edge-case-testing.md).

## 2. Klasör Yapısı

Testler **ayrı bir `unit/` + `integration/` ağacında değil, sınadıkları sınıfın
paketinin yanında** duruyor:

```
backend/src/test/java/com/uab/backend/
├── SecurityBehaviorIntegrationTest.java      7   yetki sinirlari
├── ValidationBehaviorIntegrationTest.java   12   gecersiz girdi
├── audit/
│   ├── AuditTcLeakIntegrationTest.java       2   denetim kaydina TC sizmasi
│   └── FieldChangesTest.java                 7   alan degisikligi ozeti
├── config/ProdProfileConfigTest.java         6   prod profili zorunluluklari
├── controller/
│   ├── ExamControllerIntegrationTest.java    5
│   ├── ExcelImportIntegrationTest.java      14   satir bazli hata raporu
│   ├── PaginationAndAuditIntegrationTest    16   sayfalama + denetim kaydi
│   └── TcNoProtectionIntegrationTest.java   11   maskeleme ve acma ucu
├── crypto/TcNoProtectorTest.java            19   parmak izi + sifreleme
├── edevlet/
│   ├── EDevletLoginIntegrationTest.java     13
│   ├── EDevletProviderCheckTest.java         3
│   └── StubEDevletAuthProviderTest.java      9
├── security/
│   ├── LoginAttemptServiceTest.java          8
│   ├── LoginThrottlingIntegrationTest.java   5   hesap/IP kilidi
│   ├── LogoutIntegrationTest.java            8
│   ├── RateLimitIntegrationTest.java         7
│   ├── RateLimitServiceTest.java            10
│   ├── RefreshTokenIntegrationTest.java     13   rotasyon + hirsizlik tespiti
│   ├── SecurityHeadersIntegrationTest.java   5
│   └── TokenRevocationServiceTest.java       7
└── service/
    ├── ExamResultServiceTest.java            8
    └── ExamServiceTest.java                  8
```

**Neden ayrı `unit/` ve `integration/` ağacı yok?** Test, sınadığı sınıfın
yanında durunca ikisi birlikte taşınıyor ve bir sınıfın testi yoksa bu boşluk
göze çarpıyor. Ayrı bir ağaçta eksik test, ancak arayan biri olursa fark
edilir. Aynı gerekçe diğer plan sapmalarıyla birlikte
[00-ARCHITECTURE.md](00-ARCHITECTURE.md#3-klasör-yapısı) içinde.

Ayrım isimden okunuyor: `*IntegrationTest` gerçek bir PostgreSQL'e karşı
`@SpringBootTest` ile koşar, diğerleri izole birim testidir.

## 3. Entegrasyon Testleri Neden Testcontainers (H2 değil)?

Entegrasyon testleri Testcontainers ile açılan **gerçek bir PostgreSQL 16**
container'ına karşı koşuyor; testler bitince container siliniyor.

H2 kullanılsaydı testler daha hızlı koşardı ama yanlış şeyi doğrularlardı:
unique constraint davranışı, enum eşleştirmesi ve `TEXT` kolon sınırları H2'de
Postgres'tekiyle aynı değil. Üretimde patlayacak bir kısıt ihlalinin testte
yeşil görünmesi, test yokluğundan daha kötü — yanlış bir güven veriyor.

Bedeli açık: testler Docker gerektiriyor ve container açılışı saniyeler
sürüyor. Bu bedel, kısıtların gerçekten sınandığını bilmek için ödeniyor.

## 4. Neyin Test Edildiği

### 4.1 TC Kimlik Numarası Koruması
Projenin en hassas verisi, en çok testi de burada:
`TcNoProtectorTest` (19) + `TcNoProtectionIntegrationTest` (11) +
`AuditTcLeakIntegrationTest` (2).

- Aynı TC her zaman aynı parmak izini üretiyor mu (arama çalışsın diye)?
- Şifreli metin her seferinde farklı mı (aynı TC iki kayıtta aynı görünmesin)?
- Liste ucu TC'yi maskeli mi döndürüyor?
- **Denetim kaydına tam TC sızıyor mu?** Sızmamalı — kaydın kendisi bir veri
  sızıntısı kaynağı olmamalı.
- Açma ucu (`/{id}/tc-no`) denetim kaydına düşüyor mu?

### 4.2 Yetki Sınırları (`SecurityBehaviorIntegrationTest`)
- Token'sız istek → 401
- CANDIDATE ile `/api/admin/**` → 403
- ADMIN ile `/api/candidate/**` → 403
- İmzası bozulmuş JWT → reddediliyor mu?
- Süresi dolmuş JWT → 401, gövdede stack trace var mı?

### 4.3 Oturum Güvenliği
- **`RefreshTokenIntegrationTest` (13):** rotasyon (kullanılan token bir daha
  geçmiyor), hırsızlık tespiti (iptal edilmiş bir token yeniden kullanılırsa
  tüm zincir düşüyor mu), çerezin `HttpOnly` gelmesi.
- **`LogoutIntegrationTest` (8):** çıkış sonrası eski access token'ın
  reddedilmesi, çerezin silinmesi.
- **`LoginThrottlingIntegrationTest` (5):** art arda başarısız denemede hesap
  ve IP bazlı kilit.
- **`RateLimitIntegrationTest` (7):** TC açma ucunun dakikalık sınırı.

### 4.4 Excel Toplu Yükleme (`ExcelImportIntegrationTest`, 14)
- Sadece başlık satırı olan dosya → 0 satır, hata yok
- `.xlsx` olmayan / bozuk dosya → sistem çökmeden anlaşılır hata
- Ortadaki bir satır hatalıysa → o satır rapora düşüyor, diğerleri işleniyor mu?
- TC hücresi Excel'de **sayı** olarak yazılmışsa → baştaki sıfır kaybolmadan
  metne çevriliyor mu?

### 4.5 Geçersiz Girdi (`ValidationBehaviorIntegrationTest`, 12)
- 11 hane olmayan / harf içeren TC → 400, doğru alan hatası
- Zorunlu alan boş → 400
- Bozuk JSON gövde → 400, anlamlı mesaj
- Var olmayan kayıt → 404, `ErrorResponse` biçiminde (Spring'in whitelabel
  sayfası değil)

### 4.6 Üretim Profili (`ProdProfileConfigTest`, 6)
`prod` profili, zorunlu ortam değişkenleri eksikken **açılmayı reddediyor mu**?
Amaç, eksik bir anahtarın üretimde sessizce varsayılana düşmesini engellemek.

## 5. Frontend (Vitest, 48 test)

```
frontend/src/
├── api/client.test.js                 9   401'de token yenileme akisi
├── auth/AuthContext.test.jsx          8   oturum durumu
├── components/
│   ├── ConfirmDeleteModal.test.jsx    1   hata mesaji pencereler arasi sizmasi
│   ├── ExcelImportModal.test.jsx     10   yukleme raporunun gosterimi
│   └── TcNoCell.test.jsx              7   maskeleme ve acma
├── pages/CandidateResultsPage.test.jsx 7
└── utils/format.test.js               6   bozuk tarihte "Invalid Date" cikmasin
```

Testler `src/test/renderWithProviders.jsx` üzerinden koşuyor: bileşen, gerçek
uygulamadaki sağlayıcılarla (router, Mantine, auth) sarılı biçimde render
ediliyor. Sağlayıcısız render edilen bir bileşenin testi, uygulamada
kırılacak bir şeyi yakalayamaz.

## 6. Coverage Beklentisi

Sayısal bir hedef (örn. "%80") konulmadı — yüzde kovalamak, değeri olmayan
testler yazmanın en kolay yolu. Bunun yerine iki kural:

- Her custom exception en az bir testte fırlatılmış ve doğrulanmış olmalı.
- Her controller ucu en az bir happy-path **ve** en az bir negatif-path
  testine sahip olmalı.
