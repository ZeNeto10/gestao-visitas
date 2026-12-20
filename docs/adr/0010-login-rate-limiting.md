# ADR 0010 — Limite de tentativas de login

- **Status:** Aceito
- **Data:** 2026-12-19

## Contexto

A API guarda as próprias senhas (ADR 0006) e o login é público. Sem um limite, um atacante pode testar senhas à vontade, e cada tentativa ainda custa um BCrypt, lento de propósito.

Bloquear só por e-mail deixaria qualquer pessoa travar a conta de outra. Bloquear só por IP puniria quem divide a mesma rede, como uma equipe no escritório.

## Decisão

Dois limites valem juntos, em janelas de 15 minutos:

| Chave | Falhas aceitas | Protege contra |
|---|---|---|
| **E-mail + IP** | 5 | Muitas senhas para a mesma conta |
| **IP** | 30 | Poucas senhas para muitas contas |

- **Só falhas contam.** Um login correto zera o par e-mail + IP. As outras falhas do IP continuam valendo; se não, um atacante com uma conta própria zeraria a contagem quando quisesse.
- A janela começa na primeira falha. Tentativas bloqueadas não a prolongam nem são contadas.
- Acima do limite, a resposta é **429** em ProblemDetail, com uma mensagem genérica e `Retry-After` em segundos.
- **E-mails existentes e inexistentes são limitados da mesma forma**, para o bloqueio não revelar quais estão cadastrados.
- Uma tentativa bloqueada não consulta o banco nem verifica a senha. Por isso, até a senha correta recebe 429 durante o bloqueio.
- Os valores são configuráveis por variáveis de ambiente.

**Troca de senha.** Uma senha atual incorreta em `PATCH /api/v1/auth/password` conta nos mesmos limites, somada às falhas de login. Com contadores separados, quem roubasse um token teria o dobro de tentativas para descobrir a senha. Uma troca recusada porque a nova senha é igual à atual não conta.

**Tentativas simultâneas.** A tentativa é reservada antes de verificar a senha e devolvida se a senha conferir. Se a contagem viesse depois, um lote de requisições paralelas passaria inteiro antes da primeira falha ser registrada.

**IP considerado.** É o da conexão. O `X-Forwarded-For` é ignorado, porque qualquer cliente pode forjá-lo. Atrás de um proxy, a confiança precisa ser ligada com `SERVER_FORWARD_HEADERS_STRATEGY=native`, que só aceita o cabeçalho vindo de endereços internos. O valor `framework` não deve ser usado: ele confia no cabeçalho de qualquer origem. Em IPv6, o limite vale para a rede /64, porque um único cliente costuma receber todos os endereços dela.

**Armazenamento.** As contagens ficam na memória da aplicação, em caches do Caffeine com no máximo 100 mil chaves cada, que descartam as janelas vencidas.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **Redis** | Compartilha a contagem entre instâncias, mas acrescenta infraestrutura para um MVP com uma instância só. |
| **Tabela no PostgreSQL** | Também compartilha, mas faz cada tentativa do atacante virar escrita no banco. |
| **Bucket4j** | Resolve limites mais elaborados. Aqui bastam dois contadores que zeram com o login correto. |
| **Limite no proxy ou gateway** | Complementa bem, mas não enxerga o e-mail nem se o login falhou. |
| **Bloquear a conta no banco** | Permite travar a conta de outra pessoa e exige um processo de desbloqueio. |
| **CAPTCHA** | Depende de terceiros e do painel, que ainda não existe. |

## Consequências

**Positivas**
- Testar senhas em uma conta, a partir de um IP, cai para no máximo 480 por dia.
- Um ataque bloqueado quase não consome CPU nem banco.
- Ninguém consegue travar a conta de outra pessoa a partir de outra rede.

**Negativas**
- **Só funciona por completo com uma instância.** Com várias, cada uma tem a própria contagem, e o limite real é multiplicado pelo número delas. Reiniciar a aplicação zera tudo. Escalar exigirá um armazenamento compartilhado, como o Redis.
- Um ataque distribuído por muitos IPs passa pelos dois limites. Contê-lo exige proteção na borda ou autenticação em dois fatores.
- Se um ataque ocupar as 100 mil chaves, algumas contagens podem ser descartadas antes da hora.
- Quem divide o IP com um atacante, ou com muitos colegas que erram a senha, pode ser bloqueado. Nesse caso, `LOGIN_MAX_FAILURES_PER_IP` pode ser aumentado.
- **Redes móveis com CGNAT** fazem muitos usuários compartilharem o mesmo IP público, e os promotores usam justamente o celular em campo. Num deploy real, o limite por IP precisa ser monitorado (respostas 429 e logs com `reason=rate_limited`) e ajustado em `LOGIN_MAX_FAILURES_PER_IP`.
- Errar a senha atual 5 vezes na troca também bloqueia o login daquele e-mail, a partir do mesmo IP, até o fim da janela.
- Logins corretos ocupam uma vaga enquanto são verificados. Mais de 30 no mesmo instante, a partir do mesmo IP, podem receber 429 sem nenhuma falha.
- Atrás de um proxy sem a configuração acima, todos os clientes parecem ter o mesmo IP e dividem o limite de 30.
