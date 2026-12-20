-- Lojas visitadas pelos promotores.
-- latitude/longitude: graus decimais (WGS 84), usados no cálculo de distância do check-in.
-- active: lojas nunca são excluídas fisicamente, apenas desativadas.
CREATE TABLE stores (
    id         UUID             NOT NULL,
    name       VARCHAR(120)     NOT NULL,
    address    VARCHAR(200)     NOT NULL,
    city       VARCHAR(100)     NOT NULL,
    state      VARCHAR(2)       NOT NULL,
    region     VARCHAR(60)      NOT NULL,
    latitude   DOUBLE PRECISION NOT NULL,
    longitude  DOUBLE PRECISION NOT NULL,
    active     BOOLEAN          NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ      NOT NULL,

    CONSTRAINT pk_stores PRIMARY KEY (id),
    CONSTRAINT ck_stores_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_stores_longitude CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT ck_stores_state CHECK (state IN (
        'AC', 'AL', 'AP', 'AM', 'BA', 'CE', 'DF', 'ES', 'GO',
        'MA', 'MT', 'MS', 'MG', 'PA', 'PB', 'PR', 'PE', 'PI',
        'RJ', 'RN', 'RS', 'RO', 'RR', 'SC', 'SP', 'SE', 'TO'
    ))
);
