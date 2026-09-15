package com.uab.backend.audit;

import com.uab.backend.crypto.TcNoProtector;
import com.uab.backend.security.ClientIpResolver;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

/**
 * Giris ve cikis olaylarini denetim kaydina yazar.
 *
 * Buradaki kullanici adi TC kimlik numarasidir; denetim kaydina ACIK
 * yazilmaz. Sebebi: audit_logs kalici bir tablo (ayrica bir yil boyunca
 * log dosyasinda da duruyor) ve her giris denemesinde bir satir uretiliyor.
 * TC acik yazilsaydi asil tablodaki sifrelemenin bir anlami kalmazdi --
 * ayni veritabaninda, sifresiz, ustelik tarihce halinde durur olurdu.
 *
 * Basarisiz denemede bu daha da onemli: girilen TC'nin sisteme kayitli
 * olmasi gerekmiyor, yani kimligi dogrulanmamis biri istedigi numarayi
 * denetim tablosuna yazdirabilirdi.
 *
 * Bunun yerine iki sey yaziyoruz: maskeli TC (kaydi okuyan insan icin) ve
 * arama parmak izi (ayni kisinin denemelerini birbirine baglamak icin --
 * anahtar olmadan numaraya geri donulemez).
 */
@Component
public class AuthAuditEventListener {

    /** audit_logs.actor_username sutununun genisligi. */
    private static final int MAX_ACTOR_LENGTH = 100;

    private final AuditService auditService;
    private final TcNoProtector tcNoProtector;
    private final ClientIpResolver clientIpResolver;

    public AuthAuditEventListener(AuditService auditService, TcNoProtector tcNoProtector,
                                  ClientIpResolver clientIpResolver) {
        this.auditService = auditService;
        this.tcNoProtector = tcNoProtector;
        this.clientIpResolver = clientIpResolver;
    }

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        UserDetails principal = (UserDetails) event.getAuthentication().getPrincipal();

        record("LOGIN_SUCCESS", principal.getUsername(), "Giriş başarılı");
    }

    /**
     * Cikisi denetim kaydina yazar.
     *
     * NEDEN GEREKLI: girisler kaydediliyordu ama cikislar kaydedilmiyordu.
     * Bu, "kim ne zaman TC verisine erisebildi" sorusunun yalnizca ilk
     * yarisini cevaplamak demek: oturumun ne zaman BASLADIGI biliniyor,
     * ne zaman BITTIGI bilinmiyordu. Bir olay incelemesinde erisim
     * penceresinin ust sinirini koyamamak, alt sinirini bilmek kadar
     * onemli bir eksik -- ozellikle giris e-devletle yapilacagi ve
     * kimligin gercek bir vatandasa karsilik geldigi bir sistemde.
     *
     * Ayrica cikisin KAYDI, cikisin kendisinin calistiginin da delili:
     * oturumun kapatildigini iddia eden bir kullanici ile kaydin sustugu
     * bir durum birbirinden ayirt edilebilir hale geliyor.
     *
     * Bu metot, cikis islemi YAPILMADAN once cagrilir (bkz. AuthController).
     * Sebep: kaydi sona koysaydik, iptal sirasinda bir hata olustugunda
     * denetim izi hic yazilmazdi -- yani en cok bilgi istedigimiz durumda
     * kayit sessiz kalirdi. Once yaziyoruz; kayit "cikis istendi" demektir,
     * istegin kendisi zaten yetkili bir oturumdan gelmis olur.
     */
    public void recordLogout(String tcNo) {
        record("LOGOUT", tcNo, "Çıkış yapıldı");
    }

    @EventListener
    public void onFailure(AbstractAuthenticationFailureEvent event) {
        String attemptedUsername = String.valueOf(event.getAuthentication().getPrincipal());

        // Cerceve mesaji ("Bad credentials") kullanici adini icermiyor; yine de
        // ileride degisme ihtimaline karsi denemeyi olduğu gibi tasimiyoruz.
        record("LOGIN_FAILURE", attemptedUsername, "Giriş başarısız");
    }

    /**
     * Denetim satirini yazar. actor_username maskeli TC, entity_id ise arama
     * parmak izidir: "ayni numarayla kac kere denendi" sorusu parmak izi
     * uzerinden cevaplanabilir, numaranin kendisi ise kayitta durmaz.
     */
    private void record(String action, String tcNo, String detail) {
        auditService.record(
                null,
                maskedActor(tcNo),
                action,
                "User",
                searchHashOrNull(tcNo),
                detail,
                clientIpResolver.resolveCurrent()
        );
    }

    /**
     * actor_username sutununa yazilacak deger.
     *
     * Sutun NOT NULL ve 100 karakter. Giris ekranina TC yerine herhangi bir
     * sey yazilabildigi icin iki ucu da kapatiyoruz: bos/okunamaz deger
     * kaydin yazilmasini engellemesin, cok uzun deger de sutuna sigmayip
     * denetim kaydini dusurmesin. Denetim kaydini kaybetmek, kaydin
     * eksik olmasindan daha kotu.
     */
    private static String maskedActor(String tcNo) {
        String masked = AuditAspect.maskIfTcNo(tcNo);
        return masked.length() > MAX_ACTOR_LENGTH
                ? masked.substring(0, MAX_ACTOR_LENGTH)
                : masked;
    }

    /**
     * Parmak izi TC'nin tamamindan uretilir. Giris ekranina TC yerine baska
     * bir sey yazilmis olabilir; boyle bir degeri parmak izine cevirmek
     * anlamsiz oldugu icin bos birakiyoruz.
     */
    private String searchHashOrNull(String tcNo) {
        if (tcNo == null || tcNo.length() != 11 || !tcNo.chars().allMatch(Character::isDigit)) {
            return null;
        }
        return tcNoProtector.searchHash(tcNo);
    }

}
