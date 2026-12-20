-- Índices da listagem de lojas: todo acesso filtra por active e, por padrão, ordena por nome.
-- LOWER(...) corresponde à busca por cidade e região sem diferenciar maiúsculas.
CREATE INDEX ix_stores_active_name ON stores (active, name);
CREATE INDEX ix_stores_city_active_name ON stores (LOWER(city), active, name);
CREATE INDEX ix_stores_region_active_name ON stores (LOWER(region), active, name);
