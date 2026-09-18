# ADR-0005: Stateless JWT Authentication

**Status:** Accepted
**Date:** 2026-08-26
**Faz:** Faz 3 (Auth ve Spring Security)

## Context

Backend (Spring Boot, IntelliJ'de ayrı çalışır) ve frontend (React SPA, VS
Code'da ayrı çalışır, Vite dev server) tamamen ayrı süreçler/originler.
Authentication'ın kendisi proje için ikincil önemde ama Spring Security'nin
genel kullanımını (filter chain, role-based authorization) öğrenmek birincil
hedef.

## Decision

Stateless JWT tabanlı authentication: access token (kısa ömür, ~15 dk) +
refresh token (uzun ömür, ~12 saat). Custom `JwtAuthenticationFilter`
(`OncePerRequestFilter`) her istekte `Authorization: Bearer <token>` header'ını
doğrular. Sunucu tarafında session tutulmaz. Bkz. `docs/03-SERVICE-SECURITY.md` §2.

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| Session tabanlı auth (Spring Security default, `JSESSIONID` cookie) | Ayrı origin'lerde (farklı portlarda çalışan SPA + API) cookie/CORS/CSRF yönetimi daha karmaşık; modern SPA+REST API kombinasyonunda JWT endüstri standardı ve öğretici açıdan daha yaygın kaynak var |
| OAuth2/OIDC ile harici identity provider (Keycloak vb.) | Projenin "authentication kısmı önemli değil, security kullanımını öğrenmek önemli" hedefiyle orantısız altyapı yükü; ekstra bir servis/container gerektirir |

## Consequences

- **Olumlu:** Backend tamamen stateless, yatay ölçeklenebilir (öğretici bir
  prensip); frontend token'ı `localStorage`/memory'de tutup her istekte header'a
  ekler, CORS dışında ekstra bir cookie/session karmaşıklığı yok.
- **Olumsuz / trade-off:** Token iptali (logout, kullanıcı pasif yapıldığında
  anlık erişim kesme) session tabanlı sisteme göre daha zor — access token
  süresi dolana kadar geçerli kalır. Kısa access token ömrü (15 dk) bu riski
  azaltır.
- **İleride gözden geçirilecek durum:** Anlık token iptali gerekirse (örn.
  admin bir kullanıcıyı pasif yaptığında token'ın hemen geçersiz olması
  istenirse) bir token blacklist/Redis tabanlı çözüm ayrı bir ADR ile
  değerlendirilebilir.
