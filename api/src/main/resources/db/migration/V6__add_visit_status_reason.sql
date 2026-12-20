-- Motivo da situação atual: obrigatório no cancelamento, opcional na visita não realizada.
ALTER TABLE visits ADD COLUMN status_reason VARCHAR(200);
ALTER TABLE visits ADD CONSTRAINT ck_visits_canceled_reason
    CHECK (status <> 'CANCELED' OR status_reason IS NOT NULL);
