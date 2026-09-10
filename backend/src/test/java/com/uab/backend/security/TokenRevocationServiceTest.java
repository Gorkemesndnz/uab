package com.uab.backend.security;

import com.uab.backend.entity.RevokedToken;
import com.uab.backend.repository.RevokedTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Iptal listesinin kendi mantigi.
 *
 * LogoutIntegrationTest uctan uca bakiyor: "cikis yapinca token gercekten
 * reddediliyor mu". Buradaki sorular orada gorulemeyecek olanlar: yeniden
 * baslatma iptalleri unutuyor mu, temizlik dogru kayitlari mi atiyor,
 * sinir durumlar (null, tekrar) sasirtiyor mu.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TokenRevocationServiceTest {

    @Mock
    private RevokedTokenRepository revokedTokenRepository;

    private TokenRevocationService service;

    /** Sahte deponun icerigi; kalicilik davranisini gozlemlemek icin. */
    private List<RevokedToken> kayitlar;

    private static Instant gelecek() {
        return Instant.now().plus(1, ChronoUnit.HOURS);
    }

    private static Instant gecmis() {
        return Instant.now().minus(1, ChronoUnit.HOURS);
    }

    @BeforeEach
    void setUp() {
        kayitlar = new ArrayList<>();

        when(revokedTokenRepository.findAll()).thenReturn(kayitlar);
        when(revokedTokenRepository.existsById(anyString()))
                .thenAnswer(inv -> kayitlar.stream()
                        .anyMatch(k -> k.getJti().equals(inv.getArgument(0))));
        when(revokedTokenRepository.save(any(RevokedToken.class))).thenAnswer(inv -> {
            RevokedToken kayit = inv.getArgument(0);
            kayitlar.add(kayit);
            return kayit;
        });
        when(revokedTokenRepository.deleteExpired(any(Instant.class))).thenAnswer(inv -> {
            Instant simdi = inv.getArgument(0);
            int once = kayitlar.size();
            kayitlar.removeIf(k -> k.getExpiresAt().isBefore(simdi));
            return once - kayitlar.size();
        });

        service = new TokenRevocationService(revokedTokenRepository);
    }

    @Test
    void iptalEdilenToken_reddedilir() {
        service.revoke("jti-1", gelecek());

        assertThat(service.isRevoked("jti-1")).isTrue();
    }

    @Test
    void iptalEdilmemisToken_kabulEdilir() {
        service.revoke("jti-1", gelecek());

        assertThat(service.isRevoked("jti-2")).isFalse();
    }

    /**
     * ASIL RISK: uygulama yeniden baslarsa iptaller unutulmamali.
     *
     * Unutulsaydi cikis yapilmis bir token yeniden calisir hale gelirdi --
     * yani sunucunun her yeniden baslamasi saldirganin isine yarardi. Bu
     * yuzden liste yalnizca bellekte degil, veritabaninda da tutuluyor.
     */
    @Test
    void yenidenBaslatma_iptalleriUnutmaz() {
        service.revoke("jti-1", gelecek());

        // Yeni bir servis ornegi = uygulamanin yeniden baslamasi.
        TokenRevocationService yenidenBaslayan = new TokenRevocationService(revokedTokenRepository);
        yenidenBaslayan.yukle();

        assertThat(yenidenBaslayan.isRevoked("jti-1")).isTrue();
    }

    /**
     * Acilista suresi gecmis kayitlar bellege alinmamali: zaten JWT
     * dogrulamasindan gecemezler, bellekte yer kaplamalarinin anlami yok.
     */
    @Test
    void acilista_suresiGecmisKayitlarBellegeAlinmaz() {
        service.revoke("eski", gecmis());
        service.revoke("yeni", gelecek());

        TokenRevocationService yenidenBaslayan = new TokenRevocationService(revokedTokenRepository);
        yenidenBaslayan.yukle();

        assertThat(yenidenBaslayan.iptalEdilenJtiler()).containsExactly("yeni");
    }

    /**
     * Temizlik yalnizca suresi gecenleri atmali. Gecerli bir iptali atmak,
     * cikis yapilmis bir token'i yeniden acmak olurdu.
     */
    @Test
    void temizlik_sadeceSuresiGecenleriAtar() {
        service.revoke("eski", gecmis());
        service.revoke("yeni", gelecek());

        service.temizle();

        assertThat(service.isRevoked("eski")).isFalse();
        assertThat(service.isRevoked("yeni")).isTrue();
        assertThat(kayitlar).hasSize(1);
    }

    /**
     * Ayni token iki kez iptal edilirse ikinci kayit dusmemeli.
     * Es zamanli iki cikis istegi ayni token'i tasiyabilir.
     */
    @Test
    void ayniTokenIkiKezIptal_tekKayitDuser() {
        Instant sonKullanma = gelecek();

        service.revoke("jti-1", sonKullanma);
        service.revoke("jti-1", sonKullanma);

        assertThat(kayitlar).hasSize(1);
        assertThat(service.isRevoked("jti-1")).isTrue();
    }

    /**
     * Null degerler hata vermemeli.
     *
     * jti'siz bir token (bu degisiklikten once uretilmis olabilir) cikis
     * istegiyle gelirse, uygulamanin 500 dondurmesi degil sessizce gecmesi
     * gerekir.
     */
    @Test
    void nullDegerler_hataVermez() {
        service.revoke(null, gelecek());
        service.revoke("jti-1", null);

        assertThat(service.isRevoked(null)).isFalse();
        verify(revokedTokenRepository, never()).save(any(RevokedToken.class));
    }
}
