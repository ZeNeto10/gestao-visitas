-- Horário e autor do cancelamento e da não realização. Horário sem autor: cancelamento automático. Os dois nulos em uma
-- visita cancelada ou não realizada: ela é anterior a esta migração.
ALTER TABLE visits ADD COLUMN dismissed_at TIMESTAMPTZ;
ALTER TABLE visits ADD COLUMN dismissed_by_id UUID;
ALTER TABLE visits ADD CONSTRAINT fk_visits_dismissed_by FOREIGN KEY (dismissed_by_id) REFERENCES users (id);
ALTER TABLE visits ADD CONSTRAINT ck_visits_dismissal
    CHECK ((dismissed_at IS NULL OR status IN ('CANCELED', 'MISSED'))
        AND (dismissed_by_id IS NULL OR dismissed_at IS NOT NULL));
