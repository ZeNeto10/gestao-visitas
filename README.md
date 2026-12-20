# Gestão de Visitas

[![API CI](https://github.com/ZeNeto10/gestao-visitas/actions/workflows/api-ci.yml/badge.svg?branch=main)](https://github.com/ZeNeto10/gestao-visitas/actions/workflows/api-ci.yml)

Empresas com promotores em campo precisam saber se cada visita aconteceu de fato, na loja certa e no dia certo. Este produto cobre esse ciclo:

1. O **supervisor** cadastra as lojas e agenda as visitas.
2. O **promotor** faz check-in na loja, com a distância validada pela localização, preenche o checklist e faz check-out.
3. O **supervisor** acompanha a execução: visitas concluídas, pendentes, canceladas e não realizadas.

> **Em desenvolvimento.** A API já cobre todo o ciclo da visita. O painel web e o serviço de ML vêm depois.

## Como as partes se encaixam

```mermaid
flowchart LR
    people([Supervisores e promotores]) -.-> web["Painel web<br/>React<br/><i>em breve</i>"]
    web -.-> api["API<br/>Java e Spring Boot"]
    api --> db[(PostgreSQL)]
    api -.-> ml["Previsão de risco de visitas<br/>Python e ML<br/><i>em breve</i>"]

    classDef soon stroke-dasharray: 5 5
    class web,ml soon
```

| Parte | Situação | Onde |
|---|---|---|
| **API** | Disponível | [api/](api/README.md) |
| **Painel web** (React) | Em breve | — |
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
- [Decisões de arquitetura](docs/adr/): o contexto e os motivos de cada escolha.
- [Backlog](docs/BACKLOG.md): planejamento por sprint.
