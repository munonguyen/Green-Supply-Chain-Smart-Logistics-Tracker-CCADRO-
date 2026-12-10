ARG JAVA_IMAGE
FROM ${JAVA_IMAGE}
ARG JAR
COPY --chmod=444 ${JAR} /app.jar
USER 10001:10001
ENTRYPOINT ["java","-XX:MaxRAMPercentage=60","-jar","/app.jar"]
