package com.uab.backend.edevlet;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Uretimde gercek bir e-devlet saglayicisi tanimli mi diye bakar.
 *
 * NEDEN GEREKLI: sahte saglayici prod profilinde yuklenmiyor
 * (@Profile("!prod")). Dolayisiyla gercek gerceklestirim yazilmadan
 * uretime cikilirsa EDevletLoginService bagimliligini bulamaz ve uygulama
 * zaten acilmaz -- ki bu DOGRU davranistir, e-devletsiz sessizce calismasi
 * cok daha kotu olurdu.
 *
 * Sorun sadece su: Spring'in verecegi hata "no qualifying bean of type
 * EDevletAuthProvider" olurdu. Teslim aninda bu mesaji goren kisinin ne
 * yapmasi gerektigini anlamasi zor. Burasi ayni engeli koruyup mesaji
 * anlasilir hale getiriyor: neyin eksik oldugunu ve nereye bakilacagini
 * soyluyor.
 *
 * Bu sinif, gercek gerceklestirim yazildiginda SILINMEZ -- ilerde biri
 * onu kaldirirsa ayni koruma yine devrede olsun.
 */
@Configuration
@Profile("prod")
public class EDevletProviderCheck {

    private final ObjectProvider<EDevletAuthProvider> saglayici;

    public EDevletProviderCheck(ObjectProvider<EDevletAuthProvider> saglayici) {
        this.saglayici = saglayici;
    }

    @PostConstruct
    void saglayiciTanimliMi() {
        if (saglayici.getIfAvailable() == null) {
            throw new IllegalStateException("""
                    Uretim profilinde e-devlet saglayicisi tanimli degil.

                    EDevletAuthProvider arayuzunun gercek bir gerceklestirimi \
                    yazilip @Component olarak tanimlanmali. Gelistirmede \
                    kullanilan StubEDevletAuthProvider uretimde bilincli olarak \
                    yuklenmez: sahte dogrulayici uretimde calissaydi kimlik \
                    dogrulama tamamen ortadan kalkar, herkes istedigi TC ile \
                    girebilirdi.

                    Ayrinti icin: README > E-devlet ile giris""");
        }
    }
}
