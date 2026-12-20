-- Encerramento pelo supervisor de uma visita cujo check-out foi esquecido. Fica separado de check_out_at, que
-- continua nulo: o horário do encerramento não indica quanto a visita durou.
ALTER TABLE visits ADD COLUMN closed_at TIMESTAMPTZ;
ALTER TABLE visits ADD COLUMN closed_by_id UUID;
ALTER TABLE visits ADD CONSTRAINT fk_visits_closed_by FOREIGN KEY (closed_by_id) REFERENCES users (id);
ALTER TABLE visits ADD CONSTRAINT ck_visits_closure
    CHECK ((closed_at IS NULL) = (closed_by_id IS NULL) AND (closed_at IS NULL OR check_out_at IS NULL));
