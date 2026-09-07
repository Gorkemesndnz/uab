# ADR-0011: Sadece TC No + Şifre ile Login, Kayıt Ekranı Yok

**Status:** Accepted
**Date:** 2026-08-26
**Faz:** Faz 1 / Faz 3

## Context

Projenin asıl amacı Spring Boot'ta Spring Security'nin genel kullanımını
(filter chain, role-based authorization, JWT) öğrenmek — authentication'ın
kendisi (kayıt akışı, şifre politikası, gerçekçi kimlik doğrulama) ikincil
önemde ve proje canlıya alınmayacak. Gerçek hayatta aday e-Devlet üzerinden,
admin ise başka bir kurumsal kimlik doğrulama yöntemiyle giriş yapacak — yani
bu projenin kendi login ekranı zaten sadece geliştirme/öğrenme amaçlı bir
placeholder. Bu netleşince "kayıt ol" ekranı ve genel `username` alanı gereksiz
karmaşıklık olarak görüldü.

## Decision

- **Register (kayıt ol) endpoint'i ve ekranı tamamen kaldırılıyor.**
- `User` entity'sinden `username` alanı kaldırılıyor — **TC no tek kimlik ve
  login alanı** oluyor.
- İki kullanıcı, Flyway seed migration'ı (`V2__seed_users.sql`) ile DB'ye
  önceden ekleniyor:

  | Rol | TC No | Şifre |
  |---|---|---|
  | CANDIDATE | `12345678901` | `123456789` |
  | ADMIN | `11111111111` | `111111111` |

- Şifre alanı için minimum uzunluk/karmaşıklık validasyonu (önceden DTO'da
  planlanan `@Size(min = 8)`) kaldırılıyor — `LoginRequest`'te sadece
  `@NotBlank` kalıyor, çünkü şifre artık kullanıcı tarafından belirlenmiyor,
  sabit ve önceden bilinen bir değer.
- `UserDetailsServiceImpl.loadUserByUsername(String tcNo)` TC no ile kullanıcı
  arar (metod adı Spring Security arayüzünden geldiği için `username` kalıyor
  ama parametre fiilen TC no'dur).

Bu değişiklik [ADR-0003](0003-single-user-entity-with-role.md)'ü kısmen
günceller: `User` entity tasarımı hâlâ geçerli (tek entity + role enum) ama
`username` alanı artık yok.

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| Register akışını tutup sadece varsayılan test kullanıcıları eklemek | Register ekranı + validasyonu + unique username kontrolü tamamen kullanılmayacak bir kod yolu olurdu — proje kapsamı dışı bir öğrenme yükü, kullanıcının açıkça "kullanılmayacak" dediği bir özellik |
| `username` alanını koruyup TC no'dan ayrı tutmak | Login'de kullanılmayacaksa `User` tablosunda gereksiz bir unique alan olarak kalır; iki farklı kimlik alanı (TC no + username) tutmanın bu proje kapsamında hiçbir faydası yok |
| Kullanıcıları `application.yml`'de in-memory tanımlamak (DB'siz) | `User` entity/repository'yi login akışından koparır — Spring Security'nin `UserDetailsService` + JPA entegrasyonunu öğrenme fırsatını kaybettirir; DB seed verisi hem gerçekçi hem öğretici |

## Consequences

- **Olumlu:** Auth akışı ciddi şekilde sadeleşiyor — register validasyonu,
  duplicate username/TC kontrolü, kayıt formu gibi projenin asıl hedefiyle
  (Spring Security öğrenmek) ilgisi olmayan kod yazılmıyor. `LoginRequest`
  tek bir alan setiyle (`tcNo`, `password`) net.
- **Olumsuz / trade-off:** Sistem gerçek bir kullanıcı yönetimi
  göstermiyor — yeni bir aday eklemek için DB seed dosyasını elle güncellemek
  gerekiyor. Bu, projenin "gerçekçi olmayan ama öğrenme amaçlı" doğasıyla
  bilinçli olarak kabul edildi.
- **İleride gözden geçirilecek durum:** İleride birden fazla aday ile test
  etmek gerekirse (örn. Excel import ile çoklu TC no senaryosu), admin
  panelinden kullanıcı ekleme (`POST /api/v1/admin/users`) eklenebilir — bu,
  "register" değil "admin'in kullanıcı yönetmesi" olacağından mevcut kararla
  çelişmez, ayrı bir ADR gerektirmez.
