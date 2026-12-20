# ADR 0008 — Controle de concorrência

- **Status:** Aceito
- **Data:** 2026-12-19

## Contexto

Uma visita pode ser alterada por pessoas diferentes ao mesmo tempo: o promotor toca em dois itens do checklist, o supervisor cancela enquanto o promotor faz check-in, uma loja é desativada enquanto alguém agenda uma visita nela.

Nem todo conflito merece o mesmo tratamento. Dois toques rápidos do mesmo promotor não são um conflito de verdade, e um erro só atrapalharia quem está em campo. Já um cancelamento decidido com base em dados antigos precisa ser recusado.

## Decisão

O **controle otimista é o padrão**. O bloqueio pessimista entra onde esperar é melhor que falhar, ou onde a regra envolve mais de um registro. Um índice único garante as regras de unicidade.

| Situação | Mecanismo | Resultado para quem chega depois |
|---|---|---|
| Check-in, cancelamento e registro de visita não realizada | Otimista (`@Version` em `Visit`) | `409`, para recarregar e tentar de novo |
| Checklist, check-out e encerramento pelo supervisor | Pessimista na visita (`findByIdForUpdate`) | Espera, e a regra é avaliada com o estado novo |
| Agendamento e ações do promotor contra desativação ou mudança de perfil | Pessimista na loja e no usuário: leitura para quem age (`findByIdForShare`), escrita para quem desativa | Espera; depois é recusado, ou a visita é cancelada pela desativação |
| ADMIN que altera outro usuário contra a própria desativação ou mudança de perfil | Pessimista nos dois usuários, em ordem de id: leitura para quem altera, escrita para quem é alterado | Espera; se não for mais um ADMIN ativo, recebe `403` |
| Cancelamento automático em lote | Pessimista nas visitas, em ordem de id | Espera |
| Um promotor, uma loja e um dia; uma visita em andamento por promotor | Índice único parcial | `409` no agendamento, `422` no check-in |
| Edição simultânea de loja ou usuário | `@DynamicUpdate`, sem versão | As duas são gravadas se os campos forem diferentes; no mesmo campo, vale a última |

**Checklist**
- Marcar um item altera só `checklist_items`, e o JPA não incrementaria a versão da visita. O incremento é forçado, para que uma alteração otimista feita com dados antigos seja recusada.
- O modo é `PESSIMISTIC_FORCE_INCREMENT`. Com a linha já bloqueada, o Hibernate ignora `OPTIMISTIC_FORCE_INCREMENT`, por considerá-lo um bloqueio mais fraco, e a versão não muda.

**Ordem dos bloqueios**
- Sempre na mesma sequência: loja, usuários em ordem de id e, por último, visitas em ordem de id. Duas transações que seguem a ordem não ficam esperando uma pela outra.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **Só controle otimista** | Um promotor que marca dois itens em seguida receberia `409`. E a versão da visita não protege regras que envolvem loja e usuário, como agendar em uma loja que está sendo desativada. |
| **Só bloqueio pessimista** | Simples de entender, mas faria o cancelamento esperar e prosseguir em silêncio, sem avisar que a visita mudou. |
| **Nova tentativa automática no servidor** após o `409` | Esconderia conflitos reais e exigiria que cada ação fosse segura para repetir. |
| **Isolamento `SERIALIZABLE`** | Cobre todos os casos, mas qualquer transação pode falhar e precisaria de nova tentativa. |
| **Verificação só com consulta prévia** | Duas requisições simultâneas passam pela consulta antes de qualquer uma gravar. A consulta continua existindo, para dar a mensagem certa no caso comum, mas quem decide é o índice. |

## Consequências

**Positivas**
- O promotor não recebe erro por tocar rápido na tela.
- Uma visita não fica agendada para loja ou promotor desativado, mesmo com requisições simultâneas.
- Cada cenário tem teste de integração com PostgreSQL real, em que uma transação só é confirmada depois que a outra está comprovadamente esperando.

**Negativas**
- São três mecanismos para conhecer. Uma ação nova precisa escolher um deles e respeitar a ordem dos bloqueios, o que depende de revisão.
- Um bloqueio segura uma conexão do banco enquanto espera. As transações precisam continuar curtas, sem chamadas externas.
- Não há limite próprio para o tempo de espera por um bloqueio.
