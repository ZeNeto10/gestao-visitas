# API de Gestão de Visitas

API REST para cadastrar lojas, agendar visitas de promotores e acompanhar a execução: check-in validado pela distância até a loja, checklist e check-out. É a primeira parte do produto [Gestão de Visitas](../README.md).

**Stack:** Java 25, Spring Boot 4.2, Spring Security (JWT), Spring Data JPA, PostgreSQL 16, Flyway, springdoc-openapi, JUnit 5, Testcontainers, ArchUnit e JaCoCo.

![Lista de endpoints da API no Swagger](../docs/images/swagger-endpoints.png)

## Como rodar

Para só usar a API, rode `docker compose --profile app up` na raiz do repositório: ele sobe o banco e a API, sem precisar de Java. Para desenvolver, com Java 25 e Docker:

```bash
# Na raiz do repositório: variáveis do banco local e PostgreSQL
cp .env.example .env
docker compose up -d

# API, com o perfil dev
cd api
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

- Swagger: <http://localhost:8080/swagger-ui.html>
- Saúde da aplicação: <http://localhost:8080/actuator/health>

As duas formas usam a porta 8080, então não rode ambas ao mesmo tempo. No compose, a porta muda em `API_PORT`.

Se mudar `DB_PORT` ou as credenciais no `.env`, exporte também `DB_PORT`, `DB_USERNAME` e `DB_PASSWORD` no terminal da API: ela não lê o `.env`.

### Credenciais de teste

> **Apenas para desenvolvimento.** Os usuários são fictícios e só são criados no perfil `dev`. Nunca use essa senha em outro ambiente.

A senha de todos é `Dev@12345`.

| Perfil de acesso | E-mails |
|---|---|
| ADMIN | `admin@example.com` |
| SUPERVISOR | `supervisor1@example.com`, `supervisor2@example.com` |
| PROMOTER | `promoter1@example.com` a `promoter5@example.com` |

Os usuários são conferidos a cada inicialização: só quem falta é criado, e os existentes não são alterados.

### Lojas de teste

O perfil `dev` também cria 10 lojas na cidade de São Paulo, 9 ativas e 1 inativa (`Atacado São Miguel`). Os nomes são fictícios; os endereços são públicos e reais. Se alguma delas já existir, nada é criado.

Coordenadas: © [colaboradores do OpenStreetMap](https://www.openstreetmap.org/copyright), sob a licença ODbL, consultadas no Nominatim em 19/12/2026.

## Arquitetura

O código é organizado por funcionalidade. Cada uma tem as próprias camadas (`controller`, `service`, `repository`, `domain`, `dto` e `mapper`), e as entidades nunca saem do controller.

```mermaid
flowchart TB
    client([Cliente HTTP]) --> security[Segurança: JWT e perfis de acesso]
    security --> auth & user & store & visit
    auth --> user
    visit --> store
    visit --> user
    auth & user & store & visit --> shared[shared: erros, validações e utilitários]
    user & store & visit --> db[(PostgreSQL)]
```

`visit` depende de `store` e `user`, nunca o contrário. Para cancelar as visitas de uma loja desativada, por exemplo, `store` define uma interface que `visit` implementa. Testes com ArchUnit ([`DependencyRulesTest`](src/test/java/br/com/zeneto/api/architecture/DependencyRulesTest.java)) falham o build se essas dependências forem invertidas ou se um controller acessar um repository.

### Decisões de arquitetura (ADRs)

| ADR | Decisão |
|---|---|
| [0001](../docs/adr/0001-monorepo.md) | Monorepo com API, painel web e serviço de ML |
| [0002](../docs/adr/0002-package-by-feature.md) | Organização do código por funcionalidade |
| [0003](../docs/adr/0003-postgresql-flyway.md) | PostgreSQL 16 com migrações via Flyway |
| [0004](../docs/adr/0004-rfc7807-problem-detail.md) | Erros no padrão RFC 7807 (ProblemDetail) |
| [0005](../docs/adr/0005-uuid-v7-identifiers.md) | UUID v7 como identificador |
| [0006](../docs/adr/0006-jwt-stateless-auth.md) | Autenticação stateless com JWT (RS256) |
| [0007](../docs/adr/0007-haversine-geolocation.md) | Validação do check-in por distância |
| [0008](../docs/adr/0008-concurrency-control.md) | Controle de concorrência |
| [0009](../docs/adr/0009-ml-risk-predictor-port.md) | Porta e contrato para o serviço de previsão de risco |
| [0010](../docs/adr/0010-login-rate-limiting.md) | Limite de tentativas de login |
| [0014](../docs/adr/0014-allowed-actions.md) | Ações permitidas calculadas pela API |

As decisões do painel, dos ADRs 0011 a 0013, estão no [README dele](../web/README.md#decisões-de-arquitetura-adrs).

## Endpoints

Todos começam com `/api/v1` e, exceto o login, exigem token. Os detalhes e exemplos estão no Swagger.

| Método e caminho | O que faz | Quem pode |
|---|---|---|
| `POST /auth/login` | Emite o token de acesso | público |
| `GET /auth/me` | Consulta o usuário logado | todos |
| `PATCH /auth/password` | Troca a própria senha | todos |
| `POST /users` | Cadastra um usuário | ADMIN |
| `GET /users`, `GET /users/{id}` | Lista e consulta usuários | ADMIN |
| `PATCH /users/{id}` | Altera nome e perfil | ADMIN |
| `PATCH /users/{id}/deactivate`, `/activate` | Desativa e reativa | ADMIN |
| `PATCH /users/{id}/password` | Redefine a senha de outro usuário | ADMIN |
| `GET /promoters` | Lista promotores (id e nome), com busca por nome | ADMIN e SUPERVISOR |
| `GET /promoters/{id}` | Consulta um promotor, ativo ou não (id, nome e se está ativo) | ADMIN e SUPERVISOR |
| `POST /stores` | Cadastra uma loja | SUPERVISOR |
| `GET /stores`, `GET /stores/{id}` | Lista e consulta lojas | todos; PROMOTER só vê as ativas |
| `PATCH /stores/{id}` | Altera os dados da loja | SUPERVISOR |
| `PATCH /stores/{id}/deactivate`, `/activate` | Desativa e reativa | SUPERVISOR |
| `GET /settings/check-in` | Consulta o raio de check-in padrão e os limites do raio próprio de uma loja | ADMIN e SUPERVISOR |
| `POST /visits` | Agenda uma visita | SUPERVISOR |
| `GET /visits`, `GET /visits/{id}` | Lista e consulta visitas | todos; PROMOTER só vê as próprias |
| `GET /visits/me/today`, `/visits/me/week` | Visitas do dia e da semana | PROMOTER |
| `PATCH /visits/{id}/check-in` | Inicia a visita na loja | PROMOTER da visita |
| `PATCH /visits/{id}/checklist/{itemId}` | Marca ou desmarca um item | PROMOTER da visita |
| `PATCH /visits/{id}/check-out` | Conclui a visita | PROMOTER da visita |
| `PATCH /visits/{id}/cancel`, `/miss` | Cancela ou marca como não realizada | SUPERVISOR |
| `PATCH /visits/{id}/close` | Encerra uma visita sem check-out | SUPERVISOR |

As listagens têm paginação, ordenação e limite de 100 itens por página. Todo erro segue a RFC 7807, com mensagem em português, e os de validação listam os campos inválidos. As recusas do agendamento também indicam o campo que as causou. Cada visita informa em `allowedActions` o que o usuário autenticado pode fazer com ela agora ([ADR 0014](../docs/adr/0014-allowed-actions.md)). Um check-in recusado, por exemplo, informa a distância até a loja:

![Requisição de check-in no Swagger com a resposta 422, que informa a distância até a loja](../docs/images/swagger-check-in.png)

**A documentação do Swagger é validada por testes.** O [`OpenApiExamplesIT`](src/test/java/br/com/zeneto/api/config/OpenApiExamplesIT.java) exige um exemplo completo para cada erro documentado, compara boa parte deles com a resposta real da API e confere se os exemplos de visita são coerentes com a situação mostrada.

### Contrato OpenAPI

O arquivo [`openapi.json`](openapi.json) é o contrato da API, usado para gerar o cliente do painel web sem precisar da API rodando. O [`OpenApiContractIT`](src/test/java/br/com/zeneto/api/config/OpenApiContractIT.java) falha se ele ficar diferente do que a API documenta. Depois de mudar um endpoint ou DTO, atualize-o:

```bash
./mvnw verify -Dit.test=OpenApiContractIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Djacoco.skip -Dopenapi.update=true
```

No contrato, todo campo de resposta é obrigatório: os que podem não ter valor são descritos como nulos, e é assim que a API os envia.

## Regras de negócio

```mermaid
stateDiagram-v2
    [*] --> SCHEDULED: agendamento
    SCHEDULED --> IN_PROGRESS: check-in
    SCHEDULED --> CANCELED: cancelamento
    SCHEDULED --> MISSED: não realizada
    IN_PROGRESS --> COMPLETED: check-out ou encerramento pelo supervisor
```

- **Agendamento:** só para loja ativa e promotor ativo, de hoje até 1 ano à frente. Um promotor não pode ter duas visitas à mesma loja no mesmo dia.
- **Check-in:** só na data agendada e dentro do raio da loja. O promotor só pode ter uma visita em andamento por vez.
- **Checklist e check-out:** só com a visita em andamento. Itens pendentes não impedem o check-out, mas ficam registrados na visita.
- **Cancelamento e não realização:** só antes do check-in. Cancelar exige motivo; marcar como não realizada só vale a partir da data agendada.
- **Desativação:** desativar uma loja ou um promotor cancela as visitas agendadas de hoje em diante, na mesma transação.
- **Gestão de usuários:** exige um ADMIN ativo, conferido no banco. Ninguém desativa a si mesmo nem muda o próprio perfil, então sempre resta um ADMIN ativo, mesmo com requisições simultâneas.
- **Fuso horário:** as regras de "dia" usam o fuso da operação (`America/Sao_Paulo` por padrão). Os horários são gravados em UTC.

A lista completa está no [backlog](../docs/BACKLOG.md#regras-de-negócio).

## Configuração

**Não há perfil padrão.** Sem um perfil ativo, a aplicação falha na inicialização, para nunca subir por engano com configuração de desenvolvimento. Ao executar o jar, informe o perfil em `SPRING_PROFILES_ACTIVE`.

| Perfil | Uso | Configuração |
|---|---|---|
| `dev` | Máquina local | Banco do `docker-compose.yml`, Swagger público, usuários e lojas de teste |
| `test` | Testes automatizados | Banco via Testcontainers |
| `prod` | Produção | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` e `JWT_PRIVATE_KEY` obrigatórias, além do [primeiro ADMIN](#primeiro-admin); Swagger desabilitado |

Principais variáveis opcionais, além das do banco:

| Variável | Descrição | Padrão |
|---|---|---|
| `JWT_EXPIRATION` | Validade do token | `1h` |
| `LOGIN_MAX_FAILURES_PER_EMAIL` | Senhas incorretas aceitas por e-mail + IP em cada janela, somando login e troca de senha | `5` |
| `LOGIN_MAX_FAILURES_PER_IP` | Senhas incorretas aceitas por IP em cada janela | `30` |
| `LOGIN_FAILURE_WINDOW` | Duração dessa janela | `15m` |
| `CHECK_IN_DEFAULT_RADIUS_METERS` | Raio de check-in das lojas sem raio próprio, de 50 a 1000 m | `100` |
| `APP_TIME_ZONE_ID` | Fuso da operação | `America/Sao_Paulo` |

Cada loja pode ter o próprio raio em `checkInRadiusMeters`, dentro dos mesmos limites. Para voltar ao padrão, envie `useDefaultCheckInRadius: true` na edição. As respostas trazem em `effectiveCheckInRadiusMeters` o raio que vale de fato, e `GET /api/v1/settings/check-in` informa o padrão em vigor e os limites.

### Autenticação

O login devolve um JWT assinado com RS256, para enviar no header `Authorization: Bearer <token>`. No Swagger, clique em **Authorize** e cole só o valor de `accessToken`.

Em `dev` e `test` as chaves são geradas na inicialização, então reiniciar a API invalida os tokens emitidos. Em `prod`, `JWT_PRIVATE_KEY` recebe uma chave RSA em PEM (PKCS#8) de no mínimo 2048 bits; a chave pública é derivada dela, e `\n` é aceito no lugar das quebras de linha. Para gerar uma:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048
```

### Primeiro ADMIN

Só um ADMIN cadastra usuários, então um banco de produção vazio precisa do primeiro. Em `prod`, se não existir nenhum, a API cria um na inicialização com estas variáveis:

| Variável | Descrição |
|---|---|
| `ADMIN_NAME` | Nome completo |
| `ADMIN_EMAIL` | E-mail que ainda não esteja cadastrado |
| `ADMIN_PASSWORD` | Senha com no mínimo 8 caracteres; nunca aparece nos logs |

Se alguma faltar ou for inválida, ou se o e-mail já for de outro usuário, a aplicação não sobe e explica o motivo. Depois que o ADMIN existir, as variáveis são ignoradas e devem ser removidas do ambiente.

### Imagem Docker

O [Dockerfile](Dockerfile) compila a aplicação em um estágio, com o Maven que já vem na imagem base, e copia só o necessário para uma imagem com JRE, que roda sem usuário root. As dependências ficam em uma camada própria, baixada de novo só quando o `pom.xml` muda. Ao atualizar o Maven do `mvnw`, atualize também a versão no Dockerfile. O perfil não vem definido. Para produção, passe os segredos pelo ambiente, nunca na imagem:

```bash
docker build -t gestao-visitas-api api        # na raiz do repositório
docker run -p 8080:8080 -m 768m -e SPRING_PROFILES_ACTIVE=prod \
  -e DB_URL -e DB_USERNAME -e DB_PASSWORD -e JWT_PRIVATE_KEY \
  -e ADMIN_NAME -e ADMIN_EMAIL -e ADMIN_PASSWORD gestao-visitas-api
```

O heap da JVM usa até 60% do limite de memória do container, então sempre defina um (`-m` ou equivalente). Para mudar a proporção, sobrescreva `JAVA_TOOL_OPTIONS`.

### Limite de login e deploy atrás de proxy

Depois de 5 falhas por e-mail + IP, ou 30 por IP, em 15 minutos, o login e a troca de senha respondem `429` com o tempo de espera em `Retry-After`. As senhas incorretas dos dois são somadas. A contagem fica na memória de cada instância ([ADR 0010](../docs/adr/0010-login-rate-limiting.md)).

> **Atrás de um proxy ou balanceador, configure `SERVER_FORWARD_HEADERS_STRATEGY=native`.** Por padrão, a API usa o IP da conexão e ignora o `X-Forwarded-For`, que qualquer cliente pode forjar. Sem essa configuração, todos os usuários parecem ter o IP do proxy, dividem o mesmo limite, e os links do header `Location` usam o endereço interno.

Com `native`, o cabeçalho só é aceito se a conexão vier de um endereço interno (redes privadas, por padrão). Se o proxy tiver um IP público, informe-o em `SERVER_TOMCAT_REMOTEIP_INTERNAL_PROXIES`. Não use `framework`, que aceita o cabeçalho de qualquer origem, e não deixe a API acessível sem passar pelo proxy.

## Testes

```bash
./mvnw test     # unitários
./mvnw verify   # unitários, integração (exige Docker) e cobertura
```

São **748 testes** (236 unitários e 512 de integração, com PostgreSQL real via Testcontainers), com **100% de cobertura** de linhas e branches.

O JaCoCo falha o build abaixo de 80% no geral ou de 100% nas regras de negócio (`domain`). DTOs, configuração, a classe principal e as exceções simples ficam fora da medição.

O [workflow de CI](../.github/workflows/api-ci.yml) roda o `./mvnw verify` e constrói a imagem Docker, com cache de camadas e sem publicá-la, a cada mudança em `api/` na `main`, na `develop` ou em um pull request. Também pode ser disparado manualmente. Se os testes falharem, os relatórios ficam disponíveis como artefato da execução por 7 dias.

## Ideias futuras

- Refresh token e revogação de JWT.
- Troca de senha obrigatória no próximo login depois de uma redefinição pelo ADMIN, que conhece a senha definida.
- Redefinição pelo ADMIN também zera a contagem de tentativas de login do usuário: o caso típico é alguém bloqueado pedindo ajuda.
- Perfil `demo` para o deploy do portfólio, com Swagger liberado e dados fictícios.
- Ex-promotores no filtro de visitas: quem mudou de perfil não aparece em `GET /promoters`, nem com `active=false`, e responde `404` em `GET /promoters/{id}`, mesmo tendo visitas antigas.
- Alerta de possível loja duplicada no cadastro: mesmo nome a poucos metros de distância.
- Reatribuição de visitas agendadas para outro promotor, por exemplo quando um promotor é desativado.
- Categorias estruturadas de motivo para visitas canceladas ou não realizadas (ex.: loja fechada, promotor ausente, outro), pensando no serviço de ML.
- Processo diário que marca como não realizadas (`MISSED`) as visitas que ficaram `SCHEDULED` no dia anterior.
- Alerta para visitas com mais de 12 horas entre check-in e check-out.
- Nome de quem cancelou ou marcou como não realizada no detalhe da visita. Hoje a resposta traz só o id, em `dismissal.byId`.
- Cópia do endereço da loja no momento do check-in, para auditoria. Hoje a visita mostra o endereço atual do cadastro, mesmo que a loja tenha mudado.
- Distância calculada no check-in (`checkInDistanceMeters`), guardada junto com essa cópia do endereço, para auditoria. O detalhe da visita no painel deixaria de calcular a distância com a posição atual da loja.
- Detecção de localização simulada no aplicativo, para dificultar check-ins falsos.
- Foto georreferenciada no check-in, como evidência adicional da presença na loja.
- Circuit breaker na chamada ao serviço de ML, para não esperar o tempo limite a cada listagem quando ele estiver fora do ar.
- Tempo limite para esperar um bloqueio no banco, para que uma transação lenta não segure as demais.
- Código estável por regra de erro (ex.: `visit.scheduledDate.past`), para o painel reagir a erros específicos sem depender do texto e para facilitar traduções.
- Horário da visita no agendamento, que hoje só tem data. Também ajudaria a previsão de risco.
