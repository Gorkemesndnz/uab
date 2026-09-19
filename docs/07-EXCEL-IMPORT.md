# Excel Toplu Yükleme Akışı (Apache POI)

Yöneticinin tek dosyayla yüzlerce sonuç girmesini sağlayan uç. Dosya dışarıdan
geldiği için akışın yarısı "kötü dosya geldiğinde ne oluyor" sorusunu cevaplıyor.

Denemek için hazır dosyalar: [`ornek-veri/`](ornek-veri/README.md) — biri sorunsuz
yüklenir, diğeri kasıtlı hatalı satırlar içerir.

## 1. Beklenen Excel Formatı

| Kolon | Alan | Zorunlu |
|---|---|---|
| A | Sınav Kodu | Evet — sistemde var olan bir sınavın koduyla birebir eşleşmeli |
| B | TC Kimlik No | Evet — 11 hane, yalnızca rakam |
| C | Ad Soyad | Evet — en fazla 200 karakter |
| D | Durum | Hayır — boş bırakılırsa `PENDING` atanır |
| E | Açıklama | Hayır |

İlk satır başlık kabul edilir, veriler 2. satırdan okunur. İlk üç sütunu da boş olan
satırlar atlanır. Tek dosyada en fazla **10.000 satır** ve **5 MB**.

Durum sütunu hem İngilizce enum adını hem Türkçe karşılığını kabul eder
(`Başarılı`/`Geçti`/`APPROVED`, `Başarısız`/`Kaldı`/`REJECTED`,
`Beklemede`/`Değerlendiriliyor`/`PENDING`). Karşılaştırma öncesi Türkçe harfler
ASCII'ye indirgenir; "Basarili" yazan bir yönetici de reddedilmesin diye.

## 2. Uç

```
POST /api/admin/exam-results/import
Content-Type: multipart/form-data, alan adı: file
Yetki: ROLE_ADMIN   (SecurityConfig: /api/admin/** → hasAuthority("ROLE_ADMIN"))
Yanıt: ExcelImportResponse
```

## 3. Akış

```
ExamResultController.importExcel(MultipartFile)
   │
   ▼
ExcelImportService.importExamResults(file)
   │
   │  1. RateLimitService — kullanıcı başına saatte 10 içe aktarma
   │     (dosyaya DOKUNMADAN önce: sınıra takılacak istek hiç iş yapmasın)
   │  2. ExcelFileGuard.validate(file) — boyut, dosya adı, uzantı, imza
   │  3. ZipSecureFile.setMinInflateRatio(0.005) — zip bomb eşiği
   │  4. WorkbookFactory.create(...) — POI ancak burada devreye girer
   │  5. readRows(sheet) → List<RawRow> (satır no + ham hücre metinleri)
   │
   ▼
processRows(rows)
   │  Önce toplu sorgular (satır başına sorgu yerine):
   │   • findByExamCodeIn(...)                → dosyadaki tüm sınav kodları
   │   • findExamIdAndTcHashByExamIdIn(...)   → mükerrer kontrolü için parmak izleri
   │  Sonra her satır için:
   │   1. Boş alan kontrolü (A, B, C)
   │   2. Sınav kodu eşleşmesi
   │   3. Mükerrer kontrolü (examId + TC parmak izi)
   │   4. Durum metnini enum'a çevirme
   │   5. Bean validation (TC regex, ad uzunluğu)
   │   6. ExamResultService.createForImport(...)
   ▼
ExcelImportResponse (totalRows, successCount, failureCount, errors[])
```

Denetim kaydı tek satırdır: `@Audited(action = "IMPORT")` + `ExcelImportResponse`
kendi özetini yazar — *"Okunan satır: 120 | Kaydedilen: 117 | Hatalı: 3"*. 5.000
satırlık bir dosyanın her satırını denetim tablosuna yazmak o ekranı kullanılamaz
hale getirirdi; kaydedilen sonuçlar zaten sonuç tablosunda duruyor.

## 4. Dosyanın tamamının reddedildiği durumlar

`ExcelImportException` → `GlobalExceptionHandler` → **400** + Türkçe mesaj. Bu
durumlarda hiçbir satır işlenmez:

| Durum | Nerede yakalanır |
|---|---|
| Saatlik içe aktarma sınırı aşıldı | `RateLimitService` (dosya okunmadan) |
| Dosya seçilmedi / boş / 5 MB üstü | `ExcelFileGuard` |
| Dosya adı geçersiz karakter içeriyor | `ExcelFileGuard` |
| Uzantı `.xlsx`/`.xls` değil | `ExcelFileGuard` |
| Uzantısı değiştirilmiş başka bir dosya (imza tutmuyor) | `ExcelFileGuard.validateSignature` |
| Dosya bozuk, parola korumalı veya POI açamıyor | `WorkbookFactory` çevresindeki catch |
| Dosyada hiç sayfa yok / işlenecek satır yok | `importExamResults` |
| 10.000 satır sınırı aşıldı | `readRows` |

POI'nin kendi istisnaları (`RecordFormatException`, `POIXMLException`,
`NotOfficeXmlFileException`...) tek bir `RuntimeException` catch'inde toplanıp
tek ve anlaşılır bir mesaja dönüştürülür — iç detay dışarı sızmaz.

## 5. Satır Bazlı Hata Yönetimi

**Tek satırdaki hata tüm işlemi durdurmaz.** Her satır bağımsız değerlendirilir;
hatalı satırlar satır numarası ve sebebiyle `errors[]` içinde döner. 500 satırlık
bir dosyada 3 satır hatalıysa yönetici diğer 497'sinin kaydedildiğini görür,
sadece hatalıları düzeltip dosyayı tekrar yükler.

Beklenmedik bir hata da (yukarıdakilerin dışında) tek satırı düşürür, dosyanın
tamamını değil — o satır *"Satir kaydedilemedi. Verileri kontrol edip tekrar
deneyin."* ile raporlanır.

Servis katmanında `@Transactional` yoktur: her satır kendi `save()` çağrısıyla
commit edilir. Bir satırın hatası, ondan önce kaydedilenleri geri almaz.

**Mükerrer kayıt eklenmez, atlanır.** Aynı sınav + aynı TC için kayıt zaten varsa
satır *"Bu sinav icin bu TC no'ya ait sonuc zaten kayitli: \*\*\*\*\*\*\*\*\*23"*
hatasıyla raporlanır (TC maskeli). Güncelleme yapmaz — üzerine yazmak, yanlış
dosyayı yükleyen bir yöneticinin mevcut sonuçları sessizce bozması demek olurdu.
Aynı dosyada tekrar eden satır da mükerrer sayılır. Bu sayede **düzeltilmiş dosyayı
yeniden yüklemek güvenlidir.**

Veritabanındaki benzersizlik kısıtı son savunma hattı olarak yerinde durur.

## 6. Teknik Notlar

- `WorkbookFactory` hem `.xlsx` hem `.xls` açar; `ExcelFileGuard` ikisinin de
  imzasını (ZIP / OLE2) tanır.
- Hücre tipi kontrolü: TC no gibi alanlar Excel'de sayısal gelebilir, okuma
  sırasında metne normalize edilir — yoksa baştaki sıfır kaybolur veya numara
  bilimsel gösterime döner.
- Mükerrer kontrolü açık TC üzerinden değil, **arama parmak izi** üzerinden yapılır;
  veritabanında açık TC durmuyor. Aynı TC hep aynı parmak izini verdiği için
  yakalama aynen çalışır. Ayrıntı: [10-SECURITY.md](10-SECURITY.md)
- Hata mesajlarında TC hiçbir zaman açık yazılmaz; `TcNoProtector.mask` uygulanır.

## 7. Örnek Yanıt

```json
{
  "totalRows": 120,
  "successCount": 117,
  "failureCount": 3,
  "errors": [
    { "rowNumber": 15, "reason": "Sinav kodu bulunamadi: ABC123 - Sinavlar sekmesindeki kodla birebir ayni olmali." },
    { "rowNumber": 42, "reason": "TC no 11 haneli ve sadece rakamlardan oluşmalıdır" },
    { "rowNumber": 88, "reason": "Gecersiz durum: ONAYLANDI - Kullanilabilir degerler: Beklemede, Basarili, Basarisiz (veya PENDING, APPROVED, REJECTED). Bos birakilirsa Beklemede kabul edilir." }
  ]
}
```
