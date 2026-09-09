-- V6: TC kimlik numarasını veritabanında koru.
--
-- Neden: TC kişisel veri. Şu an açık metin duruyor; veritabanı sızarsa
-- bütün adayların kimlik numarası okunur. Sisteme e-devlet ile giriş
-- geleceği için TC'yi tutmaya devam edeceğiz, dolayısıyla korunması gerekiyor.
--
-- Yöntem iki sütun:
--   *_tc_hash   -> HMAC-SHA256, aranabilir. Aynı TC hep aynı değeri verir,
--                  bu yüzden WHERE ile aranıp indekslenebilir. Anahtar
--                  olmadan geri çevrilemez.
--   *_tc_cipher -> AES-256-GCM, geri çözülebilir. Admin bir kaydın TC'sini
--                  görmek istediğinde buradan çözülür.
--
-- Şifre gibi BCrypt kullanamayız: BCrypt her çağrıda farklı sonuç verir,
-- dolayısıyla aranamaz. TC ise aranmak zorunda (giriş yapan aday kendi
-- kaydını TC ile buluyor).
--
-- Bu migration yalnızca ŞEMAYI hazırlar. Mevcut satırların dönüştürülmesi
-- V7'de yapılır, çünkü HMAC anahtarı uygulamanın yapılandırmasında ve SQL
-- içinden erişilemez; V7 bu yüzden Java migration olarak yazıldı.
--
-- Eski tc_no sütunları bu adımda bilinçli olarak DÜŞÜRÜLMÜYOR: dönüşüm
-- doğrulanmadan veriyi silmek geri dönüşü olmayan bir risk. Sütunlar bir
-- sonraki adımda (V7) kaldırılır; V7 önce kalan dönüşümleri tamamlar,
-- sonra açık sütunları düşürür.

-- --- users ---------------------------------------------------------------

ALTER TABLE users ADD COLUMN tc_hash   VARCHAR(64);
ALTER TABLE users ADD COLUMN tc_cipher VARCHAR(255);

COMMENT ON COLUMN users.tc_hash   IS 'HMAC-SHA256(TC) - aranabilir, geri çevrilemez';
COMMENT ON COLUMN users.tc_cipher IS 'AES-256-GCM(TC) - gösterim için çözülebilir';

-- Giriş her istekte TC ile kullanıcı arıyor; indeks olmadan tablo taranırdı.
-- UNIQUE: aynı TC iki kullanıcıya ait olamaz (eski tc_no kısıtının karşılığı).
CREATE UNIQUE INDEX uq_users_tc_hash ON users (tc_hash);

-- --- exam_results --------------------------------------------------------

ALTER TABLE exam_results ADD COLUMN candidate_tc_hash   VARCHAR(64);
ALTER TABLE exam_results ADD COLUMN candidate_tc_cipher VARCHAR(255);

COMMENT ON COLUMN exam_results.candidate_tc_hash   IS 'HMAC-SHA256(TC) - aranabilir';
COMMENT ON COLUMN exam_results.candidate_tc_cipher IS 'AES-256-GCM(TC) - çözülebilir';

-- Aday kendi sonuçlarını TC ile listeliyor.
CREATE INDEX idx_exam_results_tc_hash ON exam_results (candidate_tc_hash);

-- Aynı sınavda aynı adaya iki sonuç girilemez. Eski uq_exam_candidate
-- kısıtının hash sütunu üzerindeki karşılığı; ikisi bir süre birlikte durur.
CREATE UNIQUE INDEX uq_exam_candidate_hash
    ON exam_results (exam_id, candidate_tc_hash);

-- --- eski sütunları geçiş boyunca serbest bırak ------------------------------
--
-- Sütunlar duruyor (yukarıda anlatıldığı gibi, dönüşüm doğrulanmadan
-- silmiyoruz) ama artık YENİ kayıtlar bunlara yazmıyor. NOT NULL kalsaydı
-- her yeni kayıt eklenemezdi. Bu yüzden zorunluluğu kaldırıyoruz: eski
-- satırlarda değer kalmaya devam eder, yeni satırlarda boş olur.
ALTER TABLE users        ALTER COLUMN tc_no           DROP NOT NULL;
ALTER TABLE exam_results ALTER COLUMN candidate_tc_no DROP NOT NULL;

-- Aynı sınavda aynı adaya iki sonuç kuralını artık uq_exam_candidate_hash
-- yürütüyor. Eski kısıt açık TC üzerindeydi ve yeni kayıtlarda o sütun boş
-- kalıyor; PostgreSQL'de birden fazla NULL benzersizliği bozmadığı için
-- kısıt sessizce işlevsiz hale gelirdi. Yanlış güven vermemek için kaldırıyoruz.
ALTER TABLE exam_results DROP CONSTRAINT IF EXISTS uq_exam_candidate;

-- users.tc_no üzerindeki UNIQUE de aynı sebeple işlevsiz; adı V1'de sistem
-- tarafından üretildiği için sütunu hedef alarak düşürüyoruz.
DO $$
DECLARE kisit_adi TEXT;
BEGIN
    SELECT c.conname INTO kisit_adi
    FROM pg_constraint c
    JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY (c.conkey)
    WHERE c.conrelid = 'users'::regclass
      AND c.contype = 'u'
      AND a.attname = 'tc_no'
      AND array_length(c.conkey, 1) = 1;

    IF kisit_adi IS NOT NULL THEN
        EXECUTE format('ALTER TABLE users DROP CONSTRAINT %I', kisit_adi);
    END IF;
END $$;
