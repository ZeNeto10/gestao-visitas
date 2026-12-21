# ADR 0014 — Ações permitidas calculadas pela API

- **Status:** Aceito
- **Data:** 2026-12-20

## Contexto

O painel mostra um botão para cada ação possível na visita: check-in, checklist e check-out para o promotor, e cancelar, marcar como não realizada e encerrar para o supervisor. Até a versão 1.2.0, ele decidia isso sozinho, repetindo a máquina de estados da visita e calculando "hoje" no fuso do navegador.

Essa cópia diverge da API em dois casos:

- **Fuso.** Um supervisor ou promotor em outro fuso, ou com o relógio errado, veria um botão que a API recusa ou deixaria de ver um que ela aceita. O "dia" da operação é o do `APP_TIME_ZONE_ID`, configurado no servidor.
- **Evolução.** Uma regra nova na API, como um prazo para o check-out, obrigaria a mudar o painel junto, e nada avisaria se ele ficasse para trás.

## Decisão

Toda resposta de visita, no detalhe e nas listagens, traz **`allowedActions`**: as ações que **o usuário autenticado** pode executar agora.

- **No domínio.** `Visit.allowedActionsFor(viewer, today)` aplica as mesmas condições das próprias ações: situação, data no fuso da operação, perfil e, para o promotor, se a visita é dele. Um teste confere, para cada situação e data, que uma ação aparece **se e somente se** executá-la dá certo.
- **Perfil do token.** É o mesmo perfil que a configuração de segurança confere. Cada ação tem um único perfil (`VisitAction.performedBy`); o ADMIN só consulta e não recebe nenhuma.
- **O painel não deduz ações.** Ele mostra os botões de `allowedActions` e, ao executar, continua tratando a resposta da API.

**O que fica de fora.** A lista não considera o que depende de outros dados ou do momento da ação: a distância até a loja, outra visita do promotor em andamento e um usuário desativado depois do login. Nesses casos a ação aparece, e a recusa da API explica o motivo. Considerar a outra visita em andamento custaria uma consulta a mais e esconderia o botão sem explicação.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **Painel deduz as ações** (situação de antes) | Repete regras do domínio e usa o fuso do navegador. |
| **Mostrar sempre todos os botões da situação** | Simples, mas o promotor veria "Fazer check-in" em visitas de outros dias, só para receber uma recusa. |
| **Data de operação em `/settings`** | Resolve o fuso, mas o painel continuaria repetindo as regras. |
| **Links hipermídia (HAL, HATEOAS)** | Descreveriam também o método e o caminho, mas exigem outro formato de resposta para um único cliente que já conhece os endpoints. |

## Consequências

**Positivas**
- O fuso e as regras de cada ação ficam só na API, com cobertura total.
- O painel deixa de ter a máquina de estados e o cálculo de "hoje" para decidir ações.
- Os exemplos do Swagger mostram as ações de quem chama cada endpoint.

**Negativas**
- **A resposta passa a depender de quem consulta.** Um cache compartilhado entre usuários, que hoje não existe, precisaria levar isso em conta.
- A lista vale para o momento da consulta. Se a visita mudar, ou o dia virar, com a tela aberta, a API recusa a ação e o painel recarrega os dados.
