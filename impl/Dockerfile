# Builds one service of the multi-module project: docker build --build-arg SERVICE=vietful-emulator .
ARG BUILD_IMAGE=eclipse-temurin:21-jdk
ARG RUNTIME_IMAGE=eclipse-temurin:21-jre-alpine

FROM ${BUILD_IMAGE} AS builder
ARG SERVICE
WORKDIR /workspace

COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
COPY build-logic ./build-logic
COPY services/vietful-emulator/build.gradle.kts ./services/vietful-emulator/
COPY services/cdms-service/build.gradle.kts ./services/cdms-service/
RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    ./gradlew :services:${SERVICE}:dependencies --no-daemon -q > /dev/null

COPY services/${SERVICE}/src ./services/${SERVICE}/src
RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    ./gradlew :services:${SERVICE}:bootJar --no-daemon -q

WORKDIR /workspace/services/${SERVICE}
RUN java -Djarmode=tools -jar build/libs/app.jar extract --layers --launcher --destination extracted

FROM ${RUNTIME_IMAGE}
ARG SERVICE
WORKDIR /app
RUN addgroup -S app && adduser -S -G app app

COPY --from=builder /workspace/services/${SERVICE}/extracted/dependencies/ ./
COPY --from=builder /workspace/services/${SERVICE}/extracted/spring-boot-loader/ ./
COPY --from=builder /workspace/services/${SERVICE}/extracted/snapshot-dependencies/ ./
COPY --from=builder /workspace/services/${SERVICE}/extracted/application/ ./

USER app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8"
EXPOSE 8080
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
