ARG GO_IMAGE
ARG MYSQL_IMAGE
FROM ${GO_IMAGE} AS privilege-helper
WORKDIR /build
RUN go mod init verdant.local/privilege-helper \
    && go get github.com/tianon/gosu@29b939aa5bd4dc588af765b8248f6e39150d2565 \
    && go get golang.org/x/sys@v0.44.0 \
    && CGO_ENABLED=0 go build -o /out/gosu github.com/tianon/gosu

FROM ${MYSQL_IMAGE}
USER root
# mysqlsh is an optional administration client, unused by server, SQL backup or restore.
# Remove its bundled Python environment; retain mysql, mysqldump and the vendor entrypoint.
RUN microdnf remove -y mysql-shell && microdnf update -y && microdnf clean all
COPY --from=privilege-helper --chmod=755 /out/gosu /usr/local/bin/gosu
RUN gosu nobody true && mysql --version && mysqldump --version
COPY --chmod=755 infra/domain/mysql-entrypoint.sh /usr/local/bin/verdant-mysql-entrypoint
ENTRYPOINT ["/usr/local/bin/verdant-mysql-entrypoint"]
CMD ["mysqld"]
