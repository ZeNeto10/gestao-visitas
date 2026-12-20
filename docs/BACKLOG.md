# Backlog — API de Gestão de Visitas

## 1. Visão do Produto
**Problema:** Empresas com equipes de campo (ex.: promotores de trade marketing) precisam agendar visitas a lojas, garantir que a visita ocorreu fisicamente no local e acompanhar a execução.

**Solução:** API REST que permite:
- Supervisores cadastrarem lojas e agendarem visitas para promotores;
- Promotores realizarem check-in (com validação geográfica), preencherem checklist e fazerem check-out;
- Supervisores acompanharem a execução das visitas.

**Contexto do monorepo:** A API (`api/`) integra um produto com painel web (React) e serviço de previsão de risco de visitas (Python/ML). A API foi construída nas Sprints 0 a 6, com a porta de integração com ML preparada (Sprint 5). O painel é o escopo das Sprints 7 a 11.

**Perfis:**
- **ADMIN:** gerencia usuários.
- **SUPERVISOR:** gerencia lojas, agenda e acompanha visitas.
- **PROMOTER:** visualiza as próprias visitas, faz check-in, preenche checklist e faz check-out.

**Fora do escopo do MVP:** equipes ou carteiras de promotores (qualquer supervisor age sobre qualquer visita), upload de fotos, notificações, multi-tenant, relatórios em PDF, refresh token/revogação de JWT.

---

## 2. Modelo de Domínio e Regras de Negócio

### Entidades
- **User:** `id`, `name`, `email` (único), `password` (BCrypt), `role` (`ADMIN`, `SUPERVISOR`, `PROMOTER`), `active`, `createdAt`.
- **Store:** `id`, `name`, `address`, `city`, `state`, `region`, `latitude`, `longitude`, `checkInRadiusMeters` (opcional), `active`, `createdAt`.
- **Visit:** `id`, `store`, `promoter` (`User` com role `PROMOTER`), `supervisor` (quem agendou), `scheduledDate` (`LocalDate`), `checkInAt` (`Instant`), `checkInLatitude`, `checkInLongitude`, `checkInAccuracyMeters` (opcional), `checkOutAt` (`Instant`), `checkOutLatitude`, `checkOutLongitude`, `checkOutAccuracyMeters` (opcionais), `pendingItemsCount`, `closedAt` e `closedBy` (só no encerramento pelo supervisor), `dismissedAt` e `dismissedById` (só no cancelamento e na não realização), `status`, `notes`, `version` (`@Version`), `createdAt`.
- **ChecklistItem** (agregado de `Visit`): `id`, `visit`, `description`, `done`.

### Máquina de Estados (`VisitStatus`)
- `SCHEDULED -> IN_PROGRESS -> COMPLETED`
- `SCHEDULED -> MISSED` (marcada pelo supervisor)
- `SCHEDULED -> CANCELED`
- Qualquer outra transição deve retornar `422 Unprocessable Entity` com mensagem clara em português.

### Regras de Negócio
1. Só é permitido agendar visita para usuário ativo com perfil `PROMOTER` e para loja ativa.
2. Não é permitido agendar visita com `scheduledDate` no passado (considerando o `ZoneId` configurado).
3. **Check-in com geolocalização:** distância entre as coordenadas enviadas e a loja calculada via fórmula de Haversine. Deve ser menor ou igual ao raio da loja (opcional, de 50 a 1000 metros) ou, se ela não tiver um, ao padrão configurável (`100` metros). Fora do raio: `422` informando a distância calculada. A precisão do GPS, se enviada, é guardada só para auditoria.
4. Apenas o promotor dono da visita pode fazer check-in, marcar checklist e fazer check-out. Em cada uma dessas ações, o banco é consultado para confirmar que ele continua ativo como promotor; se não, `403` (ADR 0006).
5. Check-in só é permitido em visita `SCHEDULED` e na data agendada (`LocalDate.now(clock)` no `ZoneId` da operação).
6. Um promotor não pode ter mais de uma visita `IN_PROGRESS` simultaneamente (`422`), garantido por índice único no banco.
7. Check-out só é permitido em visita `IN_PROGRESS`. Itens do checklist pendentes não impedem o check-out, mas a visita fica marcada como concluída com pendências. O check-out depois da meia-noite é permitido.
8. Lojas com visitas vinculadas não podem ser excluídas fisicamente: usar desativação (soft delete via `active = false`).
9. Um promotor não pode ter duas visitas à mesma loja no mesmo dia (`409`). Só contam visitas `SCHEDULED`, `IN_PROGRESS` ou `COMPLETED`: `CANCELED` e `MISSED` permitem reagendar no mesmo dia.
10. Toda regra de "dia" (hoje, semana, mesmo dia, visitas futuras) usa o fuso da operação (`America/Sao_Paulo` por padrão), nunca UTC. "Visitas futuras" incluem as de hoje ainda não iniciadas.
11. Uma visita só pode ser agendada com até 1 ano de antecedência, contado a partir de hoje (`422`).
12. Só visitas `SCHEDULED` podem ser canceladas, com motivo obrigatório, ou marcadas como não realizadas, com motivo opcional e somente a partir da data agendada (`422`). Visitas `IN_PROGRESS` não podem ser canceladas: o check-in aconteceu de fato e esse histórico será usado pelo serviço de ML.
13. Desativar uma loja ou um promotor, ou mudar o perfil do promotor, cancela na mesma transação as visitas `SCHEDULED` de hoje em diante, com motivo iniciado por "Cancelamento automático:". As atrasadas continuam `SCHEDULED`, e reativar não restaura visitas canceladas.
14. Cadastrar, alterar, desativar e reativar usuários, e redefinir a senha deles, exige um ADMIN ativo, conferido no banco (`403`). Como ninguém desativa a si mesmo nem muda o próprio perfil (`422`), sempre resta um ADMIN ativo, mesmo com requisições simultâneas (ADR 0006).

---

## 3. Matriz de Permissões

| Recurso | ADMIN | SUPERVISOR | PROMOTER |
|---|---|---|---|
| Usuários | gerencia | — | — |
| Promotores (id e nome) | lê | lê | — |
| Lojas | lê | gerencia | lê |
| Visitas | lê | agenda e acompanha todas | lê só as próprias |
| Check-in, check-out e checklist | — | — | só nas próprias visitas |

---

## 4. Sprints

### Sprint 0 — Fundação
- **S0.1** Criar projeto Spring Boot em `api/` com dependências da stack, perfis `dev`, `test` e `prod`, bean `Clock`/`ZoneId`, exclusões do JaCoCo no `pom.xml` e Actuator respondendo em `/actuator/health`.
- **S0.2** Criar `docker-compose.yml` na raiz do monorepo com PostgreSQL 16; validar conexão da aplicação no perfil `dev`.
- **S0.3** Estruturar pacotes base (`config/`, `shared/`), tratamento global de erros (`ProblemDetail`, incluindo `409` para Optimistic Locking) e Swagger em `/swagger-ui.html`.
- **S0.4** Criar ADRs iniciais em `docs/adr/` (contexto, decisão, consequências):
  - `0001-monorepo.md`: Monorepo com API, painel e serviço de ML
  - `0002-package-by-feature.md`: Organização por funcionalidade
  - `0003-postgresql-flyway.md`: PostgreSQL com Flyway
  - `0004-rfc7807-problem-detail.md`: Padrão de erros RFC 7807

### Sprint 1 — Usuários e Autenticação
- **S1.0** Manutenção: versionar `docs/`, exigir perfil explícito na inicialização e criar `docs/adr/0005-uuid-v7-identifiers.md`.
- **S1.1** Como ADMIN, quero cadastrar e listar usuários com perfis (migration Flyway da tabela `users` com índice único em `email`).
- **S1.2** Como usuário, quero fazer login com e-mail e senha para receber um token JWT com tempo de expiração configurável.
  - Credenciais inválidas retornam `401` sem revelar se o erro foi no e-mail ou na senha.
- **S1.3** Configurar Spring Security stateless com JWT e RBAC conforme a matriz de permissões. Sem token: `401`. Sem permissão: `403`.
- **S1.4** Seed de dados idempotente exclusivo do perfil `dev` (`@Profile("dev")`): 1 admin, 2 supervisores e 5 promotores. Criar `docs/adr/0006-jwt-stateless-auth.md` (documentando o trade-off de não ter refresh token no MVP).
- **S1.5** Correções da revisão: conflito de e-mail só para a constraint `uk_users_email`, rejeição de caracteres de controle, lista de campos permitidos para ordenação (`@SortableBy`, obrigatória em toda listagem), mensagem com os valores aceitos em enums inválidos, `400` para URLs malformadas e cobertura do `GlobalExceptionHandler`.
- **S1.6** Como ADMIN, quero editar (nome e perfil), desativar e reativar usuários.
  - Um ADMIN não pode alterar o próprio perfil, nem desativar ou reativar a si mesmo (`422`).
  - Usuário desativado não consegue fazer login. O token já emitido segue a regra do ADR 0006.

### Sprint 2 — Lojas
- **S2.1** Como SUPERVISOR, quero cadastrar uma loja (já protegido por RBAC).
  - Dados válidos em `POST /api/v1/stores` retornam `201`.
  - Latitude fora de `[-90, 90]` ou longitude fora de `[-180, 180]` retornam `400` com campos inválidos.
  - `state` aceita somente as siglas das 27 UFs; `region` é texto livre, definido por cada operação.
- **S2.2** Como usuário autenticado, quero listar lojas com paginação e filtros por cidade, região e status (`JpaSpecificationExecutor`) e consultar uma loja pelo id. Loja inexistente retorna `404`.
  - Cidade e região: nome completo, sem diferenciar maiúsculas nem acentos (S8.1.1).
  - Sem o filtro `active`, retorna só lojas ativas; com `active=false`, só as inativas.
  - PROMOTER vê apenas lojas ativas, na listagem e na consulta por id, mesmo que envie `active=false`.
- **S2.3** Como SUPERVISOR, quero atualizar, desativar (soft delete) e reativar uma loja. Loja inexistente retorna `404`.
  - Alteração parcial; latitude e longitude só podem ser alteradas juntas (`400` se vier apenas uma).
- **S2.4** Expandir o seed do perfil `dev` com 10 lojas (9 ativas e 1 inativa) contendo coordenadas reais de São Paulo, conferidas no OpenStreetMap.

### Sprint 3 — Visitas
- **S3.1** Como SUPERVISOR, quero agendar uma visita para um promotor em uma loja, podendo informar os itens iniciais do checklist (regras 1, 2, 9, 10 e 11), e consultar uma visita pelo id (PROMOTER só as próprias). Migration Flyway com tabelas `visits` (incluindo coluna `version`) e `checklist_items`, com índices compostos `(promoter_id, scheduled_date)` e `(store_id, status)`.
- **S3.2** Como SUPERVISOR, quero listar visitas com paginação e filtros por data, promotor, loja e status usando `JpaSpecificationExecutor` e `@EntityGraph`.
  - Período por `from` e `to`, opcionais e inclusivos (regra 10); `from` maior que `to` retorna `400`.
  - PROMOTER vê apenas as próprias visitas; o filtro por outro promotor é ignorado, sem erro.
  - Datas extremas ou mal formatadas retornam `400` ou `422`, nunca `500`, na listagem e no agendamento.
- **S3.3** Como PROMOTER, quero listar apenas minhas visitas do dia e da semana.
  - `GET /api/v1/visits/me/today` e `GET /api/v1/visits/me/week`, só para PROMOTER, da data mais próxima para a mais distante.
  - O servidor calcula o dia (regra 10); a semana é a atual, de segunda a domingo, incluindo os dias que já passaram.
- **S3.4** Como SUPERVISOR, quero cancelar (`CANCELED`) ou marcar uma visita como não realizada (`MISSED`), respeitando a máquina de estados.
  - `PATCH /api/v1/visits/{id}/cancel` e `PATCH /api/v1/visits/{id}/miss` (regra 12); o motivo tem até 200 caracteres e aparece na consulta da visita.
  - Alteração simultânea da mesma visita retorna `409`.
- **S3.5** Como SUPERVISOR ou ADMIN, quero que desativar uma loja ou um promotor cancele automaticamente as visitas futuras correspondentes.
  - Visitas `SCHEDULED` de hoje em diante passam a `CANCELED` (regra 13), com o motivo "Cancelamento automático: loja desativada" ou "Cancelamento automático: promotor desativado".
  - Mudar o perfil de um promotor tem o mesmo efeito que desativá-lo.
  - Visitas atrasadas, em andamento ou encerradas não são afetadas.
  - A desativação responde `200` com `{"canceledVisits": N}`; a alteração de usuário traz o mesmo campo junto dos dados.
  - Se algum cancelamento falhar, nada é alterado. Um agendamento simultâneo é recusado ou cancelado, nunca fica órfão.
  - `store` e `user` continuam sem depender de `visit` (ADR 0002 e S5.2): a integração usa interfaces definidas neles e implementadas em `visit`.

### Sprint 4 — Execução da Visita
- **S4.1** Como PROMOTER, quero fazer check-in na loja enviando latitude e longitude (regras 3, 4, 5 e 6).
  - A 50 m da loja: visita muda para `IN_PROGRESS`.
  - A 500 m da loja: retorna `422` informando a distância.
  - Promotor já com outra visita `IN_PROGRESS`: retorna `422`, mesmo com check-ins simultâneos.
  - O SUPERVISOR define um raio próprio por loja no cadastro e na edição.
  - `accuracy` (precisão do GPS, em metros) é opcional e não altera a validação.
- **S4.2** Como PROMOTER, quero marcar/desmarcar itens do checklist da minha visita em andamento.
  - `PATCH /api/v1/visits/{id}/checklist/{itemId}` com `{"done": true}` ou `{"done": false}`; fora de uma visita `IN_PROGRESS`, `422`.
  - Marcar ou desmarcar um item incrementa a versão da visita.
  - Ações simultâneas do promotor na mesma visita esperam uma pela outra, sem erro. Marcar um item depois do check-out retorna `422`.
- **S4.3** Como PROMOTER, quero fazer check-out, encerrando a visita como `COMPLETED` (regra 7).
  - Com itens pendentes, o check-out é permitido e a visita fica marcada em `completedWithPendingItems`, com a quantidade em `pendingItemsCount`, na consulta e na listagem.
  - A localização é opcional e guardada só para auditoria, sem validar a distância. Valores fora dos limites ou coordenada sem par retornam `400`.
  - Marcação de item simultânea ao check-out: se chegar antes, conta como feita; se chegar depois, retorna `422`.
  - O check-out depois da meia-noite é permitido.
- **S4.4** Criar `docs/adr/0007-haversine-geolocation.md` explicando a escolha do cálculo de distância e o risco aceito de falsificação de localização. Criar também `docs/adr/0008-concurrency-control.md`, com a estratégia de concorrência das visitas. Última história da sprint, depois da S4.5.
- **S4.5** Encerramento pelo supervisor: como SUPERVISOR, quero encerrar uma visita `IN_PROGRESS` cujo check-out foi esquecido, para o promotor poder iniciar outra (regra 6).
  - `PATCH /api/v1/visits/{id}/close`: a visita passa a `COMPLETED`, com `closedBySupervisor` na consulta e na listagem, e registra o horário, quem encerrou e os itens pendentes.
  - O horário fica separado do check-out, que continua vazio: não se sabe quando o promotor saiu, e misturar os dois distorceria a duração da visita para o serviço de ML.
  - O motivo é opcional, com até 200 caracteres. Fora de uma visita `IN_PROGRESS`, `422`.
  - Se o check-out chegar ao mesmo tempo, vale o primeiro; o outro retorna `422`.

### Sprint 5 — Qualidade, Integração e Entrega
Ordem: S5.5, S5.2, S5.1, S5.6, S5.3 e S5.4.

- **S5.1** Criar interface `VisitRiskPredictor` no domínio de `visit` com implementação stub retornando risco desconhecido. Criar `docs/adr/0009-ml-risk-predictor-port.md`.
  - O risco não aparece na API até o serviço de ML existir.
  - O ADR define o contrato proposto com o serviço de ML, que guia o desenvolvimento dele.
  - A previsão é só uma recomendação e nunca bloqueia uma operação. Falha ou demora do serviço resulta em risco desconhecido, com tempo limite curto e configurável.
- **S5.2** Adicionar testes de arquitetura com ArchUnit (garantindo que `controller` não acessa `repository`, que `store` e `user` não dependem de `visit` e que `shared` e `config` não dependem das funcionalidades).
- **S5.3** Criar `Dockerfile` multi-stage enxuto em `api/` e adicionar o serviço da API ao `docker-compose.yml` da raiz.
  - `docker compose --profile app up` sobe banco e API, com o perfil `dev`; sem `--profile app`, sobe só o banco. O README destaca esse comando.
  - Primeiro ADMIN, só em `prod`: criado a partir de `ADMIN_NAME`, `ADMIN_EMAIL` e `ADMIN_PASSWORD` quando não existir nenhum. A senha nunca aparece em logs.
  - Sem nenhum ADMIN e sem as variáveis, ou se `ADMIN_EMAIL` já for de outro usuário, a aplicação falha na inicialização com mensagem clara.
- **S5.4** Configurar CI no GitHub Actions (`.github/workflows/api-ci.yml`) disparando apenas em mudanças em `api/**`, executando `./mvnw verify` com Java 25 e Testcontainers. Será validado no primeiro push.
- **S5.5** Organizar a documentação para o monorepo.
  - `README.md` da raiz: visão do produto, diagrama com API, painel e ML (os dois últimos "em breve"), como subir e links para cada parte.
  - `api/README.md`: stack, como rodar, credenciais de teste, diagrama de arquitetura em Mermaid, endpoints, regras de negócio, ADRs, prints do Swagger, testes e seção "Ideias futuras".
  - Exemplos de sucesso das visitas no Swagger coerentes com cada situação.
- **S5.6** Limitar tentativas de login, para conter ataques de força bruta (segurança).
  - Só falhas contam: até 5 por e-mail + IP e 30 por IP a cada 15 minutos. Acima disso, `429` com `Retry-After`. Um login correto zera a contagem do par e-mail + IP.
  - Usa o IP da conexão. O README explica que, atrás de um proxy, a confiança no `X-Forwarded-For` precisa ser configurada explicitamente.
  - Contagem em memória (Caffeine), com a limitação para múltiplas instâncias registrada em `docs/adr/0010-login-rate-limiting.md`.

### Revisão antes da publicação (v0.9.0)
Ajustes encontrados na revisão completa do projeto:

- Gestão de usuários só por um ADMIN ativo, sem risco de a plataforma ficar sem nenhum (regra 14), e log de quem alterou quem, só com os ids.
- Quebras de linha normalizadas com `.gitattributes` e `.gitignore` ampliado.
- CI também na `develop` e com disparo manual.
- README, ADRs e backlog revisados.

### Sprint 6 — Senhas e Versão 1.0.0
- **S6.1** Como usuário autenticado, quero trocar a minha senha informando a atual.
  - `PATCH /api/v1/auth/password`, para qualquer perfil ativo, retorna `204`. A nova senha segue as regras do cadastro.
  - Senha atual incorreta retorna `422` e conta no mesmo limite do login (S5.6): 5 falhas por e-mail + IP, somando os dois.
  - Nova senha igual à atual retorna `422` e não conta no limite, porque a senha atual informada estava correta.
  - Entre duas trocas simultâneas, vale a primeira; a outra retorna `422`.
  - Tokens já emitidos continuam válidos até expirar (ADR 0006).
- **S6.2** Como ADMIN, quero redefinir a senha de outro usuário.
  - `PATCH /api/v1/users/{id}/password` retorna `204`. Para a própria senha, `422`: vale a S6.1.
  - A nova senha segue as regras do cadastro. Também vale para usuário inativo, que continua inativo.
  - O log registra quem redefiniu e de quem, nunca a senha.
- **S6.3** Adicionar a licença MIT na raiz e mencioná-la no README e no `pom.xml`.
- **S6.4** Definir a versão 1.0.0 no `pom.xml` e criar o `CHANGELOG.md`.

### Sprint 7 — Painel web: fundação
- **S7.0** Ajustes na API para o painel (v1.1.0). Todos só acrescentam dados, sem quebrar o contrato.
  - **S7.0.1** Contrato OpenAPI fiel às respostas (campos obrigatórios ou nulos, formato real dos erros) e versionado em `api/openapi.json`, com teste que falha se ele estiver desatualizado.
  - **S7.0.2** `GET /api/v1/auth/me`: id, nome, e-mail e perfil do usuário logado, lidos do banco. Usuário inativo recebe `403`.
  - **S7.0.3** `GET /api/v1/promoters`, para SUPERVISOR e ADMIN: só id e nome, com paginação e busca por trecho do nome, sem diferenciar maiúsculas nem acentos. Sem o filtro `active`, só os ativos; com `active=false`, só os inativos.
  - **S7.0.4** Filtro `name` em `GET /api/v1/stores`, por trecho do nome, com o mesmo comportamento da busca de promotores.
  - **S7.0.5** Endereço, cidade e UF da loja nas respostas de visita.
  - **S7.0.6** Horário e autor do cancelamento e da não realização, o autor guardado pelo id. O cancelamento automático fica sem autor, e visitas antigas ficam sem esses dados.
- **S7.1** Projeto em `web/` com a stack, a estrutura de pastas, ESLint, Prettier, Vitest e um layout base.
- **S7.2** Cliente gerado a partir do OpenAPI, com script para regenerar, proxy do Vite e tratamento central de erros.
- **S7.3** Login, sessão, logout, rotas protegidas e menu por perfil. Cada perfil cai na sua tela inicial. Se o perfil mudar depois do login, a sessão é encerrada.
  - Rodapé do menu lateral com o nome do usuário logado, o perfil e o botão de sair.
  - Novo ícone do logo, ligado a visitas e localização (um pino com check ou o monograma "GV"), no lugar do check.
  - Fundo um pouco mais quente, próximo do tom do portfólio do autor, mantendo o contraste AA.
- **S7.4** CI do painel para mudanças em `web/` e em `api/openapi.json`. ADRs da stack, do armazenamento do token e da geração de tipos.

### Sprint 8 — Painel web: lojas e visitas (SUPERVISOR)
- **S8.0** API: voltar uma loja ao raio de check-in padrão, com `useDefaultCheckInRadius` no `PATCH /api/v1/stores/{id}`. Enviado junto com `checkInRadiusMeters`, retorna `400`. As respostas de loja passam a trazer `effectiveCheckInRadiusMeters`, o raio que vale de fato.
- **S8.1** Lojas, consulta: listagem com filtros (nome, cidade, região e situação) e paginação, guardados no endereço da página. As telas passam a ser carregadas sob demanda.
- **S8.1.1** API: os filtros de cidade e região em `GET /api/v1/stores` deixam de diferenciar acentos, como já acontece com as maiúsculas. Continuam exigindo o nome completo.
- **S8.2** Aviso 5 minutos antes de a sessão expirar, sem bloquear a tela.
- **S8.3** Lojas, cadastro e edição: raio próprio ou padrão, desativação (mostrando quantas visitas foram canceladas) e reativação. Mapa com a localização e a atribuição do OpenStreetMap; a tela funciona sem ele.
- **S8.3.1** API: `GET /api/v1/settings/check-in`, para SUPERVISOR e ADMIN, com o raio de check-in padrão e os limites do raio por loja. O painel passa a usar esses valores no mapa e na validação.
- **S8.4** Visitas, consulta: listagem com filtros (período, promotor, loja e situação) e paginação, com a opção de incluir promotores inativos.
- **S8.4.1** API: `GET /api/v1/promoters/{id}`, para SUPERVISOR e ADMIN, com id, nome e se está ativo; quem não é promotor responde `404`. No painel, o filtro de visitas mostra o nome do promotor e da loja ao recarregar ou abrir um link, e ganha a opção de incluir lojas inativas.
- **S8.5** Agendamento com loja, promotor, data, observações e checklist, com as mensagens de erro da API.
- **S8.5.1** API: as recusas do agendamento informam em `errors` o campo que as causou, sem mudar status nem mensagens, para o painel mostrar cada erro junto do campo.
  - `scheduledDate`: data passada ou a mais de 1 ano (`422`) e visita já existente na data (`409`).
  - `storeId`: loja inativa (`422`) ou inexistente (`404`).
  - `promoterId`: promotor inativo ou usuário que não é promotor (`422`) e promotor inexistente (`404`).
- **S8.6** Detalhe da visita: dados, linha do tempo, checklist, pendências e ações (cancelar, marcar como não realizada e encerrar).
  - Autor do cancelamento e da não realização: "Você", "Outro supervisor" ou "Sistema", no cancelamento automático. O ADMIN vê "Um supervisor" no lugar dos dois primeiros. Registros anteriores à v1.1.0 aparecem como "Não informado".
- O ADMIN só consulta lojas e visitas: as ações aparecem apenas para o SUPERVISOR.
- **Encerramento:** versão 1.2.0 da API.

### Sprint 9 — Painel web: promotor no celular
- **S9.0** Teste da geolocalização no iPhone durante o desenvolvimento: `npm run dev:celular` abre o painel na rede local com HTTPS, com um certificado do mkcert criado por `npm run certificado`.
- **S9.1** Minhas visitas: hoje e semana. Abas no endereço (`?periodo=semana`), cartões com loja, endereço e situação, a semana agrupada por dia e o detalhe da visita só para leitura.
- **Ajustes do review técnico**, antes da S9.2 e nesta ordem:
  - **S9.1.1** API: `allowedActions` no detalhe e na listagem de visitas, calculadas no servidor para o usuário logado, com o dia de operação no fuso da API. O painel passa a decidir as ações por elas.
  - **S9.1.2** API: o check-in guarda a distância calculada (`checkInDistanceMeters`) e o raio aplicado, e a visita os devolve. O painel usa esses valores no detalhe. Visitas antigas, sem eles, continuam funcionando.
  - **S9.1.3** API: `dismissal.by` com id e nome, como em `closure.by`. A linha do tempo mostra o nome.
  - **S9.1.4** Painel: o ADMIN entra em `/visitas` até a S10.1.
  - **S9.1.5** Painel: o mesmo título no detalhe da visita para o supervisor e o promotor.
  - **S9.1.6** `.github/dependabot.yml` para Maven, npm e GitHub Actions.
- **S9.2** Check-in com a geolocalização do navegador, mostrando a distância quando a API recusar. Mensagens claras para permissão negada e GPS indisponível. Inclui uma seção de privacidade da localização: o que é coletado, para quê e por quanto tempo.
- **S9.3** Checklist durante a visita e check-out, com aviso de itens pendentes.
- **Encerramento:** versão 1.3.0 da API, com as mudanças das S9.1.1 a S9.1.3.

### Sprint 10 — Painel web: ADMIN e conta
- **S10.1** Usuários: listagem, cadastro, edição, desativação, reativação e redefinição de senha.
- **S10.2** Minha conta: troca da própria senha, para todos os perfis.
- **S10.3** Painel inicial do supervisor com as visitas do dia por situação.

### Sprint 11 — Painel web: entrega
- **S11.1** Dockerfile do painel (nginx sem root) e painel no docker compose: `--profile app` sobe banco, API e painel. O nginx envia uma política de segurança de conteúdo (CSP) e cabeçalhos de segurança. O endereço do provedor de mapas, com chave, é configurável para o deploy.
- **S11.2** Testes de ponta a ponta com Playwright: login, agendamento, check-in, checklist e check-out.
- **S11.3** `web/README.md` e atualização do README da raiz: selo do CI do painel, stack do painel, prints das telas e diagrama atualizado.
- **Encerramento:** primeira versão do painel, com tags prefixadas (`web-v1.0.0`). As tags `vX.Y.Z` continuam sendo as da API.

### Etapa futura — Deploy público
- Publicar a API em um ambiente acessível, com o perfil `demo`: Swagger liberado e dados fictícios, sem afrouxar o perfil `prod`. Hoje o Swagger é público somente no perfil `dev` (S1.3), e o seed é exclusivo dele (S1.4).
- O banco de produção precisa permitir as extensões `unaccent` e `pg_trgm`, criadas pela migration V12 (S7.0.4). Conferir isso antes de escolher a hospedagem.
- Usar um provedor de mapas com chave (S11.1): os servidores públicos do OpenStreetMap, usados pelo painel a partir da S8.3, limitam o uso.

---

## 5. Estratégia de Testes
- **Unitários (JUnit 5 + Mockito + AssertJ):** máquina de estados, cálculo de Haversine com coordenadas reais conhecidas, validações de data com `Clock` fixo e regras de negócio.
- **Integração (`@SpringBootTest` + `MockMvc` + Testcontainers `@ServiceConnection`):** todos os endpoints cobrindo caminho feliz, validação (`400`), autenticação (`401`), autorização (`403`), não encontrado (`404`), concorrência (`409`) e regra de negócio (`422`).
- **Arquitetura (ArchUnit):** isolamento entre camadas e funcionalidades, garantindo que `controller` não acessa `repository` e que `store` não depende de `visit` (S5.2).
- **Cobertura (JaCoCo, verificada no `./mvnw verify`):** 100% nas regras de negócio (pacotes `domain`) e mínimo de 80% no geral, excluindo DTOs, `*Application`, `config/` e exceções simples.
- **Nomes dos testes:** descrevem o comportamento esperado, ex.: `shouldRejectCheckInWhenPromoterIsOutsideRadius`.

---

## 6. Tarefas Futuras (pós-MVP)
- **Filtros recolhíveis na lista de visitas no celular:** a 375 px, os filtros ocupam a primeira tela inteira antes dos resultados.
- **CORS configurável por ambiente (no deploy do painel):** origens permitidas por variável de ambiente. Hoje o navegador bloqueia chamadas de outro domínio; em desenvolvimento, o proxy do Vite evita o problema.
