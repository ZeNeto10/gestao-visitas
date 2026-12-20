# syntax=docker/dockerfile:1

# ---------- Build ----------
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /build

COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src/main src/main
# O cache guarda as dependências entre builds, sem deixá-las na imagem. Os testes rodam no ./mvnw verify e no CI.
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp package -Dmaven.test.skip=true \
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
