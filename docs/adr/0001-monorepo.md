# ADR 0001 — Monorepo com API, painel web e serviço de ML

- **Status:** Aceito
- **Data:** 2026-12-09

## Contexto

O produto Gestão de Visitas tem três componentes com stacks e ciclos de vida diferentes:

- **API REST** (Java 25, Spring Boot 4.2): regras de negócio, autenticação e persistência.
- **Painel web** (React): interface para supervisores.
- **Serviço de previsão de risco** (Python/ML): estima a chance de uma visita não acontecer.

Os três evoluem juntos: um campo novo em `Visit` afeta o contrato da API, a tela do painel e as features do modelo. O projeto tem um único mantenedor e é um portfólio público, então a navegação e o histórico precisam ser simples de entender.

## Decisão

Usar um **único repositório Git** (`gestao-visitas/`), com um diretório de primeiro nível por componente:

```text
gestao-visitas/
├── api/                 # API Spring Boot (build Maven próprio, wrapper em api/mvnw)
├── <painel>/            # React, quando for iniciado
├── <ml>/                # Python, quando for iniciado
├── docs/                # Backlog e ADRs, compartilhados entre os componentes
├── docker-compose.yml   # Infraestrutura local compartilhada (PostgreSQL 16.16)
└── .github/workflows/   # Um workflow por componente
```

- Cada componente é **autônomo no build**: nada de build agregador na raiz. A API compila e testa só com `cd api && ./mvnw verify`.
- O **CI é filtrado por path**: cada workflow dispara só quando o diretório dele muda (ex.: `api-ci.yml` com `paths: ['api/**']`, previsto na S5.4).
- A integração entre a API e o serviço de ML acontece por uma porta no domínio (`VisitRiskPredictor`, S5.1). Os componentes não compartilham código.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **Polyrepo** (um repositório por componente) | Mudanças que cruzam componentes exigiriam PRs coordenados e versionamento de contrato desde o primeiro dia. É custo desproporcional para um mantenedor e dificulta mostrar o produto completo no portfólio. |
| **Monorepo com ferramenta de build unificada** (Nx, Bazel, Gradle multi-linguagem) | Resolve problemas de escala (cache distribuído, grafo de dependências) que o projeto não tem. Acrescenta uma ferramenta a aprender e manter sem ganho proporcional. |
| **Git submodules** | Mantém o custo de coordenação do polyrepo e acrescenta fricção operacional (`submodule update`, ponteiros desatualizados). |

## Consequências

**Positivas**
- Mudanças que cruzam componentes ficam em um único commit ou PR, com histórico atômico.
- `docs/`, ADRs e `docker-compose.yml` ficam no mesmo lugar para todos os componentes.
- Quem avalia o portfólio vê o produto inteiro em um só lugar.
- O CI filtrado por path evita rodar a suíte Java (com Testcontainers) quando só o painel muda.

**Negativas**
- O histórico do Git mistura componentes. É preciso disciplina no escopo dos commits (`feat(api):`, `feat(web):` etc.).
- Os filtros de path precisam de manutenção: uma mudança em um arquivo compartilhado (ex.: `docker-compose.yml`) pode exigir disparo manual dos workflows afetados.
- Permissões e releases são por repositório. Não dá para dar acesso só a um componente nem versionar componentes de forma independente via tags sem adotar uma convenção (ex.: `api-v1.2.0`).
