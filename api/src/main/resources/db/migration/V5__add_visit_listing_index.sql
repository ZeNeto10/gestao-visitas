-- Listagem de visitas sem filtro ou só por período, na ordenação padrão (data mais distante primeiro, id no desempate).
CREATE INDEX ix_visits_date_id ON visits (scheduled_date DESC, id);
