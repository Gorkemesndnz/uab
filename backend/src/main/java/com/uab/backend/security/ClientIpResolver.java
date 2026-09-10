package com.uab.backend.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Set;

/**
 * Istegi yapan istemcinin IP adresini cikarir.
 *
 * NEDEN AYRI BIR SINIF: bu mantik onceden iki yerde birbirinden farkli
 * sekilde kopyalanmisti (AuditAspect X-Forwarded-For'a bakiyor,
 * AuthAuditEventListener bakmiyordu). Ayni soruya iki farkli cevap
 * verilmesi, denetim kaydindaki IP ile kilit sayacindaki IP'nin farkli
 * olmasi demekti.
 *
 * GUVENLIK NOKTASI -- X-FORWARDED-FOR TAKLIT EDILEBILIR:
 * Bu baslik istemci tarafindan uydurulabilir. Vekil sunucu arkasinda
 * calisirken gercek IP'yi ogrenmenin tek yolu bu baslik, ama vekil YOKKEN
 * ona guvenmek acik demek: saldirgan her istekte basligi degistirip
 * IP bazli kilidi tamamen atlardi (her deneme "yeni bir IP"den gelmis
 * gorunurdu).
 *
 * Bu yuzden baslik yalnizca GUVENILEN bir vekilden geldiginde okunur.
 * Guvenilen vekil listesi bos ise (varsayilan) baslik hic dikkate alinmaz
 * ve dogrudan baglanti adresi kullanilir. Yani:
 *
 *   - Vekilsiz kurulum (varsayilan): baslik yok sayilir, taklit ise yaramaz.
 *   - Vekil arkasinda: app.security.trusted-proxies ile vekilin adresi
 *     verilir, ancak o adresten gelen istekte baslik okunur.
 *
 * Yanlis yapilandirmanin bedeli asimetrik oldugu icin varsayilan "guvenme"
 * yonunde: vekil tanimlanmazsa en kotu ihtimalle ayni vekilin arkasindaki
 * kullanicilar ayni IP'den gorunur (kilit biraz genis calisir); tersi
 * durumda ise koruma tamamen devre disi kalirdi.
 */
@Component
public class ClientIpResolver {

    private static final String FORWARDED_HEADER = "X-Forwarded-For";

    /**
     * Basligin okunacagi vekil adresleri. Bos birakilirsa baslik hic
     * okunmaz -- vekilsiz kurulumun guvenli varsayilani budur.
     */
    private final Set<String> trustedProxies;

    public ClientIpResolver(
            @Value("${app.security.trusted-proxies:}") List<String> configuredProxies) {
        this.trustedProxies = Set.copyOf(configuredProxies);
    }

    /**
     * Istegin geldigi IP. HTTP baglami yoksa (zamanlanmis gorev vb.) null.
     */
    public String resolve(HttpServletRequest request) {
        if (request == null) {
            return null;
        }

        String directAddress = request.getRemoteAddr();

        // Baslik yalnizca guvenilen bir vekilden geliyorsa dikkate alinir.
        if (directAddress != null && trustedProxies.contains(directAddress)) {
            String forwarded = request.getHeader(FORWARDED_HEADER);
            if (forwarded != null && !forwarded.isBlank()) {
                // Baslik "istemci, vekil1, vekil2" zinciri tutar; ilki istemcidir.
                String client = forwarded.split(",")[0].trim();
                if (!client.isEmpty()) {
                    return client;
                }
            }
        }

        return directAddress;
    }

    /**
     * Icinde bulunulan HTTP isteginin IP'si.
     *
     * Denetim kaydi gibi, istek nesnesini parametre olarak tasimayan
     * yerler icin. HTTP baglami yoksa null doner.
     */
    public String resolveCurrent() {
        if (!(RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        return resolve(attributes.getRequest());
    }
}
