# Painel web

Painel da [Gestão de Visitas](../README.md) em React e TypeScript. Está em construção: por enquanto, há o login, o menu de cada perfil, as lojas (consulta, cadastro, edição e desativação) e as visitas (consulta, agendamento e detalhe, com cancelamento, não realização e encerramento), além das visitas de hoje e da semana do promotor. As outras telas do menu ainda estão vazias. O planejamento está no [backlog](../docs/BACKLOG.md).

## Como rodar

Requer o Node 24 (`nvm use` lê a versão do `.nvmrc`). Em `web/`:

```bash
npm ci
npm run dev
```

O painel abre em <http://localhost:5173> e repassa as chamadas `/api` para a API em <http://localhost:8080>. Para usar outro endereço, defina `API_URL`, por exemplo `API_URL=http://localhost:9090 npm run dev`. A API sobe com `docker compose --profile app up`, na [raiz do projeto](../README.md#como-rodar).

| Comando               | O que faz                                                                                                |
| --------------------- | -------------------------------------------------------------------------------------------------------- |
| `npm run dev:celular` | Abre o painel na rede local com HTTPS, para [testar no celular](#testar-no-celular)                      |
| `npm run build`       | Confere os tipos e o lint e gera a versão de produção em `dist/`. Falha se houver qualquer erro ou aviso |
| `npm test`            | Roda os testes e confere a cobertura mínima                                                              |
| `npm run test:watch`  | Roda os testes a cada mudança                                                                            |
| `npm run lint`        | ESLint, com regras de acessibilidade e de dependência entre pastas                                       |
| `npm run format`      | Formata o código com o Prettier                                                                          |

Para entrar, use um dos [usuários de exemplo](../api/README.md#credenciais-de-teste) do perfil `dev` da API.

## Testar no celular

O navegador só libera a localização em uma página segura: em HTTPS ou em `localhost`. Para o check-in, há três caminhos:

- **No computador:** no Chrome, abra as DevTools, depois **⋮ › More tools › Sensors**, e escolha uma posição em **Location**. Serve para o dia a dia, com `npm run dev`.
- **No iPhone:** `npm run dev:celular` abre o painel na rede local com HTTPS, usando um certificado criado na sua máquina pelo [mkcert](https://github.com/FiloSottile/mkcert). Siga os passos abaixo.
- **Em um Android com cabo:** `adb reverse tcp:5173 tcp:5173` faz o celular abrir `http://localhost:5173`, sem certificado.

Para o iPhone, uma vez só:

1. Instale o mkcert e crie a autoridade de certificação local: `brew install mkcert` e `mkcert -install`.
2. Em `web/`, rode `npm run certificado`. Ele cria o certificado em `web/.certs/`, que fica fora do Git, para o nome do Mac na rede e para o IP dele, e mostra onde está o `rootCA.pem`.
3. Envie o `rootCA.pem` para o iPhone, por exemplo por AirDrop, e instale o perfil em **Ajustes › Geral › VPN e Gerenciamento de Dispositivos**.
4. Libere a confiança em **Ajustes › Geral › Sobre › Ajustes de Confiança de Certificados**.

Nunca envie o `rootCA-key.pem`: com ele, qualquer pessoa cria certificados em que o seu iPhone confia. Para desfazer tudo, remova o perfil no iPhone e rode `mkcert -uninstall` no Mac.

A cada teste, com o iPhone na mesma rede Wi-Fi do Mac:

1. Rode `npm run dev:celular`. Na primeira vez, o macOS pode pedir para liberar conexões de entrada para o Node.
2. Abra `https://<nome-do-mac>.local:5173` no Safari. O comando `npm run certificado` mostra o endereço exato.
3. Se o Safari não pedir a localização, confira **Ajustes › Privacidade e Segurança › Serviços de Localização › Sites do Safari**.

O modo celular deixa o painel acessível a qualquer aparelho da rede. Use-o só em uma rede de confiança e pare o servidor ao terminar. Se o IP do Mac mudar, o nome `.local` continua valendo; para usar o novo IP, rode `npm run certificado` de novo.

Para testar um check-in de verdade, cadastre uma loja na sua posição e agende uma visita para hoje. Dentro de casa, o GPS costuma ter precisão de 20 a 60 m.

## Estrutura

```text
src/
├── app/         # rotas, layout e tema
├── shared/      # componentes e utilitários usados por várias telas
├── features/    # uma pasta por funcionalidade
│   ├── auth/        # login e sessão
│   ├── stores/      # lojas
│   ├── visits/      # agendamento e acompanhamento de visitas
│   ├── execution/   # check-in, checklist e check-out
│   └── users/       # usuários
└── test/        # configuração dos testes
```

`app` usa `features` e `shared`, e `features` usam `shared`. O lint recusa o sentido contrário.

Cada tela é baixada só quando alguém com permissão a abre (`src/app/lazyPages.ts`). Os filtros e a página das listas ficam no endereço, então sobrevivem ao recarregar, ao botão "voltar" e ao envio do link.

## Mapa

O cadastro e a edição de lojas mostram a posição e o raio de check-in em um mapa do Leaflet. Ele é um apoio: tudo também se faz pelos campos, inclusive por teclado, e a tela continua funcionando se o mapa não carregar.

O detalhe da visita usa o mesmo mapa, só para ver, com o ponto do check-in. O raio e a distância até a loja também aparecem em texto. O painel calcula a distância com a mesma fórmula da API e com a posição atual do cadastro da loja.

O raio padrão e os limites do raio por loja vêm de `GET /api/v1/settings/check-in`. Se essa consulta falhar, o círculo não aparece, e quem confere o raio é a API, ao salvar.

As imagens vêm dos servidores públicos do OpenStreetMap, sem chave de acesso. O navegador de quem abre a tela faz pedidos a eles, que veem o endereço IP e a região do mapa consultada. O uso desses servidores tem [limites](https://operations.osmfoundation.org/policies/tiles/), e a atribuição no canto do mapa é obrigatória.

## Comunicação com a API

Os tipos de todos os endpoints são gerados a partir do contrato versionado em [`api/openapi.json`](../api/openapi.json). Depois de uma mudança no contrato, rode `npm run api:generate` e faça o commit do `src/shared/api/schema.d.ts`. A API não precisa estar rodando.

As chamadas passam por `request(api.GET(...))`, em `src/shared/api/client.ts`, que devolve os dados ou lança um `ApiError` com a mensagem em português. O lint recusa o uso direto de `fetch`.

| Situação                                                   | `kind`               | O que traz                                 |
| ---------------------------------------------------------- | -------------------- | ------------------------------------------ |
| Campos inválidos (400)                                     | `validation`         | A mensagem de cada campo, em `fieldErrors` |
| E-mail ou senha incorretos (401)                           | `invalidCredentials` | A mensagem da API                          |
| Token inválido ou expirado (401)                           | `sessionExpired`     | Pedido para entrar de novo                 |
| Sem permissão ou usuário desativado (403)                  | `forbidden`          | A mensagem da API                          |
| Tentativas demais (429)                                    | `rateLimited`        | O tempo de espera do `Retry-After`         |
| Item alterado por outra pessoa ao mesmo tempo (409)        | `outdated`           | A mensagem da API                          |
| Regra de negócio, conflito ou item não encontrado          | `rejected`           | A mensagem da API                          |
| Sem conexão                                                | `network`            | Aviso para verificar a conexão             |
| Erro do servidor, ou resposta sem corpo ou fora do formato | `unexpected`         | Uma mensagem geral, sem detalhes técnicos  |

## Sessão e permissões

- O token fica em memória e no `sessionStorage`, para a sessão continuar depois de recarregar a página. Ele nunca vai para o `localStorage`, e cada aba tem a própria sessão.
- A sessão termina quando a pessoa sai, quando o token expira ou quando a API o recusa. Os dados carregados são descartados. Se a sessão terminou sozinha, o login explica o motivo e, depois dele, a pessoa volta à tela em que estava, se o perfil puder abri-la.
- Nos últimos 5 minutos, um aviso no topo mostra quanto tempo falta. Ele não renova a sessão, porque a API não tem refresh token.
- O perfil vem do token. O painel o compara com o de `GET /api/v1/auth/me` ao abrir e ao voltar para a aba, no máximo uma vez a cada 30 segundos, e encerra a sessão se o perfil tiver mudado ou se a pessoa tiver sido desativada.
- As telas de cada perfil estão em `src/app/access.ts`, que define o menu, a tela inicial e o acesso às rotas. A permissão de verdade é sempre a da API.

| Perfil       | Tela inicial      | Menu                     |
| ------------ | ----------------- | ------------------------ |
| `ADMIN`      | `/usuarios`       | Usuários, Visitas, Lojas |
| `SUPERVISOR` | `/visitas`        | Visitas, Lojas           |
| `PROMOTER`   | `/minhas-visitas` | Minhas visitas           |

## CI

O [workflow do painel](../.github/workflows/web-ci.yml) confere os tipos gerados, a formatação, os testes com a cobertura, o lint e o build. Ele roda a cada mudança em `web/` ou em `api/openapi.json` na `main`, na `develop` ou em um pull request, e também pode ser disparado manualmente.

Se a conferência dos tipos falhar, rode `npm run api:generate` e faça o commit do resultado. `npm run api:check` faz a mesma conferência localmente.

## Decisões de arquitetura (ADRs)

| ADR                                             | Decisão                           |
| ----------------------------------------------- | --------------------------------- |
| [0011](../docs/adr/0011-web-stack.md)           | Stack do painel e versões fixadas |
| [0012](../docs/adr/0012-web-session-storage.md) | Sessão e armazenamento do token   |
| [0013](../docs/adr/0013-generated-api-types.md) | Tipos gerados do contrato da API  |

## Ideias futuras

- Marcar o dia de hoje em Minhas visitas com a data de operação da API, e não com a do navegador. Hoje o rótulo "· hoje" usa o relógio e o fuso do aparelho; as ações já seguem a API ([ADR 0014](../docs/adr/0014-allowed-actions.md)).
- Guardar rascunhos dos formulários, para não perder o que foi digitado quando a sessão expira.
- Definir uma política de segurança de conteúdo (CSP) no servidor do painel, para reduzir o risco de roubo do token por um script malicioso ([ADR 0012](../docs/adr/0012-web-session-storage.md)).
- Migrar para o ESLint 10 quando o `eslint-plugin-jsx-a11y`, o plugin de acessibilidade, der suporte. A versão 9 não recebe mais manutenção ([ADR 0011](../docs/adr/0011-web-stack.md)).
