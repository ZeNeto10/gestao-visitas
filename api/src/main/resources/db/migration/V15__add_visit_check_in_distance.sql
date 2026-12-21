-- Distância calculada e raio aplicado no momento do check-in, para auditoria: a loja pode mudar de lugar ou de raio
-- depois. Nulos antes do check-in e nas visitas iniciadas antes desta migração, que não os registravam.
ALTER TABLE visits ADD COLUMN check_in_distance_meters DOUBLE PRECISION;
ALTER TABLE visits ADD COLUMN check_in_radius_meters INTEGER;

ALTER TABLE visits ADD CONSTRAINT ck_visits_check_in_distance CHECK (
    (check_in_distance_meters IS NULL) = (check_in_radius_meters IS NULL)
    AND check_in_distance_meters >= 0
    AND check_in_radius_meters > 0);
