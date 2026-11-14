# T4.1: Dockerfile multi-stage
# Stage 1: build con Maven
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
# Copia prima il POM per sfruttare la cache delle dipendenze
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B -DskipTests package

# Stage 2: runtime lean
# Alpine + OpenJDK 17 JRE headless (build musl nativa del repo Alpine;
# i tarball Temurin "standard" sono glibc e NON girano su Alpine).
# Utente non root.
FROM alpine:3.22
# busybox è esplicito: Alpine 3.22 non lo include più nel base image
RUN apk add --no-cache openjdk17-jre-headless busybox && \
    addgroup -S app && adduser -S app -G app
WORKDIR /app
# I dati H2 vivono in ./data (mountato come volume nel compose)
RUN mkdir -p /app/data && chown -R app:app /app/data
COPY --from=build /build/target/spring-controller-1.0.0.jar app.jar
EXPOSE 8080
USER app
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
