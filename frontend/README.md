# UAB Frontend

Sınav Sonuç Görüntüleme Platformu'nun React arayüzü.

## Teknolojiler

- **React 19** + **Vite** (build/dev sunucusu)
- **Tailwind CSS 4** (yerleşim ve boşluklar)
- **Mantine 9** (form bileşenleri: input, buton, uyarı)
- **React Router 7** (sayfa yönlendirme + rol bazlı koruma)
- **Axios** (backend istekleri, JWT ekleme)

## Çalıştırma

İki yol var.

**Geliştirirken** (kod değişikliği anında görünür): önce backend'in ayakta
olduğundan emin ol (`localhost:8080`), sonra:

```bash
npm install
npm run dev
```

Arayüz `http://localhost:5173` adresinde açılır.

**Kap içinde** (depo kökünden, üç katman birlikte):

```bash
docker compose up -d
```

Arayüz yine `http://localhost:5173` — adres iki yolda da aynı. Ama bu yolda
Vite dev sunucusu yoktur: kod
`npm run build` ile derlenir ve **nginx** tarafından statik olarak sunulur
(`Dockerfile`, `nginx.conf`). Değişiklik yaptıysan `--build` eklemen gerekir,
yoksa eski imaj kalkar.

### Backend bağlantısı ve CORS

Backend'de CORS yapılandırıldı (`backend/.../config/CorsConfig.java`), yani
frontend `localhost:8080`'e doğrudan da konuşabilir. Buna ek olarak Vite dev
sunucusu `/api` isteklerini 8080'e proxy'liyor (bkz. `vite.config.js`), bu
yüzden geliştirmede iki yol da çalışır.

Farklı bir backend adresine bağlanmak için `.env` dosyasına:

```
VITE_API_BASE_URL=http://localhost:8080
```

Backend'in izin verdiği adresler `CORS_ALLOWED_ORIGINS` ortam değişkeni ile
belirlenir (varsayılan `http://localhost:5173`). Frontend başka bir adrese
taşınırsa bu değişken güncellenmeli.

Kap içinde çalışırken aynı işi **nginx** yapar: `/api` istekleri backend
kabına iletilir, yani tarayıcı açısından her şey tek adresten gelir ve CORS
hiç devreye girmez. Bunun bir yan faydası daha var — backend'in adresi
derleme anında imaja gömülmek zorunda kalmıyor, aynı imaj her ortamda
çalışıyor.

## Kurum Logosu

Resmî bakanlık amblemi kullanılıyor: `src/assets/uab-logo.svg`
(kaynak: <https://www.uab.gov.tr/assets/images/full-amblem.svg>). Sitedeki
sürüm koyu lacivert olduğu için renk kurumsal kırmızıya (`#e30a17`) çevrildi.

Logo tek bir yerden (`src/assets/logo.js`) yönetiliyor; değiştirmek
gerekirse sadece o dosyadaki import satırı güncellenir, giriş ekranı ve üst
başlık birlikte değişir. Tarayıcı sekmesi ikonu `index.html` içinden gelir.

## Test Kullanıcıları

| Rol   | TC No         | Şifre       |
|-------|---------------|-------------|
| Admin | `11111111111` | `111111111` |
| Aday  | `12345678901` | `123456789` |

## Sayfalar

| Yol           | Kim görebilir | Durum |
|---------------|---------------|-------|
| `/giris`      | herkes        | ✅ tamam |
| `/sonuclarim` | aday          | ✅ sonuç listesi (salt okunur) |
| `/admin`      | admin         | ✅ sınav/sonuç CRUD + Excel toplu yükleme + TC açma |

Rol ayrımı `LoginResponse.role` alanına göre yapılır: `ROLE_ADMIN` →
`/admin`, `ROLE_CANDIDATE` → `/sonuclarim`. Aday elle `/admin` yazsa bile
`ProtectedRoute` onu kendi sayfasına geri gönderir.

## Mobil Görünüm

Arayüz telefonda da kullanılabilir olmak zorunda: aday sonucuna büyük
ihtimalle telefondan bakar. Kırılma noktası her yerde **640 piksel**
(Tailwind'in `sm` sınırı); JavaScript tarafı da aynı sınıra bakar
(`hooks/useKucukEkran.js`) ki ikisi aynı yerde değişsin.

| Karar | Sebep |
|---|---|
| Sonuç kartında rozet, yer kalmayınca sınav adının **üstüne** geçer (`flex-wrap-reverse`) | Yan yana durduğunda rozet sıkışıyor ve Mantine metni kesiyordu: "Başarılı" yerine "BAŞ…", "Değerlendiriliyor" yerine "DEĞERLE…". Adayın sayfaya bakma sebebi tam da o kelime |
| Form modalları telefonda tam ekran | Ortalanmış pencere kenar boşluklarıyla birlikte formu iyice daraltıyordu. Excel raporu zaten bir tablo, dar pencerede okunmuyor |
| Girdi yazı boyutu dar ekranda 16 piksel (`index.css`) | iOS Safari, 16 pikselden küçük yazılı bir alana odaklanınca sayfayı kendiliğinden büyütüyor ve geri döndürmüyor |
| Yönetim panelindeki tablolar yana kayar, karta dönüşmez | Beş sütunlu iki tabloyu karta çevirmek ekranı uzatıyor ve karşılaştırmayı zorlaştırıyor. Kaydırılabildiği tablonun altında yazıyor |
| Üst başlıktaki TC + rol yazısı dar ekranda gizli | Başlık ve "Çıkış" öncelikli; oturumu kapatma düğmesinin taşması en kötü ihtimal |

Ölçüm: 375 piksel genişlikte sayfa yatay kaymıyor (`scrollWidth == clientWidth`);
yatay kayan tek şey, `overflow-x-auto` ile bunu kasten yapan tablo kapsayıcısı.

## Klasör Yapısı

```
src/
├── api/
│   ├── client.js              # axios instance, JWT interceptor, sessiz yenileme, hata çevirici
│   └── endpoints.js           # backend uçları (tek yerden yönetilir)
├── auth/
│   ├── AuthContext.jsx        # oturum durumu, login/logout, sessiz token yenileme
│   └── useAuth.js             # context'e erişim hook'u
├── hooks/
│   └── useKucukEkran.js       # telefon genişliği mi (modalların tam ekran kararı)
├── components/
│   ├── AppHeader.jsx          # üst başlık + çıkış butonu
│   ├── ProtectedRoute.jsx     # oturum ve rol kontrolü
│   ├── ResultStatusBadge.jsx  # PENDING/APPROVED/REJECTED rozeti
│   ├── TcNoCell.jsx           # maskeli TC + "göster/gizle" (gösterme denetim kaydına yazar)
│   ├── TablePagination.jsx
│   ├── ExamFormModal.jsx      # sınav ekle/düzenle
│   ├── ExamResultFormModal.jsx# sonuç ekle/düzenle
│   ├── ExcelImportModal.jsx   # toplu yükleme + satır bazlı hata listesi
│   └── ConfirmDeleteModal.jsx
├── pages/
│   ├── LoginPage.jsx
│   ├── CandidateResultsPage.jsx
│   └── AdminDashboardPage.jsx
├── utils/format.js            # tarih biçimlendirme
└── assets/logo.js             # logo tek noktadan yönetilir
```

Testler test ettikleri dosyanın yanında durur (`TcNoCell.test.jsx` gibi).

`src/` dışında, klasör kökünde iki dosya daha var: `Dockerfile` (npm ile
derler, nginx ile sunar) ve `nginx.conf` (statik dosyalar + `/api`
yönlendirmesi + Excel yüklemesi için gövde boyutu sınırı).

## Oturum Yönetimi

**Erişim token'ı localStorage'da tutulmaz** — yalnızca bellekte (JS
değişkeninde) yaşar. localStorage'ı JavaScript okuyabilir; sayfadaki herhangi
bir XSS açığı token'ı doğrudan çalardı. Bellekteki değişken sekme kapanınca
kaybolur, kalıcı kopya bırakmaz.

Sayfa yenilendiğinde oturumun düşmemesi, `HttpOnly` çerezdeki yenileme
token'ından sessizce yeni bir erişim token'ı alınmasıyla sağlanır. O çerezi
JavaScript **hiç göremez**.

localStorage'da yalnızca kullanıcının **kendi TC'si ve rolü** durur. Bu bir
kimlik bilgisi değildir — ele geçiren birine oturum açma imkânı vermez;
orada durmasının tek sebebi, sessiz yenileme tamamlanana kadar ekranı doğru
çizebilmek.

Eşzamanlı yenileme isteği tek bir isteğe indirgenir (`AuthContext`
içindeki `surenYenileme` ref'i). Backend rotasyon uyguladığı için ikinci
bir istek, kullanılmış bir token'la gider ve hırsızlık sayılırdı — React
StrictMode açılış effect'ini iki kez çalıştırdığı için bu gerçekten yaşandı.

Ayrıntı: [../docs/10-SECURITY.md](../docs/10-SECURITY.md#oturum-yenileme-refresh-token)

## Veri

Veritabanı **boş başlar** — örnek sınav/sonuç verisiyle gelmez. Ekranları
doldurmak için yönetici hesabıyla girip kayıt ekleyin ya da Excel ile toplu
yükleyin.

> Geçmişte `V4__seed_demo_exams_and_results.sql` ile örnek veri ekleniyordu;
> `V5__remove_demo_data.sql` bunu temizledi. V4 silinmedi, çünkü uygulanmış
> bir migration'ı değiştirmek Flyway checksum'ını bozar — veriyi kaldırmanın
> doğru yolu yeni bir migration yazmaktır.
