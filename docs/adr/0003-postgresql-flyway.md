# ADR 0003 — PostgreSQL 16 com migrações versionadas via Flyway

- **Status:** Aceito
- **Data:** 2026-12-09

## Contexto

O domínio é relacional e transacional: visitas referenciam lojas e usuários, o checklist pertence à visita e há invariantes de concorrência (um promotor com no máximo uma visita `IN_PROGRESS`; optimistic locking em `Visit`). As consultas mais frequentes filtram por promotor e data e por loja e status, com paginação. Timestamps (`checkInAt`, `checkOutAt`, `createdAt`) precisam ser comparáveis independentemente de onde a API roda, e o schema precisa evoluir de forma reprodutível em dev, CI e produção.

## Decisão

**Banco:** PostgreSQL 16, com a imagem fixada em `postgres:16.16-alpine` tanto no `docker-compose.yml` quanto nos testes (Testcontainers).

- **UTC de ponta a ponta:** a aplicação usa `Instant`, o Hibernate usa `hibernate.jdbc.time_zone=UTC` e o container sobe com `TZ=UTC`/`PGTZ=UTC` (o `initdb` grava `timezone = UTC`). Datas de negócio sem hora (`scheduledDate`) usam `LocalDate`, interpretada no `ZoneId` configurável da operação (padrão `America/Sao_Paulo`).
- **Índices compostos para as consultas frequentes**, criados na própria migração da tabela: `(promoter_id, scheduled_date)` e `(store_id, status)` em `visits` (S3.1), além do índice único em `users.email` (S1.1).

**Schema:** gerenciado exclusivamente pelo **Flyway** (12.11.0, versão gerenciada pelo Spring Boot 4.2, com `flyway-database-postgresql`).

- Migrações versionadas em `api/src/main/resources/db/migration` (`V{n}__descricao.sql`), em SQL nativo do PostgreSQL.
- Migração já aplicada é imutável: correções entram em uma nova versão.
- O Hibernate só valida: `spring.jpa.hibernate.ddl-auto=validate`. Se as entidades divergirem do schema, a aplicação não sobe.

**Busca por nome** (S7.0.4): os nomes são digitados, e quem procura costuma omitir acentos. Por isso, a busca por trecho do nome de lojas e promotores usa as extensões `unaccent` e `pg_trgm`.

- A função `search_text` tira maiúsculas e acentos, do nome e do termo. Ela é declarada `IMMUTABLE`, com o dicionário fixado, porque o PostgreSQL exige isso para indexar e `unaccent` é `STABLE`.
- Os índices GIN de trigramas atendem à busca no meio do texto, o que um índice comum não faz. Com poucos milhares de registros, a busca é rápida até sem eles.
- Cidade e região são comparadas por inteiro com a mesma função, em índices comuns, porque não há busca por trecho (S8.1.1).

**Testes de integração:** sempre contra o PostgreSQL real, via **Testcontainers 2.0.5** com `@ServiceConnection`. As mesmas migrações Flyway rodam a cada execução.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **MySQL / MariaDB** | Viável, mas o PostgreSQL tem semântica mais estrita de tipos e de `timestamptz` e índices parciais e expressivos úteis para o domínio (ex.: o índice único parcial que garante uma visita em andamento por promotor). |
| **`ddl-auto=update`** | O schema seria derivado das entidades sem revisão e sem histórico. Não remove colunas nem cria índices compostos de forma confiável. É inaceitável em produção. |
| **Liquibase** | Mais recursos (changelogs em XML/YAML, rollback declarativo), mas SQL versionado puro no Flyway é mais legível para revisão e suficiente para o projeto. |
| **H2 nos testes** | Mais rápido, mas é outro banco: dialeto, tipos, tratamento de timezone e comportamento de locks diferem, e as migrações em SQL nativo do PostgreSQL não rodariam sem adaptação. Testes verdes em H2 não garantem produção. |

## Consequências

**Positivas**
- Paridade entre dev, CI e produção: mesma versão do PostgreSQL, mesmas migrações, mesmo timezone.
- O schema é revisável em PR (SQL explícito, inclusive índices) e o histórico fica rastreável em `flyway_schema_history`.
- O `ddl-auto=validate` detecta divergência entre entidade e schema no startup, não em produção sob carga.

**Negativas**
- Os testes de integração exigem Docker, no ambiente local e no CI, e são mais lentos que H2 (o primeiro pull da imagem leva cerca de 20 s, e cada contexto Spring sobe um container).
- Toda mudança de entidade exige uma migração escrita à mão. É mais trabalho do que geração automática.
- O banco de produção precisa permitir as extensões `unaccent` e `pg_trgm`. Ambas são confiáveis (*trusted*): o dono do banco pode criá-las sem ser superusuário.
- Se uma atualização do PostgreSQL mudar as regras do `unaccent`, os índices da busca precisam ser recriados com `REINDEX`.
- O SQL nativo do PostgreSQL acopla as migrações ao banco. Trocar de SGBD exigiria reescrevê-las.
