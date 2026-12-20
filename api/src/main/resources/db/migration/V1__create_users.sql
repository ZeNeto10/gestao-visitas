-- Usuários da plataforma (ADMIN, SUPERVISOR, PROMOTER).
-- id: UUID v7 gerado pela aplicação (Hibernate @UuidGenerator), sem default no banco.
-- email: sempre normalizado (trim + lowercase) pelo domínio; o CHECK garante a invariante e
--        a constraint única serve de índice para a busca do login (WHERE email = ?).
CREATE TABLE users (
    id            UUID         NOT NULL,
    name          VARCHAR(120) NOT NULL,
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL,

    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_email_lowercase CHECK (email = LOWER(email)),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'SUPERVISOR', 'PROMOTER'))
);
