-- V1: İlk sema — users, exams, exam_results, audit_logs tabloları

CREATE TABLE users (
                       id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                       tc_no           VARCHAR(11) NOT NULL UNIQUE,
                       password_hash   VARCHAR(255) NOT NULL,
                       first_name      VARCHAR(100) NOT NULL,
                       last_name       VARCHAR(100) NOT NULL,
                       role            VARCHAR(20) NOT NULL,
                       active          BOOLEAN NOT NULL DEFAULT TRUE,
                       created_at      TIMESTAMP NOT NULL DEFAULT now(),
                       updated_at      TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE exams (
                       id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                       exam_name       VARCHAR(255) NOT NULL,
                       exam_code       VARCHAR(50) NOT NULL UNIQUE,
                       exam_date       DATE NOT NULL,
                       status          VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
                       created_at      TIMESTAMP NOT NULL DEFAULT now(),
                       updated_at      TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE exam_results (
                              id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                              exam_id                 UUID NOT NULL REFERENCES exams(id),
                              candidate_tc_no         VARCHAR(11) NOT NULL,
                              candidate_full_name     VARCHAR(200) NOT NULL,
                              status                  VARCHAR(20) NOT NULL DEFAULT 'PENDING',
                              explanation             TEXT,
                              created_at              TIMESTAMP NOT NULL DEFAULT now(),
                              updated_at              TIMESTAMP NOT NULL DEFAULT now(),
                              created_by_admin_id     UUID NOT NULL,
                              CONSTRAINT uq_exam_candidate UNIQUE (exam_id, candidate_tc_no)
);

CREATE TABLE audit_logs (
                            id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                            actor_user_id   UUID NOT NULL,
                            actor_username  VARCHAR(100) NOT NULL,
                            action          VARCHAR(30) NOT NULL,
                            entity_type     VARCHAR(50) NOT NULL,
                            entity_id       VARCHAR(100),
                            detail          TEXT,
                            occurred_at     TIMESTAMP NOT NULL,
                            ip_address      VARCHAR(45)
);