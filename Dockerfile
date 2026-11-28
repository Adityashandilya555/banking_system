# One image for Render (or any Docker host): the Angular app is built into Spring Boot's static files and served with
# the API from one port, so there is no CORS, no proxy in front, and the per-IP sign-in limits see real client addresses.
# Node 24 ships npm 11, the version that wrote package-lock.json (npm 10 reads its optional peers differently)
FROM node:24-alpine AS web
WORKDIR /web
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS api
WORKDIR /api
COPY backend/pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY backend/src ./src
COPY --from=web /web/dist/frontend/browser ./src/main/resources/static
RUN mvn -q -B -DskipTests package && cp target/*.jar app.jar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S bank && adduser -S bank -G bank
COPY --from=api /api/app.jar ./app.jar
USER bank
EXPOSE 8080
# Render passes the database as postgresql://user:pass@host:port/db; the JDBC driver wants jdbc:postgresql://host:port/db
CMD ["sh", "-c", "if [ -n \"$DATABASE_URL\" ]; then export DB_URL=\"jdbc:postgresql://${DATABASE_URL##*@}\"; fi; exec java -jar app.jar"]
