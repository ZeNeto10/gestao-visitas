# Changelog

Mudanças relevantes do projeto. O formato segue o [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/), e as versões seguem o [versionamento semântico](https://semver.org/lang/pt-BR/). Por enquanto, a versão do repositório é a da API, a única parte publicada.

## [Não lançado]

### Adicionado
- API: o check-in registra a distância calculada e o raio aplicado, e a visita os devolve em `checkIn.distanceMeters` e `checkIn.radiusMeters`. Nas visitas iniciadas antes, os dois vêm nulos. O painel mostra esses valores no detalhe, sem calcular a distância.
- API: as respostas de visita trazem `allowedActions`, com as ações que o usuário autenticado pode executar agora, calculadas com o dia no fuso da operação. O painel passa a mostrar só essas ações.
- Teste do painel no iPhone durante o desenvolvimento, com `npm run dev:celular`: rede local e HTTPS, para o navegador liberar a localização.
- Minhas visitas no painel, para o PROMOTOR no celular: as de hoje e as da semana agrupadas por dia, com o detalhe de cada uma.

## [1.2.0] - 2026-12-20

### Adicionado
- Base do painel web em `web/`: React, TypeScript, layout e testes.
- Cliente da API no painel, com tipos gerados do contrato OpenAPI e mensagens de erro em português.
- Login no painel, com sessão, saída, menu e tela inicial de cada perfil.
- Consulta de lojas no painel, com filtros e paginação, para ADMIN e SUPERVISOR.
- Cadastro, edição, desativação e reativação de lojas no painel, para o SUPERVISOR, com a posição e o raio de check-in no mapa.
- Consulta de visitas no painel, com filtros por período, promotor, loja e situação, inclusive promotores e lojas inativos, para ADMIN e SUPERVISOR.
- Agendamento de visitas no painel, com loja, promotor, data, observações e checklist, para o SUPERVISOR.
- Detalhe da visita no painel, com linha do tempo, checklist, pendências e mapa do check-in, para ADMIN e SUPERVISOR. O SUPERVISOR também cancela, marca como não realizada e encerra.
- Aviso no painel 5 minutos antes de a sessão expirar.
- CI do painel, que também confere se os tipos gerados acompanham o contrato da API.
- Opção de voltar uma loja ao raio de check-in padrão, com `useDefaultCheckInRadius` em `PATCH /api/v1/stores/{id}`.
- Campo que causou a recusa, em `errors`, nos erros `404`, `409` e `422` de `POST /api/v1/visits`. Os status e as mensagens não mudam.
- Consulta de um promotor pelo id em `GET /api/v1/promoters/{id}`, com nome e se está ativo, para ADMIN e SUPERVISOR.
- Consulta do raio de check-in padrão e dos limites do raio próprio em `GET /api/v1/settings/check-in`, para ADMIN e SUPERVISOR.
- Raio de check-in que vale para a loja, próprio ou padrão, em `effectiveCheckInRadiusMeters` nas respostas de loja.

### Alterado
- Os filtros de cidade e região em `GET /api/v1/stores` não diferenciam mais acentos: "sao paulo" encontra "São Paulo". Continuam exigindo o nome completo.

## [1.1.0] - 2026-12-20

### Adicionado
- Horário e id do autor do cancelamento e da não realização, em `dismissal`, no detalhe da visita. O cancelamento automático fica sem autor, e as visitas anteriores a esta versão ficam sem os dois.
- Endereço, cidade e UF da loja nas respostas de visita.
- Busca de lojas por trecho do nome, sem diferenciar maiúsculas nem acentos, com o filtro `name` em `GET /api/v1/stores`.
- Lista de promotores em `GET /api/v1/promoters`, só com id e nome e com a mesma busca, para ADMIN e SUPERVISOR.
- Consulta do usuário logado em `GET /api/v1/auth/me`.
- Contrato OpenAPI versionado em `api/openapi.json`, conferido por teste.

### Corrigido
- O OpenAPI agora descreve os campos das respostas como obrigatórios ou nulos, e os erros com `timestamp` e `errors`, como a API responde.

## [1.0.0] - 2026-12-20

### Adicionado
- Troca da própria senha em `PATCH /api/v1/auth/password`, para qualquer perfil, com a confirmação da senha atual.
- Redefinição da senha de outro usuário pelo ADMIN em `PATCH /api/v1/users/{id}/password`.
- Licença MIT.

### Alterado
- A mensagem do `429` passou a ser "Muitas tentativas. Aguarde e tente novamente.", a mesma no login e na troca de senha.

### Corrigido
- O build da imagem Docker não baixa mais o Maven a cada execução, o que falhava quando o Maven Central limitava os downloads. As dependências ficam em cache no CI, e os downloads interrompidos são repetidos.

### Segurança
- Senhas atuais incorretas na troca contam no mesmo limite de tentativas do login, para que um token roubado não dê tentativas extras.

## [0.9.0] - 2026-12-19

Primeira versão, com o ciclo completo da visita.

### Adicionado
- **Usuários:** cadastro, listagem, edição, desativação e reativação pelo ADMIN, com os perfis ADMIN, SUPERVISOR e PROMOTER.
- **Lojas:** cadastro, edição, desativação e listagem com filtros por cidade, região e situação. Cada loja pode ter o próprio raio de check-in.
- **Agendamento:** visitas com checklist, listagem com filtros e consulta das visitas do dia e da semana pelo promotor.
- **Execução:** check-in validado pela distância até a loja, marcação do checklist e check-out, com registro dos itens pendentes.
- **Acompanhamento:** cancelamento, registro de visita não realizada e encerramento, pelo supervisor, de visitas sem check-out.
- **Cancelamento automático** das visitas futuras ao desativar uma loja ou um promotor.
- **Erros** no formato `application/problem+json`, com mensagens em português.
- **Documentação** no Swagger, com exemplos conferidos por testes, e decisões de arquitetura em ADRs.
- **Ambiente:** banco e API com um único comando do Docker Compose, dados de teste no perfil `dev` e criação do primeiro ADMIN em produção por variáveis de ambiente.
- **CI** no GitHub Actions, com testes, cobertura mínima e build da imagem.
- **Contrato proposto** para o futuro serviço de previsão de risco de visitas.

### Segurança
- Autenticação com JWT assinado com RS256 e permissões por perfil.
- Limite de tentativas de login por e-mail + IP e por IP.
- Conferência no banco de que o usuário continua ativo antes do check-in, do checklist, do check-out e da gestão de usuários, mesmo com um token ainda válido.
- A plataforma nunca fica sem um ADMIN ativo, mesmo com requisições simultâneas.

[Não lançado]: https://github.com/ZeNeto10/gestao-visitas/compare/v1.2.0...develop
[1.2.0]: https://github.com/ZeNeto10/gestao-visitas/compare/v1.1.0...v1.2.0
[1.1.0]: https://github.com/ZeNeto10/gestao-visitas/compare/v1.0.0...v1.1.0
[1.0.0]: https://github.com/ZeNeto10/gestao-visitas/compare/v0.9.0...v1.0.0
[0.9.0]: https://github.com/ZeNeto10/gestao-visitas/releases/tag/v0.9.0
