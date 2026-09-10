package com.uab.backend.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.function.Function;

@Service
public class JwtService {

    @Value("${app.jwt.secret}")
    private String secret;

    @Value("${app.jwt.expiration-ms}")
    private long expirationMs;

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes());
    }

    /**
     * Her token'a rastgele bir oturum kimligi (jti) gomulur.
     *
     * Neden: cikis yapildiginda o token'i tek tek iptal edebilmek icin bir
     * tutamak gerekiyor. Tutamak olarak token'in kendisini saklamak yanlis
     * olurdu -- token bir kimlik bilgisidir, kopyasini veritabaninda tutmak
     * calinabilecek seyin bir orneğini daha uretirdi. jti ise rastgele bir
     * numara: sizsa bile imzali token olmadan hicbir ise yaramaz.
     *
     * Ayni kullaniciya ayni anda iki token verilirse jti'leri farkli olur;
     * boylece telefondan cikis yapmak bilgisayardaki oturumu dusurmez.
     */
    public String generateToken(String tcNo, String role) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(tcNo)
                .claim("role", role)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(getSigningKey())
                .compact();
    }

    public String extractTcNo(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public String extractRole(String token) {
        return extractClaim(token, claims -> claims.get("role", String.class));
    }

    /** Token'in oturum kimligi; iptal listesinde bu deger aranir. */
    public String extractJti(String token) {
        return extractClaim(token, Claims::getId);
    }

    /**
     * Token'in son kullanma ani.
     *
     * Iptal kaydinin ne zamana kadar tutulmasi gerektigini belirler: bu
     * andan sonra token zaten imza dogrulamasinda reddedilir, kaydin
     * listede durmasinin anlami kalmaz.
     */
    public Instant extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration).toInstant();
    }

    public boolean isTokenValid(String token, String tcNo) {
        String extractedTcNo = extractTcNo(token);
        return extractedTcNo.equals(tcNo) && !isTokenExpired(token);
    }

    private boolean isTokenExpired(String token) {
        return extractClaim(token, Claims::getExpiration).before(new Date());
    }

    private <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        Claims claims = Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return claimsResolver.apply(claims);
    }
}
