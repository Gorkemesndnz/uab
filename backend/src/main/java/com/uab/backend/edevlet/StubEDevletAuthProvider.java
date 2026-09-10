package com.uab.backend.edevlet;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * GELISTIRME VE TEST ICIN SAHTE E-DEVLET SAGLAYICISI. GERCEK DOGRULAMA YAPMAZ.
 *
 * Neden var: e-devlet entegrasyon dokumani elimizde yok. Gercek cagriyi
 * tahmine dayanarak yazmak, dokuman geldiginde cope gidecek -- ustelik
 * "calisiyormus gibi gorunen" -- kod uretmek olurdu. Bunun yerine sinir
 * (EDevletAuthProvider) cizildi; sinirin UZERINDEKI her sey gercek ve test
 * edilmis durumda. Dokuman geldiginde yalnizca bu sinifin yerine gercek bir
 * gerceklestirim yazilir.
 *
 * URETIMDE CALISMAZ. Iki katmanli koruma var:
 *   1) @Profile("!prod") -- prod profilinde bu bean hic olusmaz.
 *   2) Asagidaki acilis kontrolu -- prod profili aktifse uygulama
 *      ACILMAZ. Ilkinin yanlislikla gevsetilmesi durumunda ikincisi
 *      devreye girer.
 *
 * Ikinci katman fazladan gorunebilir ama bedeli yok ve kazanci buyuk:
 * uretimde herkesin istedigi TC ile girebildigi bir sistem, sessizce
 * calisan bir felaket olurdu. Sessizce calismasindansa hic acilmasin.
 */
@Component
@Profile("!prod")
public class StubEDevletAuthProvider implements EDevletAuthProvider {

    private static final Logger log = LoggerFactory.getLogger(StubEDevletAuthProvider.class);

    /**
     * Sahte kodun bicimi: "tc:ad:soyad" ya da yalnizca "tc".
     * Ornek: "12345678901:Ahmet:Yilmaz"
     */
    private static final String AYIRAC = ":";

    private final Environment environment;

    public StubEDevletAuthProvider(Environment environment) {
        this.environment = environment;
    }

    /**
     * Prod profilinde uygulamanin acilmasini engeller.
     *
     * @Profile zaten bunu onlemeli; bu kontrol o kalkanin delinmesi
     * ihtimaline karsi. Sahte dogrulayicinin uretimde calismasi, kimlik
     * dogrulamanin tamamen ortadan kalkmasi demek olurdu.
     */
    @PostConstruct
    void uretimdeCalismayiEngelle() {
        for (String profil : environment.getActiveProfiles()) {
            if ("prod".equalsIgnoreCase(profil)) {
                throw new IllegalStateException(
                        "Sahte e-devlet saglayicisi uretim profilinde yuklenemez. "
                                + "Gercek EDevletAuthProvider gerceklestirimi tanimlanmali.");
            }
        }
        log.warn("SAHTE e-devlet saglayicisi aktif -- gercek kimlik dogrulamasi YAPILMIYOR. "
                + "Yalnizca gelistirme ve test icindir.");
    }

    /**
     * Kodu oldugu gibi kimlige cevirir; hicbir dogrulama yapmaz.
     *
     * Hata mesajlarinda kodun kendisi GECMEZ: gercek hayatta bu deger bir
     * kimlik bilgisi olacak ve mesaj hem log'a hem istemciye gidiyor.
     * Aliskanligi simdiden dogru kurmak, dokuman geldiginde bu kurali
     * yeniden hatirlamak zorunda kalmamak demek.
     */
    @Override
    public EDevletIdentity verify(String authorizationCode) {
        if (authorizationCode == null || authorizationCode.isBlank()) {
            throw new EDevletAuthenticationException("E-devlet doğrulama kodu boş");
        }

        String[] parcalar = authorizationCode.trim().split(AYIRAC);
        String tcNo = parcalar[0].trim();

        if (tcNo.isEmpty()) {
            throw new EDevletAuthenticationException("E-devlet doğrulama kodu geçersiz");
        }

        return new EDevletIdentity(
                tcNo,
                parcalar.length > 1 ? parcalar[1].trim() : null,
                parcalar.length > 2 ? parcalar[2].trim() : null);
    }
}
