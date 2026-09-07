package com.uab.backend.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Bir servis metoduna eklendiğinde, o metot başarıyla tamamlandığında
 * otomatik olarak audit_logs tablosuna kayıt düşülmesini sağlar.
 * Kullanım: @Audited(action = "CREATE", entityType = "Exam")
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Audited {

    String action();

    String entityType();
}
