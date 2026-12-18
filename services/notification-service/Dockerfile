FROM maven:3.9.11-eclipse-temurin-21 AS builder
WORKDIR /workspace
COPY . .
RUN mvn -B -ntp -pl services/notification-service -am -Dmaven.test.skip=true package \
    && java -Djarmode=tools -jar services/notification-service/target/notification-service-0.1.0-SNAPSHOT.jar extract --layers --destination /layers

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update \
    && apt-get install -y --no-install-recommends ca-certificates curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid 10001 --home-dir /app app
COPY --from=builder --chown=10001:10001 /layers/dependencies/ ./
COPY --from=builder --chown=10001:10001 /layers/spring-boot-loader/ ./
COPY --from=builder --chown=10001:10001 /layers/snapshot-dependencies/ ./
COPY --from=builder --chown=10001:10001 /layers/application/ ./
USER 10001:10001
EXPOSE 8086
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
