# Stage 1: Build JAR with Maven
FROM maven:3.9.9-eclipse-temurin-21-alpine AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B -ntp dependency:go-offline
COPY src ./src
RUN mvn -B -ntp package -DskipTests

# Stage 2: Minimal JRE runtime (non-root, UTC)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
ENV TZ=UTC
ENV SPRING_PROFILES_ACTIVE=prod

RUN addgroup -S olive && adduser -S olive -G olive \
    && mkdir -p /app/logs /app/imports/inbox/processed /app/imports/inbox/rejected \
    && chown -R olive:olive /app

COPY --from=build /build/target/*.jar /app/app.jar
USER olive

EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/api/health || exit 1

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
