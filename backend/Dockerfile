# Build context is backend/. The reactor also builds the shared pagination library.
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY . .
RUN mvn package -DskipTests -B -ntp
ARG SERVICE=identity-service
RUN cp "${SERVICE}/target/${SERVICE}-0.1.0-SNAPSHOT.jar" /app/service.jar
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S ccadro && adduser -S ccadro -G ccadro
USER ccadro:ccadro
COPY --from=build /app/service.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
