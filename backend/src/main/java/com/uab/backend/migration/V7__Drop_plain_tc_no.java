package com.uab.backend.migration;

import com.uab.backend.crypto.TcNoProtector;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * V7: Acik TC sutunlarini kaldirir.
 *
 * V6 hash ve sifreli sutunlari eklemis ama eski acik sutunlari bilincli
 * olarak birakmisti: donusum dogrulanmadan veriyi silmek geri donusu
 * olmayan bir risk. Bu adim donusumu tamamlayip acik kopyalari siler.
 *
 * Bu adim olmadan koruma yarim kalirdi: sifreli sutunu eklemis ama acik
 * TC'yi yan sutunda tutuyor olurduk. Veritabani sizsaydi saldirgan zaten
 * acik sutunu okurdu, sifrelemenin bir anlami kalmazdi.
 *
 * NEDEN SQL DEGIL DE JAVA MIGRATION:
 * Acik sutunu silmeden once her satirin hash ve sifreli karsiligi yazilmis
 * olmali. Bu donusum HMAC/AES anahtarlarini gerektiriyor, anahtarlar da
 * uygulamanin yapilandirmasinda -- SQL icinden erisilemez. Donusumu
 * uygulama acilisina (TcNoBackfillRunner) birakmak ise sirayi bozardi:
 * Flyway migration'lari ApplicationRunner'lardan ONCE calisir, yani V7 SQL
 * olsaydi henuz donusmemis satirlarin acik TC'sini silerdi.
 *
 * Bu yuzden donusum ve silme burada, tek ve dogru siralanmis adimda yapiliyor.
 *
 * TcNoProtector disaridan veriliyor: Flyway migration nesnesini normalde
 * kendi uretir ve o durumda anahtarlar elimize gecmezdi. FlywayCryptoConfig
 * bu sinifi Spring'in kurdugu TcNoProtector ile olusturup Flyway'e veriyor,
 * boylece anahtarlar testte de uretimde de ayni yerden okunuyor.
 */
public class V7__Drop_plain_tc_no extends BaseJavaMigration {

    /** Cok satirli tablolarda tek seferde is yapmamak icin parca boyutu. */
    private static final int BATCH_SIZE = 500;

    private final TcNoProtector tcNoProtector;

    public V7__Drop_plain_tc_no(TcNoProtector tcNoProtector) {
        this.tcNoProtector = tcNoProtector;
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();

        // Once kalan donusumleri tamamla, sonra acik sutunlari dusur.
        backfill(connection, "users", "tc_no", "tc_hash", "tc_cipher");
        backfill(connection, "exam_results",
                "candidate_tc_no", "candidate_tc_hash", "candidate_tc_cipher");

        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE users DROP COLUMN tc_no");
            statement.execute("ALTER TABLE exam_results DROP COLUMN candidate_tc_no");
        }
    }

    /**
     * Acik TC'si olup hash'i olmayan satirlari donusturur.
     *
     * Zaten donusmus satirlara dokunmuyoruz: TcNoBackfillRunner daha once
     * calismis olabilir. Burada yalnizca eksik kalanlar tamamlaniyor.
     */
    private void backfill(Connection connection, String table,
                          String plainColumn, String hashColumn, String cipherColumn)
            throws Exception {

        String selectSql = "SELECT id, " + plainColumn + " FROM " + table
                + " WHERE " + plainColumn + " IS NOT NULL AND " + hashColumn + " IS NULL";

        String updateSql = "UPDATE " + table + " SET " + hashColumn + " = ?, " + cipherColumn + " = ? "
                + "WHERE id = ?";

        List<Object[]> pending = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(selectSql)) {
            while (rows.next()) {
                pending.add(new Object[]{rows.getObject(1), rows.getString(2)});
            }
        }

        if (pending.isEmpty()) {
            return;
        }

        try (PreparedStatement update = connection.prepareStatement(updateSql)) {
            int inBatch = 0;
            for (Object[] row : pending) {
                String plainTcNo = (String) row[1];
                update.setString(1, tcNoProtector.searchHash(plainTcNo));
                update.setString(2, tcNoProtector.encrypt(plainTcNo));
                update.setObject(3, row[0]);
                update.addBatch();

                if (++inBatch % BATCH_SIZE == 0) {
                    update.executeBatch();
                }
            }
            update.executeBatch();
        }
    }
}
