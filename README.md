# Gestão de Visitas

API REST para agendar visitas de promotores a lojas e acompanhar a execução, com check-in geolocalizado, checklist e check-out.

> Em desenvolvimento. O planejamento está em [docs/BACKLOG.md](docs/BACKLOG.md) e as decisões de arquitetura em [docs/adr/](docs/adr/).

## A API no Swagger

![Lista de endpoints da API no Swagger](docs/images/swagger-endpoints.png)

Check-in recusado porque o promotor está longe da loja:

![Requisição de check-in no Swagger com a resposta 422, que informa a distância até a loja](docs/images/swagger-check-in.png)

## Como rodar em desenvolvimento

Pré-requisitos: Java 25 e Docker.

```bash
# 1. Variáveis do banco local
cp .env.example .env

# 2. PostgreSQL
docker compose up -d

# 3. API, com o perfil dev
cd api
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

- Saúde da aplicação: <http://localhost:8080/actuator/health>
- Swagger: <http://localhost:8080/swagger-ui.html>

Se mudar `DB_PORT` ou as credenciais no `.env`, exporte também `DB_PORT`, `DB_USERNAME` e `DB_PASSWORD` no terminal da API: ela não lê o `.env`.

### Credenciais de teste

> **Apenas para desenvolvimento.** Os usuários são fictícios e só são criados no perfil `dev`. Nunca use essa senha em outro ambiente.

A senha de todos é `Dev@12345`.

| Perfil de acesso | E-mails |
|---|---|
| ADMIN | `admin@example.com` |
| SUPERVISOR | `supervisor1@example.com`, `supervisor2@example.com` |
| PROMOTER | `promoter1@example.com` a `promoter5@example.com` |

O seed roda a cada inicialização, cria só quem falta e não altera usuários existentes.

### Lojas de teste

O perfil `dev` também cria 10 lojas na cidade de São Paulo, 9 ativas e 1 inativa (`Atacado São Miguel`). Os nomes são fictícios; os endereços são públicos e reais. Se alguma delas já existir, nada é criado.

Coordenadas: © [colaboradores do OpenStreetMap](https://www.openstreetmap.org/copyright), sob a licença ODbL, consultadas no Nominatim em 19/12/2026.

### Perfis

**Não há perfil padrão.** Sem um perfil ativo, a aplicação falha na inicialização, para nunca subir por engano com configuração de desenvolvimento.

| Perfil | Uso | Configuração |
|---|---|---|
| `dev` | Máquina local | Banco do `docker-compose.yml`, Swagger público, usuários e lojas de teste |
| `test` | Testes automatizados | Banco via Testcontainers |
| `prod` | Produção | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` e `JWT_PRIVATE_KEY` obrigatórias; Swagger desabilitado |

Ao executar o jar, informe o perfil com `SPRING_PROFILES_ACTIVE`.

### Autenticação

`POST /api/v1/auth/login` recebe `email` e `password` e devolve um JWT assinado com RS256, para enviar no header `Authorization: Bearer <token>`.

| Variável | Descrição |
|---|---|
| `JWT_EXPIRATION` | Validade do token. Padrão: `1h`. |
| `JWT_PRIVATE_KEY` | Chave privada RSA em PEM (PKCS#8), com no mínimo 2048 bits. Obrigatória em `prod`; a chave pública é derivada dela. Aceita `\n` no lugar das quebras de linha. |

No Swagger, clique em **Authorize** e cole só o valor de `accessToken`.

Em `dev` e `test` as chaves são geradas na inicialização, então reiniciar a API invalida os tokens emitidos. Para gerar uma chave de produção:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048
```

### Check-in

O promotor precisa estar a até 100 m da loja. O padrão muda em `CHECK_IN_DEFAULT_RADIUS_METERS`, e cada loja pode ter o próprio raio em `checkInRadiusMeters`; os dois vão de 50 a 1000 m. O cálculo e os limites dessa validação estão no [ADR 0007](docs/adr/0007-haversine-geolocation.md).

## Testes

Em `api/`:

```bash
./mvnw test     # unitários
./mvnw verify   # unitários, integração (exige Docker) e cobertura
```

Ao fim da Sprint 4, são **511 testes** (176 unitários e 335 de integração, com PostgreSQL real via Testcontainers), com **100% de cobertura** de linhas e branches.

O JaCoCo falha o build abaixo de 80% no geral ou de 100% nas regras de negócio (`domain`). DTOs, configuração, a classe principal e as exceções simples ficam fora da medição.

## Ideias futuras

- Refresh token e revogação de JWT.
- Criação do primeiro ADMIN em produção por variáveis de ambiente.
- Perfil `demo` para o deploy do portfólio, com Swagger liberado e dados fictícios.
- Busca de lojas sem diferenciar acentos ("sao paulo" encontrar "São Paulo"), com a extensão `unaccent` do PostgreSQL.
- Alerta de possível loja duplicada no cadastro: mesmo nome a poucos metros de distância.
- Reatribuição de visitas agendadas para outro promotor, por exemplo quando um promotor é desativado.
- Categorias estruturadas de motivo para visitas canceladas ou não realizadas (ex.: loja fechada, promotor ausente, outro), pensando no serviço de ML.
- Processo diário que marca como não realizadas (`MISSED`) as visitas que ficaram `SCHEDULED` no dia anterior.
- Alerta para visitas com mais de 12 horas entre check-in e check-out.
- Detecção de localização simulada no aplicativo, para dificultar check-ins falsos.
- Foto georreferenciada no check-in, como evidência adicional da presença na loja.
