# ADR 0005 — UUID v7 como identificador das entidades

- **Status:** Aceito
- **Data:** 2026-12-19

## Contexto

Os ids das entidades aparecem nas URLs (`/api/v1/users/{id}`), no header `Location` e nas respostas. No JWT, o id do usuário será o `sub` (S1.2). Eles também são a chave primária no PostgreSQL e o alvo das chaves estrangeiras de visitas e checklist.

O identificador precisa, portanto:

- não permitir que um cliente enumere recursos ou deduza o volume de dados;
- ter bom comportamento no índice B-tree da chave primária;
- não custar consultas extras ao inserir.

## Decisão

Todas as entidades usam **UUID v7**, gerado na aplicação pelo Hibernate:

```java
@Id
@GeneratedValue
@UuidGenerator(style = UuidGenerator.Style.VERSION_7)
private UUID id;
```

- No banco, a coluna é do tipo nativo `UUID` (16 bytes), sem `DEFAULT`: a única origem de ids é a aplicação.
- O id é nulo até o `persist`. Por isso o Spring Data reconhece a entidade como nova e faz `INSERT` direto, sem o `SELECT` prévio que ocorreria com um id atribuído manualmente. O `UserRepositoryIT` verifica esse comportamento.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **`BIGINT` com sequence** | Menor (8 bytes) e eficiente, mas sequencial: expõe o volume de dados e facilita a enumeração de recursos na API pública. |
| **UUID v4** | Não é enumerável, mas é totalmente aleatório: as inserções se espalham pelo índice, com mais divisões de página e pior uso de cache. |
| **`BIGINT` interno e UUID público** | Resolve os dois problemas, mas exige duas colunas, dois índices únicos e tradução entre ids em toda a API. É complexidade sem ganho na escala do projeto. |
| **UUID v7 gerado no banco** | O PostgreSQL 16 não tem função nativa para isso; exigiria extensão ou função própria. |

## Consequências

**Positivas**
- Os ids não são enumeráveis na prática e podem ser expostos na API.
- O prefixo de tempo faz os ids novos caírem no fim do índice, com inserções quase sequenciais.
- O id é conhecido antes do `INSERT`, o que preserva o batching do Hibernate.

**Negativas**
- O id revela o instante aproximado de criação do registro. É aceitável aqui, mas ele não deve ser usado como segredo.
- Ocupa 16 bytes, contra 8 do `BIGINT`, também em cada chave estrangeira e índice.
- É menos legível em logs e em depuração.
- Um id difícil de adivinhar não substitui autorização: a verificação de perfil e de dono da visita continua obrigatória.
