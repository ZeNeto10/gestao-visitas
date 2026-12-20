-- Listagem de promotores: filtra por perfil e situação e ordena por nome, com o id no desempate.
CREATE INDEX ix_users_role_active_name_id ON users (role, active, name, id);
