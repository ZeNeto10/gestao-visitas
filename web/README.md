# Painel web

Painel da [Gestão de Visitas](../README.md) em React e TypeScript. Está em construção: por enquanto, há só a base do projeto e o layout. O planejamento está no [backlog](../docs/BACKLOG.md).

## Como rodar

Requer o Node 24 (`nvm use` lê a versão do `.nvmrc`). Em `web/`:

```bash
npm ci
npm run dev
```

O painel abre em <http://localhost:5173> e repassa as chamadas `/api` para a API em <http://localhost:8080>. Para usar outro endereço, defina `API_URL`, por exemplo `API_URL=http://localhost:9090 npm run dev`. A API sobe com `docker compose --profile app up`, na [raiz do projeto](../README.md#como-rodar).

| Comando              | O que faz                                                                                                |
| -------------------- | -------------------------------------------------------------------------------------------------------- |
| `npm run build`      | Confere os tipos e o lint e gera a versão de produção em `dist/`. Falha se houver qualquer erro ou aviso |
| `npm test`           | Roda os testes e confere a cobertura mínima                                                              |
| `npm run test:watch` | Roda os testes a cada mudança                                                                            |
| `npm run lint`       | ESLint, com regras de acessibilidade e de dependência entre pastas                                       |
| `npm run format`     | Formata o código com o Prettier                                                                          |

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
| Regra de negócio, conflito ou item não encontrado          | `rejected`           | A mensagem da API                          |
| Sem conexão                                                | `network`            | Aviso para verificar a conexão             |
| Erro do servidor, ou resposta sem corpo ou fora do formato | `unexpected`         | Uma mensagem geral, sem detalhes técnicos  |

## Ideias futuras

- Migrar para o ESLint 10 quando o `eslint-plugin-jsx-a11y`, o plugin de acessibilidade, der suporte. A versão 9 não recebe mais manutenção.
