# Excel Toplu Yükleme Akışı (Apache POI)

## 1. Beklenen Excel Formatı

| Kolon | Alan | Zorunlu |
|---|---|---|
| A | Sınav Kodu (examCode) | Evet — sistemde var olan bir sınavla eşleşmeli |
| B | TC Kimlik No | Evet — 11 haneli |
| C | Ad Soyad | Evet |
| D | Durum (PENDING / APPROVED / REJECTED) | Evet |
| E | Açıklama | Hayır |

İlk satır header kabul edilir, 2. satırdan itibaren veri okunur.

## 2. Akış

```
Controller (POST /admin/exam-results/import-excel, multipart/form-data)
   │
   ▼
ExcelImportService.parse(InputStream)          → List<ExcelRowData> (satır no + ham veri)
   │
   ▼
ExamResultService.bulkImport(List<ExcelRowData>, adminId)
   │  her satır için:
   │   1. Satır bazlı validation (format, boş alan, regex)
   │   2. examCode → Exam var mı kontrolü (yoksa satır hatası)
   │   3. status enum parse (geçersizse satır hatası)
   │   4. Var olan (examId + tcNo) kaydı varsa UPDATE, yoksa CREATE (upsert mantığı)
   │   5. Başarılıysa AuditLog + ExamResultCreatedEvent
   ▼
ExcelImportResponse (totalRows, successCount, failedCount, errors[])
   │
   ▼
ExcelImportCompletedEvent publish edilir (audit özet kaydı için)
```

## 3. Hata Yönetimi Prensibi

**Tek satırdaki hata tüm işlemi durdurmaz.** Her satır bağımsız değerlendirilir,
hatalı satırlar `List<ExcelRowError>` içinde toplanır ve response'ta admin'e
satır numarası + sebep ile gösterilir. Böylece 500 satırlık bir dosyada 3 satır
hatalıysa, admin diğer 497'sinin işlendiğini görür ve sadece hatalıları düzeltip
tekrar dener.

Dosyanın kendisi (format bozuk, .xlsx değil, boş dosya) açılamıyorsa
`ExcelProcessingException` (422) fırlatılır — bu durumda hiçbir satır işlenmez.

## 4. Teknik Detaylar

- Apache POI `XSSFWorkbook` (sadece `.xlsx` desteklenir, `.xls` desteklenmez —
  bilinçli kısıtlama, modern format).
- Dosya boyutu sınırı: `spring.servlet.multipart.max-file-size=5MB`.
- Satır okuma sırasında hücre tipi kontrolü (`CellType`) — TC no gibi alanlar
  Excel'de bazen numeric formatta gelir, `DataFormatter` ile string'e
  normalize edilir (öğretici bir POI detayı — yaygın bir hata kaynağı).
- Tüm import işlemi tek bir `@Transactional` sınırında değil — her satır kendi
  mini-transaction'ında işlenir (`REQUIRES_NEW` benzeri, satır bazlı commit) ki
  bir satırın hatası diğerlerini rollback etmesin.

## 5. Örnek Response

```json
{
  "totalRows": 120,
  "successCount": 117,
  "failedCount": 3,
  "errors": [
    { "rowNumber": 15, "reason": "Sınav kodu 'ABC123' sistemde bulunamadı" },
    { "rowNumber": 42, "reason": "TC kimlik no 11 haneli olmalı" },
    { "rowNumber": 88, "reason": "Durum alanı geçersiz: 'ONAYLANDI' (PENDING/APPROVED/REJECTED bekleniyor)" }
  ]
}
```
