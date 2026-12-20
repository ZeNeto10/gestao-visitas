-- Precisão do GPS informada pelo aparelho, em metros. Só para auditoria: não entra na regra do raio.
ALTER TABLE visits ADD COLUMN check_in_accuracy_meters DOUBLE PRECISION;

-- No máximo uma visita em andamento por promotor, mesmo com check-ins simultâneos.
CREATE UNIQUE INDEX uk_visits_promoter_in_progress ON visits (promoter_id) WHERE status = 'IN_PROGRESS';
