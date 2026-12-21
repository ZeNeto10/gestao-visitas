# ADR 0007 — Validação do check-in por distância com Haversine

- **Status:** Aceito
- **Data:** 2026-12-19

## Contexto

O check-in precisa indicar que o promotor está na loja. O aplicativo envia a latitude e a longitude do aparelho, e a API conhece as coordenadas de cada loja. Falta decidir como medir a distância, qual distância aceitar e quanto confiar na posição recebida.

A medida é sempre entre dois pontos, a posição do promotor e a loja da visita. Não há busca por proximidade, como "lojas perto de mim".

## Decisão

A própria API calcula a distância em linha reta com a **fórmula de Haversine**, em Java, considerando a Terra uma esfera de raio 6.371 km. O cálculo fica em `CheckInLocation`, no domínio de `visit`, sem dependência externa.

**Raio**
- O check-in é aceito se a distância for menor ou igual ao raio da loja (`checkInRadiusMeters`, opcional, de 50 a 1000 m).
- Sem raio próprio, vale o padrão de 100 m, configurável em `CHECK_IN_DEFAULT_RADIUS_METERS`. Um shopping ou um hipermercado pode precisar de mais. Uma loja com raio próprio pode voltar ao padrão, e a API sempre informa o raio que vale de fato (`effectiveCheckInRadiusMeters`). O padrão em vigor e os limites ficam em `GET /api/v1/settings/check-in`.
- Fora do raio, a resposta é 422 e informa a distância, arredondada para cima.
- Desde a versão 1.3.0, um check-in aceito registra a distância calculada e o raio aplicado. Assim, o detalhe da visita não depende da posição nem do raio atuais da loja, e o painel não repete o cálculo.

**Precisão do GPS**
- O aplicativo pode enviar `accuracy`, em metros. O valor é guardado para auditoria e **não altera a regra**. Se a margem de erro ampliasse o raio, bastaria informar uma precisão ruim para fazer check-in de longe.

**Check-out**
- A localização é opcional e não é validada. Exigi-la poderia prender a visita em andamento quando o GPS falhasse.

**Privacidade**
- As coordenadas do promotor não aparecem nos logs. Elas ficam na visita, visíveis para o próprio promotor, supervisores e administradores.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **PostGIS** | Preciso e com índices espaciais, mas exige uma extensão no banco e leva uma regra de negócio para o SQL. Compensa quando houver busca por proximidade, o que não é o caso. |
| **Fórmula de Vincenty ou biblioteca geodésica** | Considera o achatamento da Terra. A esfera erra até cerca de 0,5%, ou 0,5 m em 100 m, bem menos que o erro do próprio GPS. |
| **Serviço externo de mapas** | Acrescenta custo, latência e um ponto de falha ao check-in, e envia a localização do promotor a terceiros. |
| **Distância euclidiana em graus** | Um grau de longitude encolhe conforme se afasta do equador, então o raio variaria com a latitude da loja. |
| **Validação só no aplicativo** | Seria fácil de contornar, e cada cliente teria de repetir a regra. |

## Consequências

**Positivas**
- A regra é um cálculo puro, testado sem banco e sem rede.
- O check-in não depende de nenhum serviço externo.
- O raio se ajusta ao tamanho de cada loja sem novo deploy.

**Negativas**
- **Risco aceito: localização falsa.** A API confia nas coordenadas recebidas. Um aplicativo de localização simulada ou uma chamada direta à API permite fazer check-in sem estar na loja. O check-in é um indício de presença, não uma prova.
- O GPS pode errar dezenas de metros dentro de prédios. Um promotor presente pode ser recusado, e o supervisor precisa então aumentar o raio da loja.
- Uma coordenada errada no cadastro da loja impede o check-in até ser corrigida.
- A linha reta ignora andares, ruas e barreiras: quem está no prédio vizinho pode estar dentro do raio.

## Mitigações futuras

| Mitigação | Efeito | Custo |
|---|---|---|
| **Detecção de localização simulada** no aplicativo | Dificulta a fraude mais simples. | Depende do aplicativo, e um aparelho adulterado ainda consegue enganá-la. |
| **Foto georreferenciada** no check-in | Acrescenta uma evidência que o supervisor pode conferir. | Exige upload e armazenamento de imagens, fora do MVP. |
| **Análise dos dados de auditoria** (precisão e posições repetidas) | Aponta padrões suspeitos sem bloquear o promotor. | Exige histórico e uma rotina de análise. |
