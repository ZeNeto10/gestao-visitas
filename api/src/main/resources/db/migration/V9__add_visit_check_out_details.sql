-- Localização do check-out: opcional, só para auditoria.
ALTER TABLE visits ADD COLUMN check_out_latitude DOUBLE PRECISION;
ALTER TABLE visits ADD COLUMN check_out_longitude DOUBLE PRECISION;
ALTER TABLE visits ADD COLUMN check_out_accuracy_meters DOUBLE PRECISION;

-- Itens do checklist não marcados no encerramento; nulo enquanto a visita não for concluída.
-- A marcação é calculada pelo banco a partir da quantidade, para as duas nunca divergirem.
ALTER TABLE visits ADD COLUMN pending_items_count INTEGER;
ALTER TABLE visits ADD COLUMN completed_with_pending_items BOOLEAN
    GENERATED ALWAYS AS (pending_items_count > 0) STORED;
