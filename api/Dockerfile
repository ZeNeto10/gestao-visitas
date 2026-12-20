# syntax=docker/dockerfile:1

# ---------- Build ----------
# O Maven já vem na imagem, na mesma versão do mvnw: baixá-lo a cada build esbarrava no limite do Maven Central
FROM maven:3.10.2-eclipse-temurin-25-alpine AS build
WORKDIR /build

# Dependências em camada própria, refeita só quando o pom.xml muda. O Maven já repete respostas como 429 e 503; o
# laço cobre também downloads interrompidos e aproveita o que já foi baixado.
COPY pom.xml ./
RUN for attempt in 1 2 3; do \
        mvn -B -ntp dependency:go-offline && exit 0; \
        echo "Tentativa $attempt de baixar as dependências falhou"; sleep $((attempt * 15)); \
    done; exit 1

# Sem rede (-o): tudo já está na camada anterior. Os testes rodam no ./mvnw verify e no CI.
COPY src/main src/main
RUN mvn -B -ntp -o package -Dmaven.test.skip=true \
    && java -Djarmode=tools -jar target/gestao-visitas-api-*.jar extract --layers --destination extracted \
    && mv extracted/application/gestao-visitas-api-*.jar extracted/application/app.jar

# ---------- Execução ----------
FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app app

# Da camada que menos muda para a que mais muda: alterar só o código não reenvia as dependências
COPY --from=build /build/extracted/dependencies/ ./
COPY --from=build /build/extracted/spring-boot-loader/ ./
COPY --from=build /build/extracted/snapshot-dependencies/ ./
COPY --from=build /build/extracted/application/ ./

USER 10001

# O heap acompanha o limite de memória do container; o restante fica para metaspace, threads e buffers.
# Sem memória, o processo termina e o orquestrador o reinicia, em vez de continuar instável.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=3 \
    CMD wget -q -O /dev/null "http://127.0.0.1:${SERVER_PORT:-8080}/actuator/health/readiness" || exit 1

# Forma exec: o Java recebe o SIGTERM e encerra com calma (graceful shutdown). O perfil é obrigatório.
ENTRYPOINT ["java", "-jar", "app.jar"]
