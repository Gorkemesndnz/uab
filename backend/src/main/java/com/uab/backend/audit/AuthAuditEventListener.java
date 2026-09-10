package com.uab.backend.audit;

import com.uab.backend.crypto.TcNoProtector;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Giris denemelerini denetim kaydina yazar.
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

    public AuthAuditEventListener(AuditService auditService, TcNoProtector tcNoProtector) {
        this.auditService = auditService;
        this.tcNoProtector = tcNoProtector;
    }

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) {
        UserDetails principal = (UserDetails) event.getAuthentication().getPrincipal();

        record("LOGIN_SUCCESS", principal.getUsername(), "Giriş başarılı");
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
                getClientIp()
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

    private String getClientIp() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();

        if (attrs == null) {
            return null;
        }

        HttpServletRequest request = attrs.getRequest();
        return request.getRemoteAddr();
    }
}
