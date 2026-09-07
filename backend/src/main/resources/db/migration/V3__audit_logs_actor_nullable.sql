-- V3: audit_logs.actor_user_id nullable yapıldı.
-- Sebep: LOGIN_FAILURE gibi olaylarda deneme yapan kişinin gerçek user id'si
-- bilinemeyebilir (yanlış TC no ile giriş denemesi, sistemde hiç kayıtlı olmayan
-- bir TC no gibi) -- bu durumda sadece actor_username (denenen TC no) ile
-- audit kaydı düşülür, actor_user_id NULL kalır.

ALTER TABLE audit_logs ALTER COLUMN actor_user_id DROP NOT NULL;
