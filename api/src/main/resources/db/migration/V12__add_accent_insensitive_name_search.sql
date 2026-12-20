-- Busca por trecho do nome de lojas e promotores, sem diferenciar maiúsculas nem acentos.
CREATE EXTENSION IF NOT EXISTS unaccent WITH SCHEMA public;
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;

-- Índices só aceitam funções IMMUTABLE, e unaccent é STABLE porque depende de um dicionário, aqui fixado.
-- Se as regras do dicionário mudarem, os índices abaixo precisam ser recriados (REINDEX).
CREATE FUNCTION search_text(value TEXT) RETURNS TEXT
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
    AS $$ SELECT public.unaccent('public.unaccent'::regdictionary, lower(value)) $$;

-- Trigramas: um índice comum não atende à busca por um trecho no meio do texto.
CREATE INDEX ix_stores_name_search ON stores USING gin (search_text(name) gin_trgm_ops);
CREATE INDEX ix_users_name_search ON users USING gin (search_text(name) gin_trgm_ops);
