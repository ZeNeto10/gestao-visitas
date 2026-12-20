-- Cidade e região passam a ser comparadas por inteiro sem diferenciar maiúsculas nem acentos, com a função da V12.
CREATE INDEX ix_stores_city_search ON stores (search_text(city), active, name);
CREATE INDEX ix_stores_region_search ON stores (search_text(region), active, name);

-- Os índices da V3, por LOWER(...), deixam de atender aos filtros
DROP INDEX ix_stores_city_active_name;
DROP INDEX ix_stores_region_active_name;
