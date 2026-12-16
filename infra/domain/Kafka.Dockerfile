ARG KAFKA_IMAGE
FROM ${KAFKA_IMAGE}
USER root
RUN apk upgrade --no-cache
# Upstream 4.4.0 still bundles vulnerable codec patch levels. Keep their API families.
# Checksum-verified replacements are exercised with both compression types in real broker CI.
ADD --checksum=sha256:58c8e0b813960d2a248e050c353baea73139b48a2ffc55382d42c69707e17325 https://repo.maven.apache.org/maven2/at/yawk/lz4/lz4-java/1.11.4/lz4-java-1.11.4.jar /opt/kafka/libs/lz4-java-1.11.4.jar
ADD --checksum=sha256:1c03ce77b3f2e926c25a952612e372404d80bc88c6c8052bede964804fabd732 https://repo.maven.apache.org/maven2/org/xerial/snappy/snappy-java/1.1.10.12/snappy-java-1.1.10.12.jar /opt/kafka/libs/snappy-java-1.1.10.12.jar
RUN test -f /opt/kafka/libs/lz4-java-1.11.2.jar \
    && test -f /opt/kafka/libs/snappy-java-1.1.10.7.jar \
    && rm /opt/kafka/libs/lz4-java-1.11.2.jar /opt/kafka/libs/snappy-java-1.1.10.7.jar \
    && chmod 444 /opt/kafka/libs/lz4-java-1.11.4.jar /opt/kafka/libs/snappy-java-1.1.10.12.jar
USER appuser
