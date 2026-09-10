package com.uab.backend.edevlet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Uretimde gercek e-devlet saglayicisi yoksa uygulama acilmamali.
 *
 * Bu kontrol olmasaydi da uygulama acilmazdi (sahte saglayici prod'da
 * yuklenmiyor, bagimlilik bulunamazdi). Buradaki kazanc hatanin
 * ANLASILIR olmasi: teslim aninda "no qualifying bean" yazan bir yigin
 * izini goren kisinin ne yapmasi gerektigini bilmesi zor.
 */
class EDevletProviderCheckTest {

    /** Belirtilen degeri donduren asgari bir ObjectProvider. */
    private static ObjectProvider<EDevletAuthProvider> saglayiciyla(EDevletAuthProvider deger) {
        return new ObjectProvider<>() {
            @Override
            public EDevletAuthProvider getIfAvailable() {
                return deger;
            }

            @Override
            public EDevletAuthProvider getObject() {
                return deger;
            }

            @Override
            public EDevletAuthProvider getObject(Object... args) {
                return deger;
            }

            @Override
            public EDevletAuthProvider getIfUnique() {
                return deger;
            }
        };
    }

    /**
     * ASIL TEST: saglayici yoksa acilis durmali.
     *
     * Durmasaydi sistem e-devlet girisi olmadan sessizce calisirdi ve
     * bu ancak ilk aday giris yapmaya calistiginda fark edilirdi.
     */
    @Test
    void saglayiciYoksa_acilisDurur() {
        EDevletProviderCheck kontrol = new EDevletProviderCheck(saglayiciyla(null));

        assertThatThrownBy(kontrol::saglayiciTanimliMi)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("EDevletAuthProvider");
    }

    /**
     * Hata mesaji ne yapilmasi gerektigini soylemeli.
     * Teslim aninda bu metni okuyan kisinin yonlendirilecegi tek yer o.
     */
    @Test
    void hataMesaji_neYapilacaginiSoyler() {
        EDevletProviderCheck kontrol = new EDevletProviderCheck(saglayiciyla(null));

        assertThatThrownBy(kontrol::saglayiciTanimliMi)
                .hasMessageContaining("README");
    }

    @Test
    void saglayiciVarsa_acilisDevamEder() {
        EDevletAuthProvider gercek = kod -> new EDevletIdentity("12345678901", "Ad", "Soyad");

        EDevletProviderCheck kontrol = new EDevletProviderCheck(saglayiciyla(gercek));

        assertThatCode(kontrol::saglayiciTanimliMi).doesNotThrowAnyException();
    }
}
