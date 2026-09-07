# Architecture Decision Records (ADR)

Bu klasör, projede alınan önemli mimari kararları ve gerekçelerini kalıcı
şekilde saklar. Format ve kullanım prensibi için bkz.
[ADR-0001](0001-record-architecture-decisions.md).

Yeni bir ADR eklerken [template.md](template.md) dosyasını kopyalayıp bir
sonraki sıra numarasıyla adlandırın (`00NN-kisa-baslik.md`).

## İndeks

| No | Başlık | Faz | Status |
|---|---|---|---|
| [0001](0001-record-architecture-decisions.md) | Mimari Kararları ADR Olarak Kaydetme | Faz 0 öncesi | Accepted |
| [0002](0002-layered-package-structure.md) | Katman Bazlı Paket Yapısı | Faz 0 | Accepted |
| [0003](0003-single-user-entity-with-role.md) | Tek User Entity, Role Enum ile Rol Ayrımı | Faz 1 | Accepted |
| [0004](0004-tc-no-soft-link-candidate-matching.md) | TC No ile Soft-Link Aday Eşleştirmesi | Faz 1 | Accepted |
| [0005](0005-jwt-stateless-authentication.md) | Stateless JWT Authentication | Faz 3 | Accepted |
| [0006](0006-global-exception-handler.md) | Merkezi Exception Handling | Faz 2 | Accepted |
| [0007](0007-dual-logging-file-and-db-audit.md) | İkili Loglama — Dosya + DB Audit | Faz 2 / Faz 4 | Accepted |
| [0008](0008-aop-vs-event-for-audit-triggering.md) | Audit Tetikleme — AOP vs Event | Faz 4 | Accepted |
| [0009](0009-excel-row-level-error-handling.md) | Excel Import — Satır Bazlı Hata Yönetimi | Faz 7 | Accepted |
| [0010](0010-behavior-focused-edge-case-testing.md) | Katman Testleri + Ayrı Edge-Case Paketi | Faz 8 | Accepted |
| [0011](0011-tc-no-only-login-no-registration.md) | Sadece TC No + Şifre ile Login, Kayıt Yok | Faz 1 / Faz 3 | Accepted |
