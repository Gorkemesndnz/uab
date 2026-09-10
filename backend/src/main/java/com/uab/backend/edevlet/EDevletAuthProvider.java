package com.uab.backend.edevlet;

/**
 * E-devlet ile kimlik dogrulamanin sistemdeki tek giris noktasi.
 *
 * DOKUMAN GELDIGINDE DEGISECEK TEK YER BURASI. Uygulamanin geri kalani
 * bu arayuzun arkasinda ne oldugunu bilmez: gercek bir HTTP cagrisi mi,
 * OAuth2 akisi mi, SAML mi. Boylece e-devlet'in gercek protokolu
 * ogrenildiginde yalnizca bu arayuzun bir gerceklestirimi yazilir;
 * TC'nin korunmasiyla ilgili butun mantik (denetim, maskeleme, kayit
 * acma, deneme siniri, oturum iptali) oldugu gibi kalir.
 *
 * NEDEN SIMDI GERCEK CAGRI YAZMIYORUZ: e-devlet entegrasyon dokumani
 * elimizde yok. Tahmine dayali bir OAuth2 istemcisi yazmak, dokuman
 * geldiginde cope gidecek kod uretmek olurdu -- ustelik "calisiyormus
 * gibi gorunen" kod, ki bu daha kotusu. Sinir burada cizildi: bu
 * arayuzun UZERINDEKI her sey gercek ve test edilmis durumda.
 */
public interface EDevletAuthProvider {

    /**
     * E-devlet'ten donen dogrulama kodunu/token'i kimlige cevirir.
     *
     * @param authorizationCode e-devlet'in yonlendirmeyle geri verdigi deger.
     *                          Bu bir KIMLIK BILGISIDIR: loglanmaz, denetim
     *                          kaydina yazilmaz, hata mesajina konmaz.
     * @return dogrulanmis kimlik; asla null donmez
     * @throws EDevletAuthenticationException dogrulama basarisizsa
     */
    EDevletIdentity verify(String authorizationCode);
}
