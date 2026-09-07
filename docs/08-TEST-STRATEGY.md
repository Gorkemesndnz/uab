# Test Stratejisi

## 1. Felsefe

Standart katman testlerinin ("controller'a bir istek at, 200 dön") yanında,
özellikle **"bu fonksiyon nasıl bozulur?"** sorusuyla yazılmış ayrı bir
edge-case/negative test paketi olacak. Amaç: happy-path'i doğrulamak değil,
sistemin kırılma noktalarını (yetkisiz erişim, geçersiz veri, sınır değerler,
eşzamanlılık, iş kuralı ihlalleri) bilinçli olarak aramak.

## 2. Katmanlar ve Test Türleri

```
src/test/java/com/uab/examresult/
├── unit/                          → Mockito ile izole, hızlı
│   ├── service/
│   │   ├── ExamServiceTest.java
│   │   ├── ExamResultServiceTest.java
│   │   ├── AuthServiceTest.java
│   │   └── ExcelImportServiceTest.java
│   └── mapper/
│       └── ExamMapperTest.java
├── integration/                   → @SpringBootTest + Testcontainers (gerçek PostgreSQL)
│   ├── repository/
│   │   └── ExamResultRepositoryTest.java
│   └── controller/
│       ├── AuthControllerIT.java
│       ├── ExamControllerIT.java
│       └── ExamResultControllerIT.java
└── edgecases/                     → "nasıl bozulur" odaklı, katmandan bağımsız
    ├── AuthEdgeCaseTest.java
    ├── ExamResultEdgeCaseTest.java
    ├── ExcelImportEdgeCaseTest.java
    └── AuthorizationEdgeCaseTest.java
```

- **unit/**: Servis iş mantığı, repository/dış bağımlılıklar mock'lanır.
- **integration/**: Gerçek Spring context + Testcontainers PostgreSQL (H2 değil —
  production DB davranışını (unique constraint, enum mapping) doğru test etmek
  için gerçek Postgres kullanılacak).
- **edgecases/**: Aşağıdaki senaryo kataloğu.

## 3. Edge-Case Senaryo Kataloğu

### 3.1 Authentication / Authorization (`AuthEdgeCaseTest`, `AuthorizationEdgeCaseTest`)
- Yanlış şifre ile art arda 5 login denemesi — her biri `LOGIN_FAILURE` audit'e düşüyor mu?
- Süresi dolmuş JWT ile istek → 401 dönüyor mu, stack trace sızıyor mu?
- Bozuk/manipüle edilmiş JWT (imza uyuşmuyor) → reddediliyor mu?
- CANDIDATE rolü ile `/api/v1/admin/**` erişimi → 403
- ADMIN rolü ile `/api/v1/candidate/me/results` erişimi → beklenen davranış net mi (403 mü, kendi sonucu yok mu)?
- Token'sız istek → 401
- Aktif olmayan (pasif) kullanıcı login olmaya çalışırsa → engelleniyor mu?
- Var olmayan bir TC no ile login → 401, kullanıcı yok mu şifre yanlış mı bilgisi sızmıyor (user enumeration önleme)
- TC no formatı geçersiz (11 hane değil) login isteği → 400, doğru field error

### 3.2 ExamResult / İş Kuralları (`ExamResultEdgeCaseTest`)
- Var olmayan `examId` ile sonuç oluşturma → 404, doğru errorCode
- Aynı `examId` + `candidateTcNo` ile ikinci kez sonuç oluşturma → 409 (unique constraint)
- `explanation` boş bırakılmış APPROVED kaydı → kabul edilmeli (zorunlu değil, kurala göre)
- Çok uzun `explanation` (ör. 10.000 karakter) → DB `TEXT` kolonu taşımadan kabul ediyor mu?
- Geçersiz TC no formatı (10 hane, harf içeren) → 400, field error doğru mu?
- Pasif duruma alınmış (`ExamStatus.PASSIVE`) bir sınavın sonuçları aday tarafında hâlâ görünüyor mu (görünmeli, sadece yeni kayıt girişi kısıtlanmalı)?
- Aynı adayın aynı sınava ait kaydını admin güncellerken `updatedAt` değişiyor, `createdAt` sabit kalıyor mu?

### 3.3 Excel Import (`ExcelImportEdgeCaseTest`)
- Boş Excel dosyası (sadece header) → 0 satır işlendi, hata yok
- `.xlsx` yerine `.xls` veya `.csv` uzantılı dosya → 422, anlaşılır mesaj
- Bozuk/şifreli Excel dosyası → 422, sistem çökmeden yakalanıyor mu?
- 1 milyon satırlık aşırı büyük dosya → `max-file-size` limiti devreye giriyor mu?
- Ortadaki bir satırda examCode boş → o satır hata listesine düşüyor, diğerleri işleniyor mu?
- Aynı Excel içinde aynı (examCode, tcNo) ikilisi iki kez geçiyor → ikinci satır update mi ediyor, hata mı veriyor (davranış tanımlı olmalı)?
- TC no hücresi Excel'de sayısal formatta (`12345678901` olarak number) → doğru string'e çevriliyor mu (baştaki sıfır kaybı senaryosu dahil)?

### 3.4 Genel / Sistem (`GlobalExceptionHandler` çevresi)
- Bilinmeyen bir route'a istek (`/api/v1/does-not-exist`) → 404, `ErrorResponse` formatında (Spring'in default whitelabel sayfası değil)
- Yanlış HTTP metodu (`DELETE /api/v1/auth/login`) → 405
- Request body eksik/bozuk JSON → 400, anlamlı mesaj
- Beklenmeyen `NullPointerException` fırlatan bir senaryo simüle edilip → 500 dönüyor, kullanıcıya stack trace sızmıyor, ERROR logu düşüyor mu?

## 4. Test Verisi ve Ortam

- Integration testler için Testcontainers ile ayrı, testler bitince silinen bir
  PostgreSQL container'ı (`@Container static PostgreSQLContainer<>`).
- `@Sql` veya `@BeforeEach` ile her testten önce temiz veri seti kurulur —
  testler birbirine bağımlı olmayacak şekilde izole edilir.
- Edge-case testlerde bilinçli olarak "kötü" veri üretmek için ayrı bir
  `TestDataFactory` / builder sınıfı kullanılacak (örn. `invalidTcNo()`,
  `expiredToken()`, `malformedExcelFile()`).

## 5. Coverage Beklentisi

Sayısal bir hedef (örn. "%80 coverage") koymuyoruz — amaç öğrenme, sayı avcılığı
değil. Ama kural: **her custom exception en az bir testte fırlatılmış ve
doğrulanmış olmalı**, her controller endpoint'i en az bir happy-path + en az bir
negative-path testine sahip olmalı.
