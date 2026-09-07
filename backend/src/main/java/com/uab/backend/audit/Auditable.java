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
}
