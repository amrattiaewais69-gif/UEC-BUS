# syntax=docker/dockerfile:1
# UTMS backend image — build context is the repository root:
#   docker build -f docker/backend.Dockerfile .

# ---------- build stage: Maven package (tests run in CI, not in images) ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY backend/pom.xml ./
# Warm the dependency cache so source-only changes rebuild fast.
RUN mvn -B -q -DskipTests dependency:go-offline || true

COPY backend/src ./src
RUN mvn -B -q -DskipTests package

# ---------- runtime stage: JRE only, non-root ----------
FROM eclipse-temurin:21-jre-jammy
RUN useradd --system --create-home --uid 1001 utms
WORKDIR /app

COPY --from=build /build/target/*.jar app.jar
RUN chown -R utms:utms /app
USER utms

EXPOSE 8080
# Health: GET /actuator/health (see compose/Dockerfile docs in DEPLOYMENT.md).
# PORT is injected by hosts like Render/Railway; default keeps compose working.
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/urandom -Dserver.port=${PORT:-8080} -jar app.jar"]
