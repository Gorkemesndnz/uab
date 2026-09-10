package com.uab.backend.edevlet;

import com.uab.backend.crypto.TcNoProtector;
import com.uab.backend.entity.LoginMethod;
import com.uab.backend.entity.Role;
import com.uab.backend.entity.User;
import com.uab.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * E-devlet'ten dogrulanmis kimligi alip sistemdeki kullaniciya baglar.
 *
 * TC'NIN SISTEME GIRDIGI YENI KAPI BURASI. Onceki asamalarda TC'yi
 * veritabaninda (Asama 1) ve denetim kaydinda (Asama 0 duzeltmesi)
 * korumustuk; bu kapi ayni korumalari atlamamali. Bu yuzden:
 *
 *   - Acik TC yalnizca bu sinifin icinde, tek bir metodun omru boyunca
 *     yasar. Alan olarak saklanmaz, oturuma konmaz, dondurulmez.
 *   - Kullanici parmak iziyle (searchHash) aranir; acik TC ile sorgu yok.
 *   - Yeni kayit acilirken TC hem parmak izi hem sifreli bicimde yazilir;
 *     acik sutuna hicbir sey konmaz.
 *   - Log satirlarinda TC maskeli gecer.
 *
 * ILK GIRISTE KAYIT ACILIR: aday sonuclari exam_results'a yukleniyor,
 * users tablosuna degil. Yani e-devletle giren adayin buyuk cogunlugu
 * sistemde kayitli olmayacak. E-devlet kimligi dogruladiysa kisi
 * gercektir; kaydi acmamak, dogrulanmis bir kullaniciyi disarida
 * birakmak olurdu. Sinavi olmayan biri girerse bos liste gorur -- zararsiz.
 */
@Service
public class EDevletLoginService {

    private static final Logger log = LoggerFactory.getLogger(EDevletLoginService.class);

    /**
     * E-devlet hesaplarinin password_hash sutununa yazilan isaret deger.
     *
     * BCrypt bicimine UYMAZ ($2a$ ile baslamaz), dolayisiyla hicbir sifre
     * -- bos sifre dahil -- bununla eslesmez. Sutunu NULL'a acmak yerine
     * bunu tercih ettik: null'i "kontrol gerekmiyor" diye okuyan tek bir
     * kod yolu butun korumayi devre disi birakabilirdi. Boylece koruma iki
     * katmanli olur: loginMethod acikca reddeder, hash de zaten eslesemez.
     */
    static final String SIFRESIZ_HESAP_ISARETI = "EDEVLET-HESABI-SIFREYLE-GIRIS-YOK";

    /** E-devlet ad/soyad vermezse kullanilan yer tutucular. */
    private static final String AD_YOK = "Aday";
    private static final String SOYAD_YOK = "-";

    private final EDevletAuthProvider authProvider;
    private final UserRepository userRepository;
    private final TcNoProtector tcNoProtector;

    public EDevletLoginService(EDevletAuthProvider authProvider,
                               UserRepository userRepository,
                               TcNoProtector tcNoProtector) {
        this.authProvider = authProvider;
        this.userRepository = userRepository;
        this.tcNoProtector = tcNoProtector;
    }

    /**
     * E-devlet dogrulama kodunu kullaniciya cevirir; gerekirse kaydi acar.
     *
     * @param authorizationCode e-devlet'in verdigi kod. KIMLIK BILGISIDIR:
     *                          loglanmaz, hata mesajina konmaz.
     * @return sistemdeki kullanici kaydi
     */
    @Transactional
    public User authenticate(String authorizationCode) {
        EDevletIdentity kimlik = authProvider.verify(authorizationCode);

        if (kimlik == null || kimlik.tcNo() == null || kimlik.tcNo().isBlank()) {
            throw new EDevletAuthenticationException("E-devlet kimlik bilgisi alınamadı");
        }

        String tcNo = kimlik.tcNo().trim();
        if (!gecerliTcBicimi(tcNo)) {
            // Mesajda TC yok: bu metin hem log'a duser hem istemciye gider.
            throw new EDevletAuthenticationException("E-devlet'ten geçersiz kimlik bilgisi geldi");
        }

        String tcHash = tcNoProtector.searchHash(tcNo);

        return userRepository.findByTcHash(tcHash)
                .map(mevcut -> mevcutKullanici(mevcut, tcNo))
                .orElseGet(() -> yeniKayitAc(kimlik, tcNo, tcHash));
    }

    /**
     * Kayitli kullanici e-devletle giriyor.
     *
     * Yonetici hesaplari e-devlet yoluna GECIRILMEZ: yonetici girisi
     * sifreyle kaliyor ve bir yoneticinin giris yolunu disaridan gelen bir
     * istekle degistirebilmek, yetki yukseltmeye acik kapi birakirdi.
     */
    private User mevcutKullanici(User user, String tcNo) {
        if (!user.isActive()) {
            throw new EDevletAuthenticationException("Hesabınız pasif durumda");
        }

        // Kayit V6 oncesinden kalmis ve sifreli TC'si yoksa tamamlanir.
        // Acik TC elimizdeyken yapilabilecek tek yer burasi.
        if (user.getTcCipher() == null || user.getTcCipher().isBlank()) {
            user.setTcCipher(tcNoProtector.encrypt(tcNo));
        }

        log.debug("E-devlet girisi: mevcut kullanici {}", TcNoProtector.mask(tcNo));
        return user;
    }

    /**
     * Sistemde olmayan aday icin kayit acar.
     *
     * Rol her zaman CANDIDATE: disaridan gelen bir giris asla yonetici
     * hesabi olusturamamali. Bu satirin degismesi, e-devletle giren
     * herkesin yonetici olmasi demek olurdu.
     */
    private User yeniKayitAc(EDevletIdentity kimlik, String tcNo, String tcHash) {
        User user = new User();
        user.setTcHash(tcHash);
        user.setTcCipher(tcNoProtector.encrypt(tcNo));
        user.setFirstName(bosDegilse(kimlik.firstName(), AD_YOK));
        user.setLastName(bosDegilse(kimlik.lastName(), SOYAD_YOK));
        user.setRole(Role.CANDIDATE);
        user.setLoginMethod(LoginMethod.EDEVLET);
        user.setCreatedViaEdevlet(true);
        user.setActive(true);
        user.setPasswordHash(SIFRESIZ_HESAP_ISARETI);

        User kayitli = userRepository.save(user);
        log.info("E-devlet ile ilk giris: yeni aday kaydi acildi {}", TcNoProtector.mask(tcNo));
        return kayitli;
    }

    private static String bosDegilse(String deger, String varsayilan) {
        return (deger == null || deger.isBlank()) ? varsayilan : deger.trim();
    }

    /**
     * TC bicim kontrolu: 11 hane, hepsi rakam.
     *
     * E-devlet'in gecerli veri gonderecegini varsayiyoruz ama dogrulamiyor
     * degiliz: disaridan gelen hicbir degere sorgusuz guvenilmez. Bicimsiz
     * bir deger parmak izine cevrilip veritabanina yazilirsa temizlemesi
     * zor bir kirlilik birakir.
     */
    private static boolean gecerliTcBicimi(String tcNo) {
        return tcNo.length() == 11 && tcNo.chars().allMatch(Character::isDigit);
    }
}
