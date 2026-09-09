package com.uab.backend.audit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * "Hangi alan neyden neye degisti" listesi.
 *
 * Servis kayda dokunmadan once alanlarin eski halini buraya birakir, kaydettikten
 * sonra yenisini soyler; sadece gercekten degisenler denetim kaydina yazilir.
 * Ayni degerin tekrar gonderilmesi (formda hicbir seye dokunmadan Kaydet) denetim
 * ekranini bos "guncelleme" satirlariyla doldurmasin diye.
 *
 * Kullanim:
 *   FieldChanges changes = FieldChanges.before()
 *           .field("Durum", StatusLabels.of(exam.getStatus()))
 *           .field("Sinav adi", exam.getExamName());
 *   ... kayit degistirilir ve kaydedilir ...
 *   changes.after("Durum", StatusLabels.of(saved.getStatus()))
 *          .after("Sinav adi", saved.getExamName());
 */
public final class FieldChanges {

    /**
     * Bu uzunlugun ustundeki metinler denetim satirina tam yazilmaz.
     * Denetim tablosundaki "Aciklama" sutunu satir basina tek satirlik yer
     * ayiriyor; oraya birkac cumlelik bir aciklama metnini eski+yeni haliyle
     * basmak butun tabloyu okunamaz hale getirir. Sinav adi / aday adi gibi
     * kisa alanlar bu esigin altinda kaldigi icin tam degerleriyle gorunur.
     */
    private static final int MAX_INLINE_LENGTH = 60;

    /** Alan adi -> eski deger. Ekleme sirasi korunur ki detay metni her zaman ayni sirada olsun. */
    private final Map<String, String> oldValues = new LinkedHashMap<>();
    private final List<String> descriptions = new ArrayList<>();

    private FieldChanges() {
    }

    public static FieldChanges before() {
        return new FieldChanges();
    }

    /** Degisiklikten onceki degeri kaydeder. */
    public FieldChanges field(String label, Object value) {
        oldValues.put(label, asText(value));
        return this;
    }

    /**
     * Degisiklikten sonraki degeri karsilastirir; farkliysa listeye eklenir.
     * before() asamasinda kaydedilmemis bir alan icin cagrilirsa yok sayilir --
     * boyle bir cagri zaten kod hatasidir, ama denetim kaydi ugruna islem
     * patlatmanin alemi yok.
     */
    public FieldChanges after(String label, Object value) {
        if (!oldValues.containsKey(label)) {
            return this;
        }
        String oldText = oldValues.get(label);
        String newText = asText(value);
        if (Objects.equals(oldText, newText)) {
            return this;
        }
        descriptions.add(label + ": " + describe(oldText, newText));
        return this;
    }

    /** CREATE/DELETE icin: karsilastirma olmadan alanin son halini yazar. */
    public FieldChanges snapshot(String label, Object value) {
        String text = asText(value);
        descriptions.add(label + ": " + (isLong(text) ? "(uzun metin)" : text));
        return this;
    }

    public boolean isEmpty() {
        return descriptions.isEmpty();
    }

    /** "Durum: Beklemede -> Basarili | Aciklama: degistirildi" */
    public String describe() {
        return String.join(" | ", descriptions);
    }

    /**
     * Kisa degerler "eskisi -> yenisi" seklinde tam gosterilir. Uzun metinlerde
     * ise iki tarafi da basmak yerine sadece ne oldugu soylenir; denetim kaydinin
     * isi "kim neyi degistirdi" sorusunu cevaplamak, metnin kendisini arsivlemek degil.
     */
    private String describe(String oldText, String newText) {
        if (oldText == null) {
            return isLong(newText) ? "eklendi" : "(bos) -> " + newText;
        }
        if (newText == null) {
            return isLong(oldText) ? "silindi" : oldText + " -> (bos)";
        }
        if (isLong(oldText) || isLong(newText)) {
            return "degistirildi";
        }
        return oldText + " -> " + newText;
    }

    private boolean isLong(String text) {
        return text != null && text.length() > MAX_INLINE_LENGTH;
    }

    /** Bos metin ile hic deger girilmemis olmasi denetim acisindan ayni sey. */
    private static String asText(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }
}
