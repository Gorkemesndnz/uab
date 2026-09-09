package com.uab.backend.audit;

/**
 * Denetim kaydında "hangi kayıt" sorusunun insan tarafından okunabilir cevabı.
 *
 * Denetim ekranında tek başına UUID işe yaramıyor: yönetici "b1111111-..."
 * satırına bakıp hangi sınavın ya da hangi adayın kaydı olduğunu anlayamıyor.
 * Bu arayüzü uygulayan DTO'lar kendi kısa tanımını verir, AuditAspect de onu
 * detay alanına yazar.
 */
public interface Auditable {

    /** Örn. "KPSS 2026 (KPSS-2026-A)" veya "Ahmet Yılmaz (123******01) - KPSS 2026". */
    String auditLabel();

    /**
     * "Hangi alan neyden neye değişti" özeti; örn.
     * "Durum: Beklemede -> Basarili | Aciklama: degistirildi".
     *
     * Bu bilgiyi aspect kendisi çıkaramaz: @AfterReturning metot bittikten sonra
     * çalıştığı için kaydın eski hâli çoktan gitmiş olur. @Around'a geçmek de
     * çözmez -- aspect'in eline sadece metodun parametreleri (id ve request)
     * geçer, veritabanındaki eski değerler değil. Onları görebilmesi için
     * repository'leri tanıması ve her varlık tipini ayrı ayrı bilmesi gerekirdi,
     * ki bu da aspect'i genel olmaktan çıkarırdı. Bu yüzden karşılaştırmayı
     * varlığı zaten elinde tutan servis yapar ve sonucu buraya iliştirir.
     *
     * Değişiklik bilgisi taşımayan yanıtlarda (okuma uçları, alanı hiç
     * doldurulmamış yanıtlar) null döner; o zaman denetim kaydı eskisi gibi
     * sadece etiketten ibaret olur.
     */
    default String auditChanges() {
        return null;
    }
}
