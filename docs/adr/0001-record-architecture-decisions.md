# ADR-0001: Mimari Kararları ADR Olarak Kaydetme

**Status:** Accepted
**Date:** 2026-08-26
**Faz:** Faz 0 (öncesi — süreç kararı)

## Context

Proje, öğrenme amaçlı bir Spring Boot + React uygulaması. Her fazda birden fazla
mimari karar alınıyor (auth stratejisi, entity tasarımı, loglama yaklaşımı vb.).
Bu kararların "neden" kısmı zamanla unutulabilir, özellikle öğrenme sürecinde
"acaba neden böyle yapmıştık" sorusu tekrar tekrar gündeme gelecektir.

## Decision

Her önemli mimari kararı, Michael Nygard'ın popülerleştirdiği ADR (Architecture
Decision Record) formatında `docs/adr/NNNN-kisa-baslik.md` şeklinde kaydediyoruz.
Format: Context / Decision / Alternatives Considered / Consequences
(bkz. `docs/adr/template.md`). Numaralandırma sıralı ve kalıcıdır — bir karar
değişse bile eski ADR silinmez, `Superseded by ADR-YYYY` olarak işaretlenip yeni
bir ADR açılır.

`docs/00-ARCHITECTURE.md` ve diğer `docs/0X-*.md` dosyaları **"ne" ve "nasıl"**
sorusuna (güncel tasarım), ADR'ler ise **"neden" ve "hangi alternatiflere karşı"**
sorusuna cevap verir. İkisi birbirini tekrar etmez — tasarım dosyaları güncel
durumu yansıtır, ADR'ler kararın tarihini ve gerekçesini donmuş halde saklar.

## Alternatives Considered

| Alternatif | Neden seçilmedi |
|---|---|
| Kararları sadece `docs/0X-*.md` içine gerekçeyle yazmak | Zamanla tasarım dokümanı güncellenince "neden" kısmı kaybolur/üzerine yazılır; ADR'nin kalıcılık garantisi yok |
| Kararları hiç dokümante etmemek, sadece kod/commit mesajı | Öğrenme projesinde geriye dönük "neden" sorgusu çok değerli; commit mesajları bu amaca yetersiz kalır |
| Confluence/Notion gibi harici araç | Proje tamamen dosya tabanlı ve repo içi kalmalı; harici araç ekstra bağımlılık |

## Consequences

- **Olumlu:** Her kararın gerekçesi kalıcı ve aranabilir; yeni biri (veya
  gelecekteki biz) projeye baktığında "neden JWT, neden AOP" gibi soruların
  cevabı hazır.
- **Olumsuz / trade-off:** Her karar için ekstra bir dosya yazma disiplini
  gerektirir — küçük kararlar için gereksiz bürokrasi riski var; bu yüzden
  sadece **önemli/tartışmalı** kararlar ADR'ye dökülecek, triviyal seçimler
  (örn. değişken adı) ADR'ye girmeyecek.
