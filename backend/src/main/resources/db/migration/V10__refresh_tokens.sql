-- Yenileme (refresh) token'lari.
--
-- NEDEN VAR: erisim token'i artik 15 dakika yasiyor ve yalnizca tarayicinin
-- belleginde duruyor. Tek basina bu, yoneticinin 15 dakikada bir giris
-- ekranina atilmasi demek olurdu. Yenileme token'i bu bosluğu dolduruyor:
-- uzun omurlu, ama TEK ISE yariyor -- yeni bir erisim token'i almak.
--
-- NEDEN TABLO GEREKIYOR: erisim token'i imzasiyla dogrulanir, veritabani
-- gerekmez. Yenileme token'i icinse "bu token hala gecerli mi, iptal
-- edilmis mi, daha once kullanilmis mi" sorularini sormamiz gerekiyor.
-- Bunlarin cevabi imzada yok; bir yerde tutulmasi sart.

CREATE TABLE refresh_tokens (
    -- Token'in KENDISI degil, SHA-256 ozeti saklanir.
    --
    -- Sifreler gibi dusunun: veritabanini ele geciren biri buradaki
    -- degerleri okuyup dogrudan oturum acabilseydi, tabloyu calmak
    -- herkesin oturumunu calmak olurdu. Ozet ise geri cevrilemez --
    -- elindeki ozetten calisan bir token uretemez.
    token_hash    VARCHAR(64)  PRIMARY KEY,

    -- Token'in sahibi. Kullanici silinirse token'lari da gitsin.
    user_id       UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,

    -- Ayni oturumun zinciri.
    --
    -- Her yenilemede token degisir (rotasyon), ama family_id ayni kalir.
    -- Boylece "bu token'lar ayni oturuma ait" diyebiliyoruz. Calinti bir
    -- token tespit edildiginde tek tek degil, ZINCIRIN TAMAMI iptal edilir.
    family_id     VARCHAR(64)  NOT NULL,

    expires_at    TIMESTAMPTZ  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- Token kullanildiginda (yenileme yapildiginda) doldurulur.
    --
    -- KRITIK: kullanilmis bir token'in TEKRAR kullanilmaya calisilmasi
    -- hirsizlik isaretidir. Normal bir istemci her token'i bir kez kullanir;
    -- ayni token ikinci kez geliyorsa ya saldirgan calinti kopyayi
    -- kullaniyordur ya da mesru kullanici calinmis olanla geliyordur.
    -- Hangisi oldugunu ayirt edemeyiz, bu yuzden zinciri komple kapatiriz.
    used_at       TIMESTAMPTZ,

    -- Cikis yapildiginda ya da hirsizlik tespitinde doldurulur.
    revoked_at    TIMESTAMPTZ
);

-- Yenileme isteginde once bu sutundan aranir.
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);

-- Suresi gecmis kayitlarin temizligi icin.
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);

-- Bir kullanicinin tum oturumlarini kapatmak gerektiginde.
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
