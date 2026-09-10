package com.uab.backend.security;

import com.uab.backend.entity.RevokedToken;
import com.uab.backend.repository.RevokedTokenRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cikis yapilmis token'lari iptal listesinde tutar ve her istekte kontrol eder.
 *
 * NEDEN GEREKLI: "Cikis yap" dugmesi token'i yalnizca tarayicidan siliyordu.
 * Backend o token'i suresi dolana kadar (varsayilan 1 saat) kabul etmeye
 * devam ediyordu. Token bir yerden ele gecmisse -- paylasilan bilgisayar,
 * tarayici gecmisi, bir kayit dosyasi -- cikis yapmak saldirgani
 * durdurmuyordu. Kullanici korundugunu saniyor, korunmuyordu.
 *
 * NEDEN TOKEN'IN KENDISI SAKLANMIYOR: token bir kimlik bilgisidir, sifre
 * gibi. Kopyasini veritabaninda tutmak, calinabilecek seyin bir ornegini
 * daha uretirdi -- bu tabloyu okuyan biri dogrudan oturum ele gecirirdi.
 * Bunun yerine token'a rastgele bir oturum kimligi (jti) gomulu; burada
 * yalnizca o kimlik durur. jti sizsa bile imzali token olmadan ise yaramaz.
 *
 * NEDEN BELLEK DEGIL VERITABANI (kalici kaynak olarak): giris deneme sayaci
 * bilincli olarak bellekte tutuluyor, cunku kaybolmasi en fazla saldirgana
 * birkac deneme hakki verir. Burada tam tersi gecerli: iptal bilgisi
 * kaybolursa iptal edilmis token YENIDEN GECERLI olur. Yani uygulamanin
 * yeniden baslamasi saldirganin isine yarardi.
 *
 * BELLEKTEKI KOPYA NEDEN VAR: iptal kontrolu HER korumali istekte yapiliyor.
 * Her seferinde veritabanina gitmek, en sik calisan yola bir sorgu eklemek
 * demekti. Bunun yerine liste bellekte tutuluyor, veritabani ise kalici
 * kaynak: acilista bellege yuklenir, her iptalde ikisi birden guncellenir.
 * Iki kopyanin ayrisma riski yok, cunku yazma tek noktadan (revoke) geciyor.
 */
@Service
public class TokenRevocationService {

    private static final Logger log = LoggerFactory.getLogger(TokenRevocationService.class);

    private final RevokedTokenRepository repository;

    /**
     * jti -> token'in son kullanma ani.
     *
     * Sureyi de tutuyoruz ki temizlik hangi kaydin atilabilecegini
     * veritabanina sormadan bilebilsin.
     */
    private final Map<String, Instant> iptalEdilenler = new ConcurrentHashMap<>();

    public TokenRevocationService(RevokedTokenRepository repository) {
        this.repository = repository;
    }

    /**
     * Acilista kalici listeyi bellege yukler.
     *
     * Bu adim olmasaydi uygulamanin yeniden baslamasi butun iptalleri
     * unuttururdu -- yani cikis yapilmis bir token yeniden calisir hale
     * gelirdi. Acig'in ta kendisi geri gelirdi.
     */
    @PostConstruct
    @Transactional(readOnly = true)
    public void yukle() {
        Instant simdi = Instant.now();
        int yuklenen = 0;
        for (RevokedToken kayit : repository.findAll()) {
            // Suresi gecmisleri yuklemiyoruz: zaten JWT dogrulamasindan
            // gecemezler, bellekte yer kaplamalarinin anlami yok.
            if (kayit.getExpiresAt().isAfter(simdi)) {
                iptalEdilenler.put(kayit.getJti(), kayit.getExpiresAt());
                yuklenen++;
            }
        }
        log.info("Iptal listesi yuklendi: {} gecerli kayit", yuklenen);
    }

    /**
     * Token'i iptal eder. Ayni jti ikinci kez gelirse sessizce gecilir.
     *
     * Tekrar neden hata degil: ag istegi tekrarlanabilir, iki es zamanli
     * cikis istegi ayni token'i tasiyabilir. Ikisi de ayni sonucu istiyor
     * ve sonuc zaten saglanmis durumda; hata dondurmek yalnizca cagiran
     * tarafi bosuna zorlastirirdi.
     *
     * (Pratikte ayni token'la ikinci cikis istegi buraya hic ulasmaz:
     * token artik iptal listesinde oldugu icin filtre onu daha once
     * reddeder. Bu kontrol yine de duruyor -- es zamanli iki istek ayni
     * anda filtreden gecmis olabilir.)
     */
    @Transactional
    public void revoke(String jti, Instant expiresAt) {
        if (jti == null || expiresAt == null) {
            return;
        }
        if (iptalEdilenler.putIfAbsent(jti, expiresAt) != null) {
            return;
        }
        if (!repository.existsById(jti)) {
            repository.save(new RevokedToken(jti, expiresAt, Instant.now()));
        }
    }

    /** Token iptal edilmisse true. Her korumali istekte sorulur. */
    public boolean isRevoked(String jti) {
        return jti != null && iptalEdilenler.containsKey(jti);
    }

    /**
     * Suresi gecmis kayitlari hem bellekten hem veritabanindan atar.
     *
     * Saatte bir calisir. Daha sik calistirmanin faydasi yok: kayitlar
     * ancak token'in omru (varsayilan 1 saat) dolunca atilabilir hale
     * geliyor. Temizlik olmasaydi tablo her cikista bir satir daha alarak
     * suresiz buyurdu.
     */
    @Scheduled(fixedDelayString = "${app.security.token-cleanup-ms:3600000}")
    @Transactional
    public void temizle() {
        Instant simdi = Instant.now();
        iptalEdilenler.entrySet().removeIf(e -> e.getValue().isBefore(simdi));
        int silinen = repository.deleteExpired(simdi);
        if (silinen > 0) {
            log.debug("Iptal listesinden {} suresi gecmis kayit silindi", silinen);
        }
    }

    /**
     * Butun iptalleri siler.
     *
     * Testlerin birbirini etkilememesi icin var: liste bellekte duruyor ve
     * testler ayni Spring baglamini paylasiyor. Uretim akisinda cagrilmaz --
     * iptalleri toptan geri almak, cikis yapilmis butun oturumlari yeniden
     * acmak demek olurdu.
     */
    @Transactional
    public void clearAll() {
        iptalEdilenler.clear();
        repository.deleteAll();
    }

    /** Testlerin bellek durumunu gozlemlemesi icin. */
    Set<String> iptalEdilenJtiler() {
        return Set.copyOf(iptalEdilenler.keySet());
    }
}
