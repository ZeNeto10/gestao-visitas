# ADR 0013 — Tipos do painel gerados do contrato da API

- **Status:** Aceito
- **Data:** 2026-12-20

## Contexto

A API e o painel ficam no mesmo repositório (ADR 0001), mas em linguagens diferentes. Se os tipos do painel fossem escritos à mão, uma mudança na API só apareceria como erro com a tela aberta.

A API já descreve seus endpoints em OpenAPI. O contrato fica versionado em `api/openapi.json`, e um teste da API falha se ele estiver diferente do que ela realmente expõe.

## Decisão

Os tipos são gerados de `api/openapi.json` pelo **`openapi-typescript`**, e as chamadas usam o **`openapi-fetch`**, um cliente pequeno que aplica esses tipos a caminhos, parâmetros, corpos e respostas.

A ligação entre as duas partes é conferida em cadeia:

```mermaid
flowchart LR
    code[Código da API] -->|teste da API| contract[api/openapi.json]
    contract -->|api:check no CI do painel| types[schema.d.ts]
    types -->|compilador| screens[Telas do painel]
```

- **O arquivo gerado vai para o repositório.** O painel compila sem a API rodando, e o efeito de uma mudança no contrato aparece na revisão.
- O CI do painel também roda quando `api/openapi.json` muda e falha se os tipos não tiverem sido gerados de novo.
- O arquivo gerado nunca é editado. Se falta algo, a correção é na API.
- **Toda chamada passa por `src/shared/api/client.ts`**, que transforma as falhas em um único tipo de erro, com mensagem em português. O lint recusa o uso direto de `fetch`.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **Tipos escritos à mão** | Nada garante que acompanhem a API. |
| **OpenAPI Generator** | Gera um cliente completo, com muito código para versionar, e precisa de Java para rodar. |
| **Orval** ou similares | Geram também os hooks do TanStack Query. Poupam código repetido, mas escondem decisões que variam por tela, como o que recarregar depois de salvar. |
| **Gerar a cada build, sem versionar** | Evita um arquivo gerado no repositório, mas esconde da revisão o efeito de uma mudança no contrato. |
| **Validar cada resposta com Zod** | Detectaria uma resposta fora do contrato durante o uso, mas repetiria à mão o que o contrato já descreve. |

## Consequências

**Positivas**
- Renomear ou remover um campo na API falha a compilação do painel, nos pontos que o usam.
- O editor completa caminhos, filtros e campos.
- Os tipos somem na compilação. Só o `openapi-fetch`, que é pequeno, vai para o navegador.

**Negativas**
- **Os tipos não validam a resposta durante o uso.** Se uma versão diferente da API estiver no ar, o painel só percebe o problema ao usar o dado.
- Limites como tamanho máximo e formato não viram tipos. Os formulários os repetem com o Zod, e a API continua dando a palavra final.
- Quem muda a API precisa lembrar de rodar `npm run api:generate`. O CI avisa quando isso é esquecido.
- O gerador prende o TypeScript na versão 5 (ADR 0011).
