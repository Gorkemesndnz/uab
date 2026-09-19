# Örnek Excel Dosyaları

Excel ile toplu sonuç yükleme özelliğini denemek ve göstermek için iki hazır dosya.
Biri sorunsuz yüklenir, diğeri özellikle hatalı satırlar içerir — ikincisinin amacı
**hatalı bir satırın diğerlerini durdurmadığını** göstermek.

| Dosya | İçerik | Beklenen sonuç |
|---|---|---|
| [`ornek-sonuclar-gecerli.xlsx`](ornek-sonuclar-gecerli.xlsx) | 12 satır, üç farklı sınav, karışık durumlar | 12 satır okundu · 12 başarılı · 0 hatalı |
| [`ornek-sonuclar-hatali.xlsx`](ornek-sonuclar-hatali.xlsx) | 9 satır; 2'si sorunsuz, 7'si tipik hata | 9 satır okundu · 2 başarılı · 7 hatalı |

## Önce sınavları oluşturun

Sonuç satırları sınava **koduyla** bağlanır; kod veritabanında yoksa satır atlanır.
Depo boş bir veritabanıyla geldiği için, dosyaları yüklemeden önce yönetim panelinden
şu üç sınavı oluşturun (ad ve tarih serbest, **kodun birebir aynı olması** yeterli):

| Sınav Adı | Kod | Tarih |
|---|---|---|
| Yurt İçi Eşya Taşımacılığı (K1) Yetki Belgesi Sınavı | `K1-2026-01` | 14.03.2026 |
| Uluslararası Eşya Taşımacılığı (C2) Yetki Belgesi Sınavı | `C2-2026-01` | 09.05.2026 |
| Tehlikeli Madde Güvenlik Danışmanlığı (TMGD) Sınavı | `TMGD-2026-02` | 27.06.2026 |

## Hatalı dosyadaki satırlar

Her satır farklı bir doğrulama kuralını tetikler. Satır numaraları Excel'de göründüğü
gibidir (1. satır başlıktır, veriler 2. satırdan başlar):

| Satır | Ne yapılmış | Uygulamanın verdiği cevap |
|---|---|---|
| 2 | — | *kaydedilir* |
| 3 | Sınav kodu boş bırakılmış | `Sinav kodu bos olamaz (A sutunu)` |
| 4 | Olmayan sınav kodu (`K9-2026-99`) | `Sinav kodu bulunamadi: K9-2026-99 - Sinavlar sekmesindeki kodla birebir ayni olmali.` |
| 5 | TC 10 haneli (`2450011987`) | `TC no 11 haneli ve sadece rakamlardan oluşmalıdır` |
| 6 | TC'de harf var (`317002543A8`) | `TC no 11 haneli ve sadece rakamlardan oluşmalıdır` |
| 7 | Aday adı boş | `Aday adi bos olamaz (C sutunu)` |
| 8 | Durum sütununda `Geçer` yazıyor | `Gecersiz durum: Geçer - Kullanilabilir degerler: Beklemede, Basarili, Basarisiz ...` |
| 9 | — | *kaydedilir* |
| 10 | 9. satırın birebir tekrarı | `Bu sinav icin bu TC no'ya ait sonuc zaten kayitli: *********19` |

Yukarıdaki mesajlar uygulamanın kendisi çalıştırılarak alındı, elle yazılmadı.
Hatalı dosyayı tek başına da, geçerli dosyanın ardından da yükleseniz sonuç aynı:
hatalı satırlardaki TC'ler geçerli dosyadakilerle kasıtlı olarak çakıştırılmadı ki
her satır kendi kuralını göstersin.

Sonuç ekranında başarılı satırlar kaydedilmiş olur; hatalı satırlar sebepleriyle
birlikte tabloda listelenir. Dosyayı düzeltip yeniden yüklemek güvenlidir — daha önce
kaydedilen satırlar mükerrer olarak atlanır.

## Beklenen sütun düzeni

| A | B | C | D | E |
|---|---|---|---|---|
| Sınav Kodu | TC Kimlik No | Aday Adı Soyadı | Durum *(opsiyonel)* | Açıklama *(opsiyonel)* |

Durum boş bırakılırsa **Beklemede** atanır. Dolduracaksanız `Başarılı`, `Başarısız`
veya `Beklemede` yazabilirsiniz; `APPROVED` / `REJECTED` / `PENDING` de kabul edilir.
Tek dosyada en fazla 10.000 satır ve 5 MB.

Akışın tamamı: [07-EXCEL-IMPORT.md](../07-EXCEL-IMPORT.md)

## TC numaraları hakkında

Dosyalardaki TC kimlik numaraları **uydurmadır**. Hepsi 11 haneli olduğu için
uygulamanın biçim kontrolünden geçer, ancak hiçbiri resmî TC doğrulama algoritmasını
sağlamaz — yani gerçek bir kişinin numarasıyla çakışmaları mümkün değildir. Aday
adları da kurgudur.
