ARG JAVA_IMAGE
FROM ${JAVA_IMAGE}
RUN apk upgrade --no-cache
ARG SERVICE
WORKDIR /app
COPY --chmod=444 backend/${SERVICE}/target/${SERVICE}-0.1.0-SNAPSHOT.jar app.jar
USER 10001:10001
ENTRYPOINT ["java","-XX:MaxRAMPercentage=60","-XX:+ExitOnOutOfMemoryError","-jar","app.jar"]
