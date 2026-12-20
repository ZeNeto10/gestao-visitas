# ADR 0002 — Organização do código por funcionalidade (package by feature)

- **Status:** Aceito
- **Data:** 2026-12-09

## Contexto

A API tem quatro áreas de negócio bem delimitadas: autenticação, usuários, lojas e visitas (com checklist). A organização tradicional por camada (`controller/`, `service/`, `repository/` na raiz) espalha cada funcionalidade por vários pacotes. Com isso, as classes precisam ser `public` para se enxergarem, e nada impede, por exemplo, que lojas passem a depender de visitas.

## Decisão

Organizar a API em **pacotes por funcionalidade** sob `br.com.zeneto.api`:

```text
br.com.zeneto.api
├── config/   # Segurança, OpenAPI, Clock/ZoneId (transversal)
├── shared/   # Exceções de domínio e GlobalExceptionHandler (transversal)
├── auth/     # Login e JWT
├── user/     # Gestão de usuários
├── store/    # Gestão de lojas
└── visit/    # Visitas e checklist
```

Dentro de cada funcionalidade, os subpacotes são `controller`, `service`, `repository`, `domain`, `dto` e `mapper`.

Regras associadas:

- **`ChecklistItem` faz parte do agregado `Visit`.** Ele fica em `visit/domain`, não tem repository próprio e só é alterado por meio de `Visit`, que é a raiz do agregado. Isso mantém em um só lugar a regra que marca a visita como concluída com pendências no check-out (regra 7) e coloca o checklist sob o mesmo `@Version` (optimistic locking) da visita.
- **As dependências entre funcionalidades têm direção única:** `visit` pode depender de `store` e `user`, mas não o contrário. `config` e `shared` não dependem de nenhuma funcionalidade. Quando `store` ou `user` precisam acionar `visit` (S3.5), eles definem uma interface e `visit` a implementa.
- **Entidades JPA não saem da funcionalidade.** Os controllers recebem e devolvem `record`s de `dto`.
- **Controller não acessa repository.** O acesso passa sempre pelo service.
- **As regras de dependência são verificadas com ArchUnit** (S5.2): `DependencyRulesTest` falha o build se um `controller` acessar um `repository`, se `store` ou `user` dependerem de `visit`, ou se `shared` ou `config` dependerem de alguma funcionalidade, inclusive as que forem criadas depois.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **Package by layer** | Espalha cada funcionalidade por vários pacotes e obriga a tornar tudo `public`. Não deixa as fronteiras de domínio visíveis. |
| **Arquitetura hexagonal completa** (ports & adapters em todas as funcionalidades) | Exige interfaces e adapters para CRUDs simples (`store`, `user`) e acrescenta indireção sem ganho. A ideia de porta é aplicada só onde existe integração externa real: `VisitRiskPredictor` (S5.1). |
| **Spring Modulith** | Oferece verificação de módulos e eventos, mas acrescenta uma dependência e convenções próprias. O ArchUnit cobre as regras necessárias com menos acoplamento a framework. |
| **Módulos Maven separados por funcionalidade** | Isolamento forte em tempo de compilação, mas multiplica `pom.xml` e configuração de build para quatro funcionalidades pequenas. |

## Consequências

**Positivas**
- O que pertence a cada funcionalidade fica no pacote dela, o que facilita a navegação, a revisão e uma eventual extração para serviço.
- As fronteiras de dependência ficam explícitas e são verificadas no build (ArchUnit).
- O agregado `Visit` concentra as invariantes da execução da visita em um único ponto de consistência.

**Negativas**
- Spring Data e JPA exigem classes `public` para proxies e scanning, então a visibilidade de pacote do Java só protege parcialmente. Por isso a dependência de ArchUnit.
- Entre a criação das funcionalidades (Sprints 1–4) e a S5.2, as regras dependeram só de disciplina e code review.
- Funcionalidades transversais (ex.: auditoria) não têm lugar óbvio e precisam de decisão caso a caso (`shared/` ou nova funcionalidade).
