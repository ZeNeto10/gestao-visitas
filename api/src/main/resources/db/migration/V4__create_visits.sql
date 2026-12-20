-- Visitas agendadas e seu checklist (agregado Visit).
-- scheduled_date: data local da operação (America/Sao_Paulo por padrão), sem hora.
-- version: optimistic locking.
CREATE TABLE visits (
    id                 UUID        NOT NULL,
    store_id           UUID        NOT NULL,
    promoter_id        UUID        NOT NULL,
    supervisor_id      UUID        NOT NULL,
    scheduled_date     DATE        NOT NULL,
    status             VARCHAR(20) NOT NULL,
    notes              VARCHAR(1000),
    check_in_at        TIMESTAMPTZ,
    check_in_latitude  DOUBLE PRECISION,
    check_in_longitude DOUBLE PRECISION,
    check_out_at       TIMESTAMPTZ,
    version            BIGINT      NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL,

    CONSTRAINT pk_visits PRIMARY KEY (id),
    CONSTRAINT fk_visits_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_visits_promoter FOREIGN KEY (promoter_id) REFERENCES users (id),
    CONSTRAINT fk_visits_supervisor FOREIGN KEY (supervisor_id) REFERENCES users (id),
    CONSTRAINT ck_visits_status CHECK (status IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'MISSED', 'CANCELED'))
);

CREATE INDEX ix_visits_promoter_date ON visits (promoter_id, scheduled_date);
CREATE INDEX ix_visits_store_status ON visits (store_id, status);

-- Uma visita por promotor, loja e dia. CANCELED e MISSED não contam, para permitir reagendar no mesmo dia.
CREATE UNIQUE INDEX uk_visits_promoter_store_date ON visits (promoter_id, store_id, scheduled_date)
    WHERE status IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED');

CREATE TABLE checklist_items (
    id          UUID         NOT NULL,
    visit_id    UUID         NOT NULL,
    position    INTEGER      NOT NULL,
    description VARCHAR(200) NOT NULL,
    done        BOOLEAN      NOT NULL DEFAULT FALSE,

    CONSTRAINT pk_checklist_items PRIMARY KEY (id),
    CONSTRAINT fk_checklist_items_visit FOREIGN KEY (visit_id) REFERENCES visits (id)
);

CREATE INDEX ix_checklist_items_visit_position ON checklist_items (visit_id, position);
