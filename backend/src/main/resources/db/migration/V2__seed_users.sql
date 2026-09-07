-- V2: Sabit admin ve aday kullanıcısı (seed data) -- register ekranı olmadığı için veritabanına kendimiz ekliyoruz.

INSERT INTO users (id, tc_no,password_hash,first_name,last_name,role,active)
VALUES (gen_random_uuid(),'11111111111','$2a$10$533GiO8nUjI/Bn89NbQ7POhzWsSKNogUEorNZZugILdoqdJJf4yd6','Admin','Admin','ADMIN',true);
INSERT INTO users (id, tc_no,password_hash,first_name,last_name,role,active)
VALUES(gen_random_uuid(),'12345678901','$2a$10$LlAj5LyDVDhdSqT5S0vFPO2nxGLTlMmxiQLtwLr/d8ScK/k/wwEdW','Aday','Kullanıcı','CANDIDATE',true);