# Painel web

Painel da [Gestão de Visitas](../README.md) em React e TypeScript. Está em construção: por enquanto, há só a base do projeto e o layout. O planejamento está no [backlog](../docs/BACKLOG.md).

## Como rodar

Requer o Node 24 (`nvm use` lê a versão do `.nvmrc`). Em `web/`:

```bash
npm ci
npm run dev
```

O painel abre em <http://localhost:5173>.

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

## Ideias futuras

- Migrar para o ESLint 10 quando o `eslint-plugin-jsx-a11y`, o plugin de acessibilidade, der suporte. A versão 9 não recebe mais manutenção.
