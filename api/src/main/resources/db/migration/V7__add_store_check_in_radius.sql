-- Raio de check-in próprio da loja, em metros; nulo usa o padrão da aplicação (app.check-in.default-radius-meters).
ALTER TABLE stores ADD COLUMN check_in_radius_meters INTEGER;
ALTER TABLE stores ADD CONSTRAINT ck_stores_check_in_radius CHECK (check_in_radius_meters BETWEEN 50 AND 1000);
