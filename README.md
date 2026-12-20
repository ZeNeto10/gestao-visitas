# Gestão de Visitas

[![API CI](https://github.com/ZeNeto10/gestao-visitas/actions/workflows/api-ci.yml/badge.svg?branch=main)](https://github.com/ZeNeto10/gestao-visitas/actions/workflows/api-ci.yml)

Empresas com promotores em campo precisam saber se cada visita aconteceu de fato, na loja certa e no dia certo. Este produto cobre esse ciclo:

1. O **supervisor** cadastra as lojas e agenda as visitas.
2. O **promotor** faz check-in na loja, com a distância validada pela localização, preenche o checklist e faz check-out.
3. O **supervisor** acompanha a execução: visitas concluídas, pendentes, canceladas e não realizadas.

> **A API está na versão 1.2.0** e cobre todo o ciclo da visita. O painel web está em construção, e o serviço de ML vem depois.

**Stack da API:** Java 25, Spring Boot 4.2, Spring Security (JWT), Spring Data JPA, PostgreSQL 16, Flyway, Testcontainers, Docker e GitHub Actions.

## Destaques técnicos

- **Presença validada no servidor.** O check-in calcula a distância até a loja e só é aceito dentro do raio dela. Se for recusado, a resposta diz a que distância o promotor está.
- **Regras que valem com requisições simultâneas.** Os testes de concorrência usam transações reais no PostgreSQL: uma só termina depois que a outra está comprovadamente esperando ([ADR 0008](docs/adr/0008-concurrency-control.md)).
- **Segurança além do login.** JWT assinado com RS256, limite de tentativas de login e conferência no banco antes das ações críticas, porque um token continua válido depois da desativação ([ADR 0006](docs/adr/0006-jwt-stateless-auth.md)).
- **Mais de 700 testes, com 100% de cobertura** de linhas e branches no código medido. O ArchUnit também falha o build se uma funcionalidade depender de outra que não deveria.
- **Swagger conferido por testes.** Cada erro documentado tem um exemplo completo, e boa parte deles é comparada com a resposta real da API.

Um check-in recusado a 250 m da loja:

<img src="docs/images/swagger-check-in.png" width="640" alt="Requisição de check-in no Swagger com a resposta 422, que informa a distância até a loja">

## Como as partes se encaixam

```mermaid
flowchart LR
    people([Supervisores e promotores]) -.-> web["Painel web<br/>React<br/><i>em construção</i>"]
    web -.-> api["API<br/>Java e Spring Boot"]
    api --> db[(PostgreSQL)]
    api -.-> ml["Previsão de risco de visitas<br/>Python e ML<br/><i>em breve</i>"]

    classDef soon stroke-dasharray: 5 5
    class web,ml soon
```

| Parte | Situação | Onde |
|---|---|---|
| **API** | Disponível | [api/](api/README.md) |
| **Painel web** (React) | Em construção | [web/](web/README.md) |
| **Previsão de risco de visitas** (Python e ML) | Em breve | [Contrato proposto](docs/adr/0009-ml-risk-predictor-port.md) |

## Como rodar

Com o Docker instalado, **um comando sobe tudo**, banco e API com dados de teste:

```bash
cp .env.example .env                 # só na primeira vez
docker compose --profile app up
```

Abra o Swagger em <http://localhost:8080/swagger-ui.html> e entre com um dos [usuários de teste](api/README.md#credenciais-de-teste).

A primeira vez demora mais, porque a imagem da API é construída. Depois de mudar o código, acrescente `--build`. Para parar e remover os containers, sem apagar os dados, use `docker compose --profile app down`.

Para desenvolver a API com o Maven, suba só o banco com `docker compose up -d` e siga o [README da API](api/README.md#como-rodar).

## Documentação

- [API](api/README.md): endpoints, regras de negócio, configuração e testes.
- [Painel web](web/README.md): como rodar e estrutura do projeto.
- [Decisões de arquitetura](docs/adr/): o contexto e os motivos de cada escolha.
- [Backlog](docs/BACKLOG.md): planejamento por sprint.
- [Changelog](CHANGELOG.md): o que mudou em cada versão.

## Versões

A API segue o [versionamento semântico](https://semver.org/lang/pt-BR/), com tags `vX.Y.Z` (ex.: `v1.2.0`), e o [CHANGELOG](CHANGELOG.md) registra cada versão. O painel web ainda não tem versão: suas mudanças ficam em "Não lançado". A partir da Sprint 11, ele terá tags próprias, com o prefixo `web-` (ex.: `web-v1.0.0`), e as tags da API continuam como estão.

## Licença

[MIT](LICENSE). As coordenadas das lojas de teste vêm do OpenStreetMap e seguem a [licença ODbL](api/README.md#lojas-de-teste).
