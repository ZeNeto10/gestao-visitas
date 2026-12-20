# ADR 0006 — Autenticação stateless com JWT (RS256)

- **Status:** Aceito
- **Data:** 2026-12-19

## Contexto

A API atende um painel web e clientes de campo, com três perfis de acesso (`ADMIN`, `SUPERVISOR`, `PROMOTER`). Cada requisição precisa identificar o usuário e o perfil dele, e as regras de visita dependem do id do promotor.

O projeto tem um único serviço, um único mantenedor e nenhum provedor de identidade disponível. Refresh token e revogação estão fora do escopo do MVP.

## Decisão

A própria API autentica com e-mail e senha em `POST /api/v1/auth/login`, emite um **JWT assinado com RS256** e o valida a cada requisição, sem sessão no servidor. A implementação usa o `oauth2-resource-server` do Spring Security (Nimbus).

**Token**
- Claims: `sub` (id do usuário), `email`, `roles`, `iat` e `exp`.
- Validade configurável em `JWT_EXPIRATION`, com padrão de 1 hora. A validação tolera 60 segundos de diferença de relógio, o padrão do Spring Security.
- Somente RS256 é aceito: tokens sem assinatura ou com outro algoritmo são rejeitados.

**Chaves**
- Em produção, só a chave privada é configurada (`JWT_PRIVATE_KEY`, mínimo de 2048 bits). A pública é derivada dela, o que impede um par que não combina. Sem a chave, a aplicação não sobe.
- Em `dev` e `test`, o par é gerado na inicialização. Nenhuma chave fica no repositório.

**Autorização**
- `roles` vira authority `ROLE_*`, e as rotas são restritas por perfil conforme a matriz do backlog.
- As rotas públicas (login, `/actuator/health` e, só em `dev`, o Swagger) têm uma cadeia própria que ignora o header `Authorization`. Um token expirado não impede um novo login.
- Respostas 401 e 403 seguem o ADR 0004.

**Ações críticas conferem o usuário no banco** (ajustes de 19/12/2026)
- As leituras seguem stateless: valem o token e as `roles` dele.
- `GET /api/v1/auth/me` é a exceção: lê o usuário do banco, com 403 se estiver inativo. Assim, um cliente percebe que o perfil mudou depois do login e pede um novo.
- Check-in, checklist e check-out consultam o banco e respondem 403 se o usuário não for mais um promotor ativo. Essas ações registram trabalho de campo, e aceitar as de alguém já desativado comprometeria o histórico.
- Trocar a própria senha exige um usuário ativo, de qualquer perfil, também com 403.
- Cadastrar, alterar, desativar e reativar usuários, e redefinir a senha deles, exige um ADMIN ativo no banco, também com 403. Sem isso, um ADMIN desativado poderia criar outro usuário para si com o token restante.
- A consulta bloqueia a linha do usuário até o fim da transação, então uma desativação simultânea espera a ação terminar, ou o contrário.
- Como ninguém desativa a si mesmo nem muda o próprio perfil, quem altera um usuário continua sendo um ADMIN ativo. Assim, a plataforma nunca fica sem nenhum, mesmo que dois ADMINs tentem remover um ao outro ao mesmo tempo: o segundo recebe 403.

**Login**
- E-mail inexistente, senha errada e usuário inativo recebem a mesma resposta 401. A senha é sempre comparada com um hash BCrypt, real ou fictício, para que o tempo de resposta não revele se o e-mail existe.

## Alternativas consideradas

| Alternativa | Por que foi descartada |
|---|---|
| **Sessão no servidor** (cookie) | Permite revogação imediata, mas exige armazenamento compartilhado para escalar e proteção contra CSRF, e é menos prática para clientes que não são navegadores. |
| **JWT com HS256** | Mais simples, mas a mesma chave assina e valida: todo serviço que precise validar o token também poderia emitir um. Com RS256, o futuro serviço de ML ou outro consumidor precisaria só da chave pública. |
| **Provedor externo** (Keycloak, Auth0, Cognito) | Entrega MFA, refresh token e recuperação de senha, mas acrescenta infraestrutura ou dependência de terceiros desproporcional ao MVP. Como a API já é um resource server, migrar depois afeta principalmente a emissão do token. |
| **Biblioteca jjwt com filtro próprio** | Exigiria escrever e manter código de segurança que o Spring Security já oferece. |

## Consequências

**Positivas**
- Nenhuma consulta ao banco para autenticar uma requisição (só as ações críticas conferem o usuário), e qualquer instância com a mesma chave valida o token.
- A validação usa componentes mantidos pelo Spring Security, não código próprio.
- A chave pública pode ser distribuída sem dar poder de emissão.

**Negativas**
- **Não há revogação.** Um usuário desativado ou que mudou de perfil mantém o acesso antigo até o token expirar, por até 1 hora na configuração padrão, exceto nas ações críticas acima. Um ADMIN desativado ainda consulta usuários, e um SUPERVISOR desativado ainda gerencia lojas e agenda visitas. Um token roubado de um usuário ativo dá acesso completo ao perfil dele até expirar, mesmo que a senha seja trocada. Ele não basta para trocar a senha desse usuário, que exige a atual, mas o de um ADMIN permite redefinir a de outras pessoas.
- **O ADMIN conhece a senha que definiu para outro usuário**, até a pessoa trocá-la. Obrigar a troca no próximo login está nas ideias futuras.
- Sem refresh token, o usuário precisa fazer login de novo a cada expiração.
- Trocar a chave invalida todos os tokens emitidos, porque não há suporte a mais de uma chave ativa.
- O conteúdo do JWT é legível por quem o possui. Nenhum dado sensível além do e-mail deve entrar nas claims.
- A API fica responsável por guardar senhas e por conter ataques de força bruta no login (ADR 0010).

## Mitigações futuras

| Mitigação | Efeito | Custo |
|---|---|---|
| **Expiração mais curta** (ex.: 15 minutos) | Reduz a janela de um token indevido. Já é possível via `JWT_EXPIRATION`. | Sem refresh token, obriga logins frequentes. |
| **Refresh token** com rotação | Viabiliza tokens de acesso curtos sem novo login e permite encerrar sessões. | Exige persistir e revogar os refresh tokens. |
| **Lista de revogação** por `jti` ou por usuário | Corta o acesso imediatamente. | Uma consulta por requisição (banco ou cache), o que abre mão de parte do ganho do stateless. |
