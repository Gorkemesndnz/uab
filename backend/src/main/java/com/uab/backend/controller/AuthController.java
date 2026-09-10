package com.uab.backend.controller;

import com.uab.backend.crypto.TcNoProtector;
import com.uab.backend.edevlet.EDevletAuthenticationException;
import com.uab.backend.edevlet.EDevletLoginService;
import com.uab.backend.entity.LoginMethod;
import com.uab.backend.entity.User;
import com.uab.backend.repository.UserRepository;
import com.uab.backend.dto.EDevletLoginRequest;
import com.uab.backend.dto.LoginRequest;
import com.uab.backend.dto.LoginResponse;
import com.uab.backend.exception.InvalidCredentialsException;
import com.uab.backend.exception.TooManyLoginAttemptsException;
import com.uab.backend.security.ClientIpResolver;
import com.uab.backend.security.JwtService;
import com.uab.backend.security.LoginAttemptService;
import com.uab.backend.security.TokenRevocationService;
import jakarta.servlet.http.HttpServletRequest;
import io.jsonwebtoken.JwtException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final LoginAttemptService loginAttemptService;
    private final TcNoProtector tcNoProtector;
    private final ClientIpResolver clientIpResolver;
    private final TokenRevocationService tokenRevocationService;
    private final EDevletLoginService eDevletLoginService;
    private final UserRepository userRepository;

    public AuthController(AuthenticationManager authenticationManager,
                          JwtService jwtService,
                          LoginAttemptService loginAttemptService,
                          TcNoProtector tcNoProtector,
                          ClientIpResolver clientIpResolver,
                          TokenRevocationService tokenRevocationService,
                          EDevletLoginService eDevletLoginService,
                          UserRepository userRepository) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.loginAttemptService = loginAttemptService;
        this.tcNoProtector = tcNoProtector;
        this.clientIpResolver = clientIpResolver;
        this.tokenRevocationService = tokenRevocationService;
        this.eDevletLoginService = eDevletLoginService;
        this.userRepository = userRepository;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        String hesapAnahtari = hesapAnahtari(request.getTcNo());
        String ip = clientIpResolver.resolve(httpRequest);

        // Kilit kontrolu sifre DOGRULANMADAN once: kilitliyken dogru sifre
        // girilmesi de kilidi asmamali, yoksa deneme sinirinin anlami kalmaz.
        if (loginAttemptService.isBlocked(hesapAnahtari, ip)) {
            throw new TooManyLoginAttemptsException(
                    kilitMesaji(loginAttemptService.remainingLock(hesapAnahtari, ip)));
        }

        // E-devlet hesaplari sifreyle giremez.
        //
        // Kontrol NEDEN BURADA: UserDetailsServiceImpl'e konsaydi token
        // dogrulamasini da keserdi -- e-devletle giren kullanici hicbir
        // korumali uca giremezdi. Orasi "bu kullanici kim" sorusunun
        // cevabi; burasi ise "sifreyle girmeye calisiyor" durumunun ta
        // kendisi. Kural, ait oldugu yolda duruyor.
        //
        // Bu hesaplarin password_hash sutununda BCrypt bicimine uymayan bir
        // isaret deger var, yani dogrulama zaten basarisiz olurdu. Yine de
        // acikca reddediyoruz: korumanin "hash eslesmiyor" gibi dolayli bir
        // yan etkiye dayanmasi kirilgan olurdu -- ileride biri o sutunu
        // doldurdugunda koruma sessizce kalkardi.
        if (sadeceEdevletHesabi(request.getTcNo())) {
            loginAttemptService.recordFailure(hesapAnahtari, ip);
            throw new InvalidCredentialsException("TC no veya şifre hatalı");
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getTcNo(), request.getPassword())
            );
        } catch (BadCredentialsException ex) {
            loginAttemptService.recordFailure(hesapAnahtari, ip);
            throw new InvalidCredentialsException("TC no veya şifre hatalı");
        }

        String role = authentication.getAuthorities().stream()
                .findFirst()
                .map(GrantedAuthority::getAuthority)
                .orElseThrow(() -> new InvalidCredentialsException("Kullanıcının rolü bulunamadı"));

        loginAttemptService.recordSuccess(hesapAnahtari, ip);

        String token = jwtService.generateToken(request.getTcNo(), role);

        return new LoginResponse(token, request.getTcNo(), role);
    }

    /**
     * E-devlet ile giris.
     *
     * Sifreli giristen tek farki "sifre dogru mu" adiminin yerine
     * "e-devlet ne diyor" adiminin gecmesi. Sonrasi ayni: ayni JWT, ayni
     * rol, ayni oturum. Onceki asamalarda kurulan korumalar bu kapiyi da
     * kapsar:
     *
     *   - Deneme siniri (Asama 2): IP bazinda burada da isliyor. Hesap
     *     bazli sayac icin acik TC gerekiyor ve o, dogrulama bitene kadar
     *     elimizde olmuyor; IP sayaci bu kapida asil korumayi zaten
     *     sagliyor cunku saldirgan e-devlet'i atlatamadan buraya
     *     ulasamiyor.
     *   - Oturum iptali (Asama 3): uretilen token digerleriyle ayni
     *     yoldan iptal edilebiliyor.
     *
     * Yanit govdesinde acik TC donuyor -- sifreli giristeki davranisin
     * aynisi. Kullanici kendi TC'sini zaten biliyor; bu yeni bir sizinti
     * degil, mevcut sozlesmenin surdurulmesi.
     */
    @PostMapping("/edevlet/login")
    public LoginResponse edevletLogin(@RequestBody EDevletLoginRequest request,
                                      HttpServletRequest httpRequest) {
        String ip = clientIpResolver.resolve(httpRequest);

        // Kilit kontrolu dogrulamadan ONCE: e-devlet ucuna yapilan
        // otomatik denemeler de sayilmali. Hesap anahtari yok, cunku TC
        // henuz bilinmiyor -- bu kapida IP sayaci calisiyor.
        if (loginAttemptService.isBlocked(null, ip)) {
            throw new TooManyLoginAttemptsException(
                    kilitMesaji(loginAttemptService.remainingLock(null, ip)));
        }

        User user;
        try {
            user = eDevletLoginService.authenticate(request.getAuthorizationCode());
        } catch (EDevletAuthenticationException ex) {
            loginAttemptService.recordFailure(null, ip);
            throw ex;
        }

        loginAttemptService.recordSuccess(null, ip);

        // Acik TC yalnizca burada, token uretilirken kullaniliyor; bir
        // alana ya da log'a dusmuyor.
        String tcNo = tcNoProtector.decrypt(user.getTcCipher());
        String role = "ROLE_" + user.getRole().name();

        return new LoginResponse(jwtService.generateToken(tcNo, role), tcNo, role);
    }

    /**
     * Cikis: token'i iptal listesine alir, boylece suresi dolmadan once de
     * gecersiz hale gelir.
     *
     * ONCEKI DURUM: cikis tamamen istemci tarafindaydi -- token yalnizca
     * tarayicidan siliniyordu, backend onu suresi dolana kadar (varsayilan
     * 1 saat) kabul etmeye devam ediyordu. Token bir yerden ele gecmisse
     * cikis yapmak saldirgani durdurmuyordu; kullanici korundugunu saniyordu.
     *
     * Iptal TOKEN bazinda, kullanici bazinda degil: telefonundan cikis yapan
     * biri bilgisayarindaki oturumunun da dusmesini beklemez.
     *
     * 204 doner: silinecek bir sey yoktu ya da silindi, her iki durumda da
     * sonuc ayni ve govdede soylenecek bir sey yok.
     */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest) {
        String token = bearerToken(httpRequest);
        if (token != null) {
            // Bozuk ya da imzasi tutmayan token: iptal edilecek gecerli bir
            // oturum yok demektir. Cikis istegi yine de basarili sayilir --
            // kullanicinin ulasmak istedigi sonuc (oturum kapali) saglanmis
            // durumda ve hata dondurmek cikis akisini bosuna zorlastirirdi.
            try {
                tokenRevocationService.revoke(
                        jwtService.extractJti(token), jwtService.extractExpiration(token));
            } catch (JwtException ignored) {
                // Bilincli olarak yutuluyor; yukaridaki aciklamaya bakiniz.
            }
        }
        return ResponseEntity.noContent().build();
    }

    /** Authorization basligindan "Bearer " onekini ayiklar. */
    private static String bearerToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return null;
        }
        String token = header.substring(7).trim();
        return token.isEmpty() ? null : token;
    }

    /**
     * Hesap yalnizca e-devletle mi giriyor.
     *
     * Hata mesaji bilincli olarak sifre hatasiyla AYNI: "bu TC e-devlet
     * hesabi" demek, saldirgana hangi TC'lerin sistemde kayitli oldugunu
     * soylerdi. Kullanici numaralandirmasi (user enumeration) tam olarak
     * budur ve giris ekraninda kacinilmasi gereken seydir.
     */
    private boolean sadeceEdevletHesabi(String tcNo) {
        if (tcNo == null || tcNo.isBlank()) {
            return false;
        }
        return userRepository.findByTcHash(tcNoProtector.searchHash(tcNo.trim()))
                .map(user -> user.getLoginMethod() == LoginMethod.EDEVLET)
                .orElse(false);
    }

    /**
     * Sayacin anahtari olarak acik TC degil, arama parmak izi kullanilir.
     *
     * Sebep: bu deger bellekte bir Map'te duruyor ve bellek dokumu alinabilir.
     * Veritabaninda ve denetim kaydinda TC'yi acik birakmamak icin ugrasip
     * burada acik tutmak, korumada yeni bir delik acmak olurdu.
     *
     * TC bicimine uymayan girdiler (bos, harfli, eksik haneli) parmak izine
     * cevrilmeden oldugu gibi kullanilir: bunlar zaten kimlik numarasi degil.
     */
    private String hesapAnahtari(String tcNo) {
        if (tcNo == null || tcNo.isBlank()) {
            return null;
        }
        String trimmed = tcNo.trim();
        if (trimmed.length() != 11 || !trimmed.chars().allMatch(Character::isDigit)) {
            return trimmed;
        }
        return tcNoProtector.searchHash(trimmed);
    }

    /**
     * Kullaniciya ne kadar bekleyecegini soyler. Sure vermeseydik kullanici
     * neyin degistigini anlamadan tekrar tekrar denerdi.
     */
    private String kilitMesaji(Duration kalan) {
        long dakika = Math.max(1, kalan.toMinutes() + (kalan.toSecondsPart() > 0 ? 1 : 0));
        return "Çok fazla hatalı giriş denemesi yapıldı. "
                + "Lütfen " + dakika + " dakika sonra tekrar deneyin.";
    }
}
