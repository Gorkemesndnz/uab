package com.uab.backend.edevlet;

import com.uab.backend.crypto.TcNoProtector;

/**
 * E-devlet'in kimlik dogrulamasi sonucunda bize verdigi kimlik bilgisi.
 *
 * DIKKAT -- BU NESNE ACIK TC TASIR. Sistemde acik TC'nin dolastigi
 * sayili yerlerden biri. Bu yuzden:
 *
 *   - toString() TC'yi MASKELER. Varsayilan kayit (record) toString'i
 *     butun alanlari yazardi; bir log satiri, bir hata mesaji ya da bir
 *     debug ciktisi TC'yi duz metin olarak birakirdi. Aciklarimizi tek tek
 *     kapatirken en buyugu tam olarak buydu (bkz. denetim kaydi duzeltmesi).
 *   - Bu nesne saklanmaz, bir yere yazilmaz, oturuma konmaz. Girisin
 *     yalnizca ilk adiminda elden ele gecer ve orada biter.
 *
 * Neden ad/soyad da tasiniyor: aday sistemde kayitli degilse kaydi
 * kendiliginden aciyoruz ve isim gerekiyor. E-devlet'in bunu verecegini
 * varsayiyoruz; vermezse null gelir ve kayit yer tutucu isimle acilir.
 */
public record EDevletIdentity(String tcNo, String firstName, String lastName) {

    /**
     * TC maskeli yazilir.
     *
     * Bu metodun varligi bilincli bir savunma: nesne yanlislikla loglansa
     * bile TC duz metin dusmez. "Kimse loglamaz" varsayimina guvenmek,
     * daha once tam da bu sekilde acik birakmisti.
     */
    @Override
    public String toString() {
        return "EDevletIdentity[tcNo=" + TcNoProtector.mask(tcNo)
                + ", firstName=" + firstName + ", lastName=" + lastName + "]";
    }
}
