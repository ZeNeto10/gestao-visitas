# ADR 0011 — Stack do painel web e versões fixadas

- **Status:** Aceito
- **Data:** 2026-12-20

## Contexto

O painel atende três perfis: ADMIN e SUPERVISOR, que trabalham no computador com listas, filtros e formulários, e PROMOTER, que usa o celular em campo. Todas as telas exigem login, então não há conteúdo para buscadores nem ganho relevante em montar páginas no servidor.

As regras de negócio ficam na API. O painel precisa principalmente buscar dados, enviar formulários e mostrar erros com clareza.

## Decisão

Uma aplicação de página única (SPA), gerada como arquivos estáticos.

| Necessidade | Escolha |
|---|---|
| Interface | React com TypeScript em modo estrito |
| Build e servidor de desenvolvimento | Vite |
| Rotas | React Router |
| Dados da API | TanStack Query, com o cliente do ADR 0013 |
| Formulários | React Hook Form com Zod |
| Estilo | Tailwind CSS, com as cores do projeto definidas em um só lugar |
| Mapa | Leaflet, com imagens do OpenStreetMap |
| Testes | Vitest, Testing Library e MSW, que simula a API na rede |
| Qualidade | ESLint, com regras de tipos e de acessibilidade, e Prettier |

O estado que vem da API fica no TanStack Query. A sessão é o único estado global próprio (ADR 0012), por isso não há Redux nem similar.

### Versões

As dependências têm versão exata no `package.json`, e o CI instala com `npm ci`. Uma atualização é sempre um commit visível, nunca um efeito colateral da instalação.

Três versões não são as mais recentes, de propósito:

| Ferramenta | Versão | Motivo | Quando atualizar |
|---|---|---|---|
| **TypeScript** | 5.9 | O `openapi-typescript` 7, que gera os tipos da API, declara suporte só ao TypeScript 5. O `typescript-eslint` 8 também ainda não aceita o 7. | Quando os dois aceitarem uma versão mais nova em comum |
| **ESLint** | 9 | O `eslint-plugin-jsx-a11y`, que confere a acessibilidade, declara suporte só até o 9. | Quando o plugin aceitar o 10 |
| **Node** | 24 | É a versão do ambiente de desenvolvimento, a mesma no `.nvmrc` e no CI. Só roda o build e os testes, e recebe correções até abril de 2028. O 26 já é LTS. | Antes de abril de 2028, junto com uma revisão das outras duas |

**O ESLint 9 não recebe mais manutenção.** O risco é aceito porque ele só roda no desenvolvimento e no CI, sobre o código do próprio projeto, e não faz parte do que vai para o navegador. Perder as regras de acessibilidade custaria mais.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **Next.js** | Renderiza no servidor, o que não traz ganho relevante para telas internas e exigiria manter um servidor Node em produção. |
| **Angular** | Traz tudo integrado, mas com mais estrutura do que um painel deste tamanho pede. |
| **Páginas geradas pela API** (Thymeleaf) | Dispensa um segundo projeto, mas a API deixaria de ser só API, e o mapa, o checklist e o uso no celular pedem mais interação. |
| **React Leaflet** | Evitaria escrever a ligação entre o React e o Leaflet, mas a licença dele, a Hippocratic 2.1, restringe o uso e não é reconhecida como código aberto, o que não combina com um projeto MIT. O painel tem um só componente de mapa. |
| **TypeScript ou ESLint mais novos, ignorando a incompatibilidade** (`--legacy-peer-deps`) | Esconderia também outros conflitos e deixaria o gerador de tipos e o lint em uma combinação que os autores não testam. |
| **ESLint 10 sem o plugin de acessibilidade** | A conferência passaria a depender só de revisão manual. |
| **Biome** no lugar de ESLint e Prettier | Mais rápido, mas exigiria refazer as regras de tipos, de acessibilidade e de dependência entre pastas que o projeto já usa. |

## Consequências

**Positivas**
- A publicação é só de arquivos estáticos.
- Erros de tipo, de acessibilidade e de dependência entre pastas falham o build.
- Quem clona o projeto e o CI usam exatamente as mesmas dependências.

**Negativas**
- O navegador baixa o JavaScript antes de mostrar a primeira tela. Para reduzir isso, cada tela é carregada sob demanda, e o mapa, só nas telas que o usam.
- As atualizações, inclusive as de segurança, dependem de alguém fazê-las.
- As versões presas precisam ser revistas de tempos em tempos. A migração do ESLint está nas ideias futuras do painel.
- São muitas bibliotecas pequenas, cada uma com o próprio ritmo de versões.
