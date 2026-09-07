-- V4: Demo veri -- geliştirme/deneme sırasında ekranların dolu görünmesi için
-- örnek sınavlar ve seed aday kullanıcısına (TC 12345678901) ait sonuçlar.
--
-- Not: Bu veri gerçek bir kayıt değil, arayüzü denemek içindir. Üretime
-- çıkılacaksa bu migration silinmemeli (Flyway checksum'ı bozulur), bunun
-- yerine verileri temizleyen yeni bir migration (V5) yazılmalıdır.

INSERT INTO exams (id, exam_name, exam_code, exam_date, status) VALUES
  ('a1111111-1111-4111-8111-111111111111', 'Yurt İçi Eşya Taşımacılığı (K1) Yetki Belgesi Sınavı', 'K1-2026-01', DATE '2026-03-14', 'ACTIVE'),
  ('a2222222-2222-4222-8222-222222222222', 'Uluslararası Eşya Taşımacılığı (C2) Yetki Belgesi Sınavı', 'C2-2026-01', DATE '2026-05-09', 'ACTIVE'),
  ('a3333333-3333-4333-8333-333333333333', 'Tehlikeli Madde Güvenlik Danışmanlığı (TMGD) Sınavı', 'TMGD-2026-02', DATE '2026-06-27', 'ACTIVE'),
  ('a4444444-4444-4444-8444-444444444444', 'Üst Düzey Yönetici (ÜDY) Mesleki Yeterlilik Sınavı', 'UDY-2026-03', DATE '2026-08-22', 'PASSIVE');

-- Aday sonuçları: created_by_admin_id, seed admin kullanıcısının id'sinden okunur.
INSERT INTO exam_results (id, exam_id, candidate_tc_no, candidate_full_name, status, explanation, created_by_admin_id)
SELECT
    r.id, r.exam_id, r.candidate_tc_no, r.candidate_full_name, r.status, r.explanation,
    (SELECT id FROM users WHERE tc_no = '11111111111')
FROM (VALUES
    ('b1111111-1111-4111-8111-111111111111'::uuid, 'a1111111-1111-4111-8111-111111111111'::uuid,
     '12345678901', 'Aday Kullanıcı', 'APPROVED',
     'Sınavda 100 üzerinden 82 puan alarak başarılı oldunuz. Belgeniz 30 gün içinde düzenlenecektir.'),

    ('b2222222-2222-4222-8222-222222222222'::uuid, 'a2222222-2222-4222-8222-222222222222'::uuid,
     '12345678901', 'Aday Kullanıcı', 'REJECTED',
     'Sınavda 100 üzerinden 54 puan aldınız. Başarı için gereken taban puan 60''tır. Bir sonraki dönem tekrar başvurabilirsiniz.'),

    ('b3333333-3333-4333-8333-333333333333'::uuid, 'a3333333-3333-4333-8333-333333333333'::uuid,
     '12345678901', 'Aday Kullanıcı', 'PENDING',
     'Sınav evrakınız değerlendirme aşamasındadır. Sonuçlar en geç 15 iş günü içinde açıklanacaktır.'),

    ('b4444444-4444-4444-8444-444444444444'::uuid, 'a4444444-4444-4444-8444-444444444444'::uuid,
     '12345678901', 'Aday Kullanıcı', 'APPROVED', NULL)
) AS r(id, exam_id, candidate_tc_no, candidate_full_name, status, explanation);
