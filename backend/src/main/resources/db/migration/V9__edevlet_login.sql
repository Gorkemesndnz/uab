-- V9: E-devlet ile giriş için kullanıcı kaydı alanları.
--
-- E-devlet kimliği doğruladığında bize TC'yi veriyor. O TC sistemde
-- kayıtlı değilse -- ki adaylar için normal durum bu, çünkü aday sonuçları
-- users tablosuna değil exam_results'a yükleniyor -- ilk girişte kayıt
-- kendiliğinden açılır.

-- Girişin hangi yoldan yapılabileceğini söyler.
--
-- Neden ayrı bir sütun: "şifresi yok" bilgisini password_hash'in boş
-- olmasından ÇIKARMAK istemiyoruz. Böyle bir çıkarım, ileride bir kod
-- yolunun "hash yoksa doğrulamayı atla" diye yorumlaması riskini taşır --
-- yani tam tersi sonucu doğurur. Niyet açıkça yazılı olsun.
--
--   PASSWORD -> şifreyle giriş yapar (yöneticiler)
--   EDEVLET  -> yalnızca e-devlet ile girer (adaylar)
ALTER TABLE users ADD COLUMN login_method VARCHAR(20) NOT NULL DEFAULT 'PASSWORD';

-- Kaydın e-devlet girişiyle kendiliğinden açıldığını gösterir.
-- Denetim açısından önemli: bir hesabın nereden geldiği sorulabilmeli.
ALTER TABLE users ADD COLUMN created_via_edevlet BOOLEAN NOT NULL DEFAULT FALSE;

-- password_hash NOT NULL kalıyor; gevşetmiyoruz.
--
-- E-devlet kullanıcılarına BCrypt biçimine UYMAYAN bir işaret değer
-- yazılır. BCrypt bu değeri hiçbir şifreyle eşleştiremez, dolayısıyla
-- şifreyle giriş denemesi -- boş şifre dahil -- her hâlükârda başarısız
-- olur. Sütunu NULL'a açsaydık, null'ı "kontrol gerekmiyor" diye okuyan
-- tek bir satır bütün korumayı devre dışı bırakabilirdi.
--
-- Yani koruma iki katmanlı: login_method açıkça reddediyor, password_hash
-- de zaten eşleşemiyor. Birinin unutulması diğerini devre dışı bırakmaz.

COMMENT ON COLUMN users.login_method IS
    'PASSWORD | EDEVLET -- hesabın hangi yoldan giriş yapabileceği';
COMMENT ON COLUMN users.created_via_edevlet IS
    'Kayıt e-devlet girişiyle kendiliğinden mi açıldı';
