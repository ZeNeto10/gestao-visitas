# ADR 0012 — Sessão do painel e armazenamento do token

- **Status:** Aceito
- **Data:** 2026-12-20

## Contexto

A API devolve o JWT no corpo da resposta do login, com validade padrão de 1 hora, sem refresh token nem revogação (ADR 0006). O painel precisa guardá-lo para enviá-lo em cada chamada.

Onde guardar é uma troca entre segurança e uso. O promotor trabalha no celular, onde o navegador pode recarregar a página sozinho ao voltar de outro aplicativo. Perder a sessão a cada recarga atrapalharia o trabalho em campo. Por outro lado, tudo que o JavaScript lê pode ser roubado por um script malicioso (XSS).

## Decisão

O token fica **na memória**, com uma cópia no **`sessionStorage`** só para a sessão continuar depois de recarregar a página. Ele **nunca** vai para o `localStorage`.

**Fim da sessão.** A sessão termina, e os dados já carregados são descartados, quando:
- a pessoa sai;
- o token expira, pelo tempo de validade informado no login;
- a API responde `401` a uma chamada feita com ele;
- o perfil no banco deixa de ser o do token, ou o usuário foi desativado.

A última situação é conferida em `GET /api/v1/auth/me`, ao abrir o painel e ao voltar para a aba, no máximo uma vez a cada 30 segundos. Uma resposta atrasada de uma sessão antiga não derruba a nova.

**Permissões.** O painel lê o perfil no token, sem conferir a assinatura, só para montar o menu e as rotas. Quem decide é sempre a API: um token adulterado pode mostrar um menu diferente, mas não dá acesso a nenhum dado.

**Falhas.** Um conteúdo vencido ou ilegível no `sessionStorage` é descartado. Se o navegador bloquear o armazenamento, a sessão funciona só na memória, até a página ser recarregada.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **`localStorage`** | Fica gravado depois de fechar o navegador e é lido por todas as abas. Em um aparelho compartilhado, o token sobra para a próxima pessoa. |
| **Só memória** | A mais segura das opções sem cookie, mas recarregar a página exigiria um novo login. Sem refresh token, não há como recuperar a sessão. |
| **Cookie `HttpOnly`** | O JavaScript não consegue ler o token, o que impede o roubo por XSS. Exige mudar a API: emitir o cookie, proteger contra CSRF e manter o cabeçalho `Authorization` para os outros clientes. É a melhor evolução se o painel for para produção de verdade. |
| **Servidor intermediário (BFF)** | Mantém o token fora do navegador, mas acrescenta um serviço com estado para um painel pequeno. |

## Consequências

**Positivas**
- Recarregar a página não encerra a sessão.
- O token não fica disponível para outras abas já abertas, e cada aba pode ter um usuário diferente.
- A API não precisou mudar.

**Negativas**
- **Um XSS consegue roubar o token** e usá-lo em outro lugar até expirar. O React escapa o conteúdo exibido, o que reduz o risco, mas não protege contra uma dependência maliciosa. Uma política de segurança de conteúdo (CSP) no servidor do painel é a próxima proteção e está nas ideias futuras.
- **Sair só apaga o token do navegador.** Como a API não tem revogação, uma cópia dele continuaria valendo até expirar.
- Abrir o painel em uma nova aba pede outro login, e sair em uma aba não encerra as outras. Ao duplicar uma aba, o navegador copia a sessão para ela.
- Restaurar o navegador depois de fechá-lo pode trazer de volta o `sessionStorage`. A validade do token limita o efeito.
- A cada hora, na configuração padrão, a pessoa precisa entrar de novo, mesmo no meio de uma tarefa. O painel volta à tela em que ela estava, mas o que não foi enviado se perde. Um aviso nos 5 minutos finais dá tempo de salvar (S8.2).
