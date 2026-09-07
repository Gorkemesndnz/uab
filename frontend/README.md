# UAB Frontend

Sınav Sonuç Görüntüleme Platformu'nun React arayüzü.

## Teknolojiler

- **React 19** + **Vite** (build/dev sunucusu)
- **Tailwind CSS 4** (yerleşim ve boşluklar)
- **Mantine 9** (form bileşenleri: input, buton, uyarı)
- **React Router 7** (sayfa yönlendirme + rol bazlı koruma)
- **Axios** (backend istekleri, JWT ekleme)

## Çalıştırma

Önce backend'in ayakta olduğundan emin ol (`localhost:8080`), sonra:

```bash
npm install
npm run dev
```

Arayüz `http://localhost:5173` adresinde açılır.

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
| `/admin`      | admin         | 🚧 sınav + sonuç listesi var; CRUD formları ve Excel yükleme eklenecek |

Rol ayrımı `LoginResponse.role` alanına göre yapılır: `ROLE_ADMIN` →
`/admin`, `ROLE_CANDIDATE` → `/sonuclarim`. Aday elle `/admin` yazsa bile
`ProtectedRoute` onu kendi sayfasına geri gönderir.

## Klasör Yapısı

```
src/
├── api/
│   ├── client.js          # axios instance, JWT interceptor, hata mesajı çevirici
│   └── endpoints.js       # backend endpoint'leri (tek yerden yönetilir)
├── auth/
│   ├── AuthContext.jsx    # oturum durumu, login/logout, token süresi kontrolü
│   └── useAuth.js         # context'e erişim hook'u
├── components/
│   ├── AppHeader.jsx      # üst başlık + çıkış butonu
│   ├── ProtectedRoute.jsx # oturum ve rol kontrolü
│   └── ResultStatusBadge.jsx # PENDING/APPROVED/REJECTED rozeti
├── pages/
│   ├── LoginPage.jsx
│   ├── CandidateResultsPage.jsx
│   └── AdminDashboardPage.jsx
├── utils/format.js        # tarih biçimlendirme
└── assets/logo.js         # logo tek noktadan yönetilir
```

## Oturum Yönetimi

Token ve oturum bilgisi `localStorage`'da tutulur, sayfa yenilendiğinde geri
yüklenir. İki yerde otomatik temizlenir:

- Sayfa açılışında token'ın süresi dolmuşsa (JWT `exp` alanına bakılır),
- Bir istek 401 dönerse (login isteği hariç -- orada 401 "şifre yanlış" demektir).

## Demo Veri

`backend/.../db/migration/V4__seed_demo_exams_and_results.sql` ile 4 örnek
sınav (K1, C2, TMGD, ÜDY) ve seed adayına ait 4 sonuç eklenir -- ekranların
dolu görünmesi için. Üç durum da temsil edilir: BAŞARILI, BAŞARISIZ,
DEĞERLENDİRİLİYOR.

Bu veriyi kaldırmak istersen V4'ü silme (Flyway checksum'ı bozulur); bunun
yerine kayıtları temizleyen yeni bir migration (V5) yaz.
