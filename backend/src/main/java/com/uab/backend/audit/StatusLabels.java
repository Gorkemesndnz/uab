package com.uab.backend.audit;

import com.uab.backend.entity.ExamStatus;
import com.uab.backend.entity.ResultStatus;

/**
 * Denetim kaydinda durum degerlerinin Turkce karsiligi.
 *
 * Yonetici "PENDING -> APPROVED" satirini okuyup ne oldugunu cikarmak zorunda
 * kalmasin diye; ekranin geri kalani da zaten Turkce.
 */
public final class StatusLabels {

    private StatusLabels() {
    }

    public static String of(ExamStatus status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case ACTIVE -> "Aktif";
            case PASSIVE -> "Pasif";
        };
    }

    public static String of(ResultStatus status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case PENDING -> "Beklemede";
            case APPROVED -> "Basarili";
            case REJECTED -> "Basarisiz";
        };
    }
}
