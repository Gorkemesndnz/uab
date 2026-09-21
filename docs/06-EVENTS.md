# Application Event'ler

Denetim kaydı iki ayrı yoldan tetikleniyor. Hangisinin nerede kullanıldığı ve
neden, [ADR-0008](adr/0008-aop-vs-event-for-audit-triggering.md)'de:

| Yol | Nerede | Neden |
|---|---|---|
| **AOP** — `@Audited` + `AuditAspect` | Sınav/sonuç CRUD, Excel yükleme, TC açma | Servisin kendi çağırdığı, tekdüze kaydedilen işlemler |
| **Event** — `AuthAuditEventListener` | Giriş başarılı / başarısız | Olayı Spring Security üretiyor; servis katmanı bu anı hiç görmüyor |

## 1. Dinlenen Event'ler

Projede **kendi event sınıfımız yok**; dinlenenler Spring Security'nin
ürettikleri:

```java
@Component
public class AuthAuditEventListener {

    @EventListener
    public void onSuccess(AuthenticationSuccessEvent event) { /* LOGIN_SUCCESS */ }

    @EventListener
    public void onFailure(AbstractAuthenticationFailureEvent event) { /* LOGIN_FAILURE */ }

    // Cikis, Spring Security'nin urettigi bir olay degil; AuthController
    // dogrudan cagiriyor.
    public void recordLogout(String tcNo) { /* LOGOUT */ }
}
```

**Neden `ExamResultCreatedEvent` gibi kendi event'lerimiz yok?** Planda vardı.
Yazılmadı, çünkü her birinin tek bir dinleyicisi olacaktı: denetim kaydı. Tek
yayıncı ve tek dinleyici arasına event katmanı koymak, doğrudan bir metot
çağrısını iki dosyaya bölmekten başka bir şey yapmıyordu — üstelik "bu event'i
kim dinliyor" sorusu artık aramayı gerektiriyordu. Aynı iş `@Audited`
annotation'ıyla, servis metodunun tepesinde görünür biçimde yapılıyor.

Event mekanizması, gerçekten ihtiyaç olduğu yerde duruyor: giriş denemesi
servis katmanından geçmiyor, `AuthenticationManager`'ın içinde sonuçlanıyor.
Oraya AOP ile tutunacak bir metodumuz yok; Spring Security'nin yayınladığı
olayı dinlemek tek yol.

## 2. Senkron mu, Asenkron mu?

**Senkron** (`@EventListener`). Denetim kaydı işlemin bir parçası olarak
yazılmalı; `@Async` ile ayrılsaydı uygulama o anda kapandığında veya listener
hata aldığında kayıt sessizce kaybolurdu — denetim kaydının varlık sebebi tam
da kaybolmaması.

Başarısız giriş için bu ayrıca önemli: kayıt, isteği yavaşlatma pahasına da
olsa atılmadan yanıt dönmemeli. Saldırı anında en çok ihtiyaç duyulan satırlar
bunlar.
