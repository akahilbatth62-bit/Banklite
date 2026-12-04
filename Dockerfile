# syntax=docker/dockerfile:1
# Multi-stage build: one small runtime image serving both the API and the React app.

# ---- 1. Build the React frontend ----
FROM node:22-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# ---- 2. Build the Spring Boot jar with the frontend inside ----
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /app/backend
COPY backend/pom.xml ./
# Download dependencies in their own layer so code changes don't re-download the internet.
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
COPY --from=frontend /app/frontend/dist ./src/main/resources/static
RUN mvn -B -q package -DskipTests

# ---- 3. Minimal runtime image ----
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
# Never run as root inside the container.
RUN addgroup -S banklite && adduser -S banklite -G banklite
COPY --from=backend /app/backend/target/banklite.jar /app/banklite.jar
USER banklite
# Render/Heroku set PORT; default 8080. MaxRAMPercentage makes the JVM respect container memory limits.
ENV PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD wget -qO- "http://localhost:${PORT}/actuator/health" | grep -q '"UP"' || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/banklite.jar"]
