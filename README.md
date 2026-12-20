# Gestão de Visitas

API REST para agendar visitas de promotores a lojas e acompanhar a execução, com check-in geolocalizado, checklist e check-out.

> Em desenvolvimento. O planejamento está em [docs/BACKLOG.md](docs/BACKLOG.md) e as decisões de arquitetura em [docs/adr/](docs/adr/).

## Como rodar em desenvolvimento

Pré-requisitos: Java 25 e Docker.

```bash
# 1. Variáveis do banco local
cp .env.example .env

# 2. PostgreSQL
docker compose up -d

# 3. API, com o perfil dev
cd api
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

- Saúde da aplicação: <http://localhost:8080/actuator/health>
- Swagger: <http://localhost:8080/swagger-ui.html>

Se mudar `DB_PORT` ou as credenciais no `.env`, exporte também `DB_PORT`, `DB_USERNAME` e `DB_PASSWORD` no terminal da API: ela não lê o `.env`.

### Perfis

**Não há perfil padrão.** Sem um perfil ativo, a aplicação falha na inicialização, para nunca subir por engano com configuração de desenvolvimento.

| Perfil | Uso | Configuração |
|---|---|---|
| `dev` | Máquina local | Banco do `docker-compose.yml` e Swagger habilitado |
| `test` | Testes automatizados | Banco via Testcontainers |
| `prod` | Produção | `DB_URL`, `DB_USERNAME` e `DB_PASSWORD` obrigatórias; Swagger desabilitado |

Ao executar o jar, informe o perfil com `SPRING_PROFILES_ACTIVE`.

## Testes

Em `api/`:

```bash
./mvnw test     # unitários
./mvnw verify   # unitários, integração (exige Docker) e cobertura
```

## Ideias futuras

- Refresh token e revogação de JWT.
- Perfil `demo` para o deploy do portfólio, com Swagger liberado e dados fictícios.
