FROM node:24-alpine AS frontend
WORKDIR /frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY backend ./backend
COPY --from=frontend /frontend/dist ./backend/identity-gateway/src/main/resources/static
RUN mvn -B -f backend/pom.xml package -DskipTests

FROM eclipse-temurin:17-jre-alpine AS runtime
RUN addgroup -S verdant && adduser -S -G verdant verdant
WORKDIR /app
USER verdant
ENV SERVER_ADDRESS=0.0.0.0
ENTRYPOINT ["java","-jar","/app/app.jar"]

FROM runtime AS identity
COPY --from=build /workspace/backend/identity-gateway/target/identity-gateway-1.0.0-SNAPSHOT.jar app.jar
EXPOSE 8088

FROM runtime AS logistics
COPY --from=build /workspace/backend/logistics-service/target/logistics-service-1.0.0-SNAPSHOT.jar app.jar
EXPOSE 8091

FROM runtime AS carbon
COPY --from=build /workspace/backend/carbon-service/target/carbon-service-1.0.0-SNAPSHOT.jar app.jar
EXPOSE 8092
