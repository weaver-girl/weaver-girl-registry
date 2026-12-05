# syntax=docker/dockerfile:1
# Build from the repository root:
#   docker build -f deploy/Dockerfile -t weaver-girl-registry:0.1.0 .

# ---- console build ---------------------------------------------------------------
FROM node:22-alpine AS console
WORKDIR /build
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

# ---- backend build ---------------------------------------------------------------
# The backend's prepare-package step copies ../frontend/dist into the jar, so the project
# keeps the same layout in the image as in the repository.
FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /project
COPY backend/pom.xml ./backend/pom.xml
RUN mvn -q -B -f backend/pom.xml dependency:go-offline || true
COPY backend/src ./backend/src
COPY --from=console /build/dist ./frontend/dist
RUN mvn -q -B -f backend/pom.xml -DskipTests package

# ---- runtime ---------------------------------------------------------------------
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --home /app app \
    && mkdir -p /data/artifacts && chown -R app:app /app /data
WORKDIR /app
COPY --from=backend /project/backend/target/weaver-girl-registry.jar /app/registry.jar
USER app
ENV REGISTRY_STORAGE_ROOT=/data/artifacts \
    REGISTRY_PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -Duser.timezone=UTC"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/registry.jar"]
