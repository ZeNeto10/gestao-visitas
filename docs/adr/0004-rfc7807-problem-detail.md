# ADR 0004 — Padronização de erros com RFC 7807 (ProblemDetail)

- **Status:** Aceito
- **Data:** 2026-12-09

## Contexto

A API é consumida por um painel React e por clientes de campo. Esses clientes precisam distinguir erro de validação, recurso inexistente, conflito e violação de regra de negócio para reagir de forma diferente: destacar campos, recarregar dados, exibir uma mensagem. Sem um padrão, cada controller acaba inventando um formato próprio, e exceções inesperadas vazam stacktraces e detalhes internos. As mensagens para o usuário devem estar em português, e o código em inglês.

## Decisão

Todas as respostas de erro seguem a **RFC 7807** (`application/problem+json`), produzidas pela classe `ProblemDetail` do Spring em um único `@RestControllerAdvice`: `shared/web/GlobalExceptionHandler`, que estende `ResponseEntityExceptionHandler`.

A RFC 7807 foi substituída pela **RFC 9457**, que mantém o mesmo formato e o mesmo media type. O projeto usa o nome antigo, ainda o mais conhecido; as respostas atendem às duas.

**Formato:**

```json
{
  "type": "urn:gestao-visitas:problem:validation-error",
  "title": "Dados inválidos",
  "status": 400,
  "detail": "Um ou mais campos são inválidos.",
  "instance": "/api/v1/stores",
  "timestamp": "2026-12-09T15:00:00Z",
  "errors": [{ "field": "latitude", "message": "deve ser menor ou igual a 90" }]
}
```

- **O campo `type` usa URN** (`urn:gestao-visitas:problem:<slug>`): é um identificador estável e legível por máquina, que o cliente pode usar em `switch`, sem depender de um domínio HTTP que o projeto não tem. Se houver documentação pública de erros no futuro, a migração para URL é aditiva.
- **`timestamp` em UTC (ISO-8601)**, obtido do `Clock` injetado. É determinístico nos testes e consistente com o restante da API.
- **`instance`** é preenchido com o path da requisição, para correlacionar com os logs.
- **`errors[{field, message}]`** lista os campos inválidos. Também aparece nos erros 404, 409 e 422 quando a recusa vem de um campo da requisição, como a data passada no agendamento. Nesse caso, `message` repete o `detail`, e o cliente pode mostrar o erro junto do campo sem interpretar o texto. A exceção de domínio informa o campo; sem ele, a resposta não traz `errors`.

**Mapeamento:**

| Origem | Status | `type` (slug) |
|---|---|---|
| `MethodArgumentNotValidException`, `HandlerMethodValidationException`, `ConstraintViolationException` | 400 | `validation-error` (com `errors`) |
| `PageOutOfRangeException` (página além do limite) e `PropertyReferenceException` (ordenação por campo inexistente) | 400 | `validation-error` (com `errors`) |
| `HttpMessageNotReadableException` com valor incompatível em um campo (ex.: enum inválido) | 400 | `validation-error` (com `errors` e, em enums, os valores aceitos) |
| `HttpMessageNotReadableException` (JSON ausente ou malformado) | 400 | `malformed-request` |
| `RequestRejectedException` (URL recusada pelo firewall do Spring Security) | 400 | `malformed-request` |
| `InvalidCredentialsException` (login) | 401 | `invalid-credentials` |
| `AuthenticationException` (token ausente, inválido ou expirado) | 401 | `unauthenticated` |
| `AccessDeniedException` (perfil sem permissão) | 403 | `access-denied` |
| `ForbiddenActionException` (usuário desativado ou que mudou de perfil depois da emissão do token) | 403 | `access-denied` |
| `ResourceNotFoundException` | 404 | `resource-not-found` (com `errors`, se a causa for um campo) |
| `ConflictException` | 409 | `conflict` (com `errors`, se a causa for um campo) |
| `ObjectOptimisticLockingFailureException` | 409 | `concurrent-update` |
| `BusinessRuleException` (inclui transição de estado inválida) | 422 | `business-rule-violation` (com `errors`, se a causa for um campo) |
| `TooManyRequestsException` (limite de senhas incorretas, no login e na troca de senha) | 429 | `too-many-requests` (com o header `Retry-After`) |
| Qualquer outra exceção | 500 | `internal-error` |

- **O 409 de optimistic locking** (`@Version` em `Visit`) informa que o recurso foi alterado por outra requisição e orienta recarregar e tentar de novo. Fica separado do `conflict` genérico porque a ação esperada do cliente é diferente.
- **O 500 nunca expõe detalhes:** a resposta traz uma mensagem genérica em português, e o log estruturado registra método, path, tipo da exceção e stacktrace.
- **As respostas tratadas pela classe base** (404 de rota, 405, 406, 415, parâmetro ausente ou inválido) também recebem `timestamp` e `instance`, via `handleExceptionInternal`. `type`, `title` e `detail` são traduzidos para português em `messages.properties`, com os códigos `problemDetail.*` do Spring.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **Formato próprio** (`{ "code", "message" }`) | Seria reinventar um padrão existente. Clientes e ferramentas (ex.: geradores OpenAPI) já reconhecem `application/problem+json`. |
| **Habilitar só `spring.mvc.problemdetails.enabled`** | Cobre só as exceções do Spring MVC. Não mapeia as exceções de domínio nem lista campos inválidos, e deixa título e detalhe em inglês. |
| **`type` como URL HTTP** (`https://.../problems/...`) | A RFC recomenda URL desreferenciável, mas o projeto não tem um domínio para publicar essas páginas. Uma URL quebrada é pior que uma URN honesta. |
| **Tratamento por controller** (`@ExceptionHandler` local) | Duplica a lógica e permite formatos inconsistentes entre funcionalidades. |

## Consequências

**Positivas**
- Contrato de erro único e previsível para todos os clientes, com `type` estável para decisões programáticas.
- As exceções de domínio (`shared/exception`) não conhecem HTTP: o service lança `BusinessRuleException`, e o advice traduz para 422.
- Nenhum stacktrace ou detalhe interno chega ao cliente. O diagnóstico fica nos logs.

**Negativas**
- As traduções da classe base são mantidas à mão em `messages.properties`, indexadas pelo nome da exceção do Spring. Uma exceção sem entrada no arquivo responde com `title` e `detail` em inglês.
- Erros gerados na cadeia do Spring Security (401/403) não chegam sozinhos ao `@RestControllerAdvice`. O `SecurityProblemHandler` os encaminha para lá, e toda nova cadeia de segurança precisa configurá-lo.
- Os clientes passam a depender dos slugs de `type`: renomear um deles é uma quebra de contrato.
