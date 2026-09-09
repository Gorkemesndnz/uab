package com.uab.backend.audit;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Denetim kaydindaki "hangi alan neyden neye degisti" metninin kurallari.
 */
class FieldChangesTest {

    @Test
    void describe_listsOnlyChangedFields() {
        FieldChanges changes = FieldChanges.before()
                .field("Durum", "Beklemede")
                .field("Aday adi", "Ahmet Yilmaz");

        changes.after("Durum", "Basarili")
                .after("Aday adi", "Ahmet Yilmaz");

        assertThat(changes.describe()).isEqualTo("Durum: Beklemede -> Basarili");
    }

    @Test
    void describe_isEmpty_whenNothingChanged() {
        FieldChanges changes = FieldChanges.before()
                .field("Durum", "Beklemede")
                .field("Sinav tarihi", LocalDate.of(2026, 7, 15));

        changes.after("Durum", "Beklemede")
                .after("Sinav tarihi", LocalDate.of(2026, 7, 15));

        assertThat(changes.isEmpty()).isTrue();
        assertThat(changes.describe()).isEmpty();
    }

    @Test
    void describe_joinsMultipleChangesWithPipe() {
        FieldChanges changes = FieldChanges.before()
                .field("Durum", "Beklemede")
                .field("Aday adi", "Ahmet Yilmaz");

        changes.after("Durum", "Basarisiz")
                .after("Aday adi", "Ahmet Yilmaz Kaya");

        assertThat(changes.describe())
                .isEqualTo("Durum: Beklemede -> Basarisiz | Aday adi: Ahmet Yilmaz -> Ahmet Yilmaz Kaya");
    }

    /**
     * Birkac cumlelik aciklama metninin eski + yeni halini denetim satirina
     * basmak tabloyu okunamaz hale getirdigi icin sadece degistigi soyleniyor.
     */
    @Test
    void describe_doesNotInlineLongText() {
        String uzunMetin = "Adayin sinav evraklarinda eksik imza tespit edildigi icin sonuc " +
                "degerlendirmeye alinmistir ve komisyon karari beklenmektedir.";

        FieldChanges changes = FieldChanges.before().field("Aciklama", "Kisa not");
        changes.after("Aciklama", uzunMetin);

        assertThat(changes.describe()).isEqualTo("Aciklama: degistirildi");
        assertThat(changes.describe()).doesNotContain(uzunMetin);
    }

    @Test
    void describe_marksEmptyValuesReadably() {
        FieldChanges eklendi = FieldChanges.before().field("Aciklama", null);
        eklendi.after("Aciklama", "Belge teslim edildi");

        FieldChanges silindi = FieldChanges.before().field("Aciklama", "Belge teslim edildi");
        silindi.after("Aciklama", null);

        assertThat(eklendi.describe()).isEqualTo("Aciklama: (bos) -> Belge teslim edildi");
        assertThat(silindi.describe()).isEqualTo("Aciklama: Belge teslim edildi -> (bos)");
    }

    /** Bos metin girmekle alani hic doldurmamak denetim acisindan ayni sey. */
    @Test
    void describe_treatsBlankAsNull() {
        FieldChanges changes = FieldChanges.before().field("Aciklama", null);
        changes.after("Aciklama", "   ");

        assertThat(changes.isEmpty()).isTrue();
    }

    @Test
    void snapshot_writesCurrentValuesWithoutComparison() {
        String detail = FieldChanges.before()
                .snapshot("Sinav adi", "KPSS 2026")
                .snapshot("Durum", "Aktif")
                .describe();

        assertThat(detail).isEqualTo("Sinav adi: KPSS 2026 | Durum: Aktif");
    }
}
