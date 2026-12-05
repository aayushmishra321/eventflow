FROM node:24-alpine AS frontend
WORKDIR /dashboard
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY frontend ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
COPY --from=frontend /dashboard/dist ./src/main/resources/static/dashboard
RUN --mount=type=cache,target=/root/.m2 mvn -B package

FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /build/target/eventflow-0.0.1-SNAPSHOT.jar eventflow.jar
ENV SERVER_ADDRESS=0.0.0.0
ENV JAVA_TOOL_OPTIONS=-Duser.timezone=UTC
EXPOSE 8080
USER 10001
ENTRYPOINT ["java", "-jar", "eventflow.jar"]
