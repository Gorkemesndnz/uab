-- V8: İptal edilmiş oturum token'ları.
--
-- SORUN: "Çıkış yap" düğmesi token'ı yalnızca tarayıcıdan siliyordu.
-- Backend o token'ı süresi dolana kadar (varsayılan 1 saat) kabul etmeye
-- devam ediyordu. Token bir yerden ele geçmişse -- paylaşılan bilgisayar,
-- tarayıcı geçmişi, bir kayıt dosyası -- çıkış yapmak saldırganı
-- durdurmuyordu. Kullanıcı korunduğunu sanıyor, korunmuyordu.
--
-- NEDEN TOKEN'IN KENDİSİ SAKLANMIYOR: token bir kimlik bilgisidir; şifre
-- gibi. Onu veritabanına yazmak, çalınabilecek şeyin bir kopyasını daha
-- oluştururdu -- yani bu tabloyu okuyan biri doğrudan oturum ele geçirirdi.
-- Bunun yerine token'a rastgele bir kimlik (jti) gömüyoruz ve burada
-- yalnızca o kimliği saklıyoruz. jti sızsa bile onunla giriş yapılamaz:
-- imzalı token olmadan hiçbir işe yaramaz.
--
-- NEDEN BELLEK DEĞİL VERİTABANI: giriş deneme sayacı (LoginAttemptService)
-- bilinçli olarak bellekte tutuluyor, çünkü kaybolması en fazla saldırgana
-- birkaç deneme hakkı verir. Burada tam tersi geçerli: iptal bilgisi
-- kaybolursa iptal edilmiş token YENİDEN GEÇERLİ olur. Yani uygulamanın
-- yeniden başlaması saldırganın işine yarardı.

CREATE TABLE revoked_tokens (
    -- Token'ın "jti" claim'i: UUID biçiminde rastgele oturum kimliği.
    jti         VARCHAR(64)  PRIMARY KEY,

    -- Token'ın kendi son kullanma anı. Bu andan sonra token zaten imza
    -- doğrulamasında reddedilir, dolayısıyla kaydın burada durmasının
    -- anlamı kalmaz; temizlik bu sütuna bakar (bkz. aşağıdaki not).
    expires_at  TIMESTAMPTZ  NOT NULL,

    revoked_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Temizlik bu indeksi kullanır: süresi geçmiş kayıtları silerken tablonun
-- tamamını taramasın. İndekssiz bırakılsaydı tablo büyüdükçe her temizlik
-- yavaşlar, en çok oturum açılan anda en pahalı hale gelirdi.
CREATE INDEX idx_revoked_tokens_expires_at ON revoked_tokens (expires_at);

-- NOT: Bu tablo sınırsız büyümez. Süresi dolmuş kayıtlar uygulama
-- tarafındaki zamanlanmış temizlikle silinir (bkz. TokenRevocationService).
-- Silmek güvenli: süresi dolmuş bir token, bu tabloda olmasa bile JWT
-- doğrulamasından geçemez.
