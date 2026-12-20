# ADR 0009 — Porta para o serviço de previsão de risco de visitas

- **Status:** Aceito. O contrato HTTP é uma proposta, a confirmar no desenvolvimento do serviço de ML.
- **Data:** 2026-12-19

## Contexto

O produto terá um serviço de ML, em Python, que estima a chance de uma visita agendada não ser realizada. Com isso, o supervisor pode agir antes, por exemplo confirmando com o promotor.

O serviço ainda não existe. Falta definir como a API vai conversar com ele, o que acontece quando ele falhar e qual contrato vai guiar o desenvolvimento dele.

## Decisão

O domínio de `visit` define a interface `VisitRiskPredictor`. Quem precisar da previsão depende só dela, sem conhecer HTTP nem o serviço de ML. Por enquanto, a única implementação é `UnknownVisitRiskPredictor`, que sempre responde "risco desconhecido".

O risco **não aparece na API** até o serviço existir, porque o campo seria sempre "desconhecido".

### A previsão é só uma recomendação

- Nenhuma regra de negócio depende dela. Ela nunca bloqueia nem altera agendamento, check-in, check-out ou qualquer outra operação.
- Só é consultada em leituras, fora de transações, para uma resposta lenta não prender uma conexão do banco.
- Serve para apoiar o supervisor, não para avaliar ou punir promotores.

### Falhas viram "risco desconhecido"

| Situação | Resultado |
|---|---|
| Serviço fora do ar, conexão recusada ou resposta 4xx ou 5xx | `UNKNOWN` para todas as visitas da chamada |
| Tempo limite esgotado | `UNKNOWN` para todas as visitas da chamada |
| Resposta ilegível | `UNKNOWN` para todas as visitas da chamada |
| Visita ausente na resposta, nível inexistente ou probabilidade fora de 0 a 1 | `UNKNOWN` só para essa visita |

A API registra a falha em log, sem os dados enviados, e quem fez a requisição não recebe erro. Não há nova tentativa: ela dobraria a espera por uma informação opcional.

### Tempo limite

A chamada inteira, da conexão à leitura da resposta, tem um limite configurável em `VISIT_RISK_TIMEOUT`, com padrão de **500 ms**. A variável será criada junto com o cliente HTTP, porque hoje não há chamada para limitar.

## Contrato proposto

`POST /v1/visit-risk/predictions`, com 1 a 100 visitas por chamada. Cem é o tamanho máximo de uma página na API, então uma listagem gera uma única chamada.

### Requisição

```json
{
  "visits": [
    {
      "visitId": "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d92",
      "scheduledDate": "2026-12-21",
      "dayOfWeek": "MONDAY",
      "leadTimeDays": 2,
      "store": {
        "id": "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90",
        "city": "São Paulo",
        "state": "SP",
        "region": "Centro"
      },
      "promoter": {
        "id": "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d91",
        "history": {
          "periodDays": 90,
          "completedVisits": 18,
          "missedVisits": 2
        }
      }
    }
  ]
}
```

| Campo | Significado |
|---|---|
| `visitId` | Identifica a visita na resposta. Não deve ser usado como variável do modelo. |
| `scheduledDate`, `dayOfWeek` | Data da visita no fuso da operação e o dia da semana, de `MONDAY` a `SUNDAY`. |
| `leadTimeDays` | Dias entre a criação do agendamento e a data da visita, no fuso da operação. |
| `store` | Identificador e localização administrativa da loja. `region` é texto livre, definido por cada operação. |
| `promoter.history` | Visitas do promotor concluídas e não realizadas nos 90 dias anteriores ao dia da previsão. Zeros indicam um promotor sem histórico. |

A API calcula o histórico e o envia pronto, então o serviço de ML não acessa o banco dela.

**Horário agendado:** não faz parte do contrato porque a visita hoje só tem data, sem hora. Se o agendamento passar a ter horário, ele entra como o campo opcional `scheduledTime`.

**Privacidade:** nomes, e-mails, observações, motivos e coordenadas nunca são enviados. Os identificadores são UUIDs, mas ainda permitem chegar ao promotor por meio da API, então devem ser tratados como dados pessoais.

### Resposta

`200 OK`:

```json
{
  "modelVersion": "2027-01-15",
  "predictions": [
    {
      "visitId": "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d92",
      "noShowProbability": 0.72,
      "riskLevel": "HIGH"
    }
  ]
}
```

| Campo | Significado |
|---|---|
| `modelVersion` | Versão do modelo, para rastrear de onde veio a previsão. |
| `noShowProbability` | Probabilidade de a visita não ser realizada, de 0 a 1. Nula somente quando o nível for `UNKNOWN`. |
| `riskLevel` | `LOW` (baixo), `MEDIUM` (médio), `HIGH` (alto) ou `UNKNOWN` (desconhecido). |

- O serviço responde `UNKNOWN` quando não tiver dados suficientes para uma previsão confiável.
- **As faixas pertencem ao serviço de ML**, que conhece a calibração do modelo. Ponto de partida sugerido: baixo abaixo de 0,30, médio de 0,30 a 0,59 e alto a partir de 0,60.
- Requisição inválida recebe 400 ou 422.

### Evolução

Campos novos podem entrar nos dois sentidos, e quem recebe ignora os que não conhece. Remover um campo ou mudar seu significado exige uma nova versão no caminho (`/v2`).

### O que o modelo deve aprender

O rótulo de treino vem da situação da visita:

| Situação | Rótulo | Motivo |
|---|---|---|
| `MISSED` | **Positivo (1):** não realizada | É o evento que o modelo prevê. `noShowProbability` é a probabilidade desta classe. |
| `COMPLETED` | **Negativo (0):** realizada | Inclui as encerradas pelo supervisor (`closedBySupervisor`), porque o check-in aconteceu. |
| `CANCELED` | Fora do treino | A visita deixou de ser esperada; não houve chance de realizá-la. |
| `SCHEDULED`, `IN_PROGRESS` | Fora do treino | Ainda abertas, sem resultado conhecido. |

O histórico do promotor deve ser recalculado como era antes de cada visita. Usar dados posteriores faria o modelo parecer melhor do que é.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **Chamar o serviço direto do service, sem interface** | Mistura HTTP com regra de negócio e obriga os testes a simular o serviço. |
| **Uma chamada por visita** | Uma página com 100 visitas geraria 100 chamadas. |
| **Serviço de ML lendo o banco da API** | Prende os dois ao mesmo esquema: uma migração na API poderia quebrar o modelo. |
| **Fila ou eventos** | Melhor para volumes altos, mas exige mais infraestrutura. Pode ser adotada depois atrás da mesma interface. |
| **Modelo dentro da API (ex.: ONNX)** | Elimina a rede, mas prende a publicação de um modelo novo ao deploy da API. |
| **Deixar a interface para quando o serviço existir** | Pouparia código sem uso hoje, mas o contrato precisa estar definido antes para guiar o serviço. |

## Consequências

**Positivas**
- O serviço de ML pode ser desenvolvido e testado contra um contrato definido, sem depender da API.
- Ligar a previsão será criar outra implementação da interface. As regras de visita não mudam.
- Uma falha no serviço de ML nunca derruba a API.

**Negativas**
- A interface fica sem uso em produção até o serviço existir.
- Com o serviço fora do ar, cada listagem com risco espera até o tempo limite. Um circuit breaker evitaria isso e está em "Ideias futuras".
- O modelo depende de os supervisores marcarem as visitas não realizadas. As atrasadas que continuam `SCHEDULED` ficam fora do treino e do histórico.
- O histórico de 90 dias exige uma consulta a mais por listagem.

## Em aberto

A autenticação entre a API e o serviço de ML depende de onde ele for publicado. Até essa decisão, ele não deve ficar exposto na internet.
