ARG MYSQL_IMAGE
FROM ${MYSQL_IMAGE}
USER root
RUN microdnf update -y && microdnf clean all
COPY --chmod=755 infra/domain/mysql-entrypoint.sh /usr/local/bin/verdant-mysql-entrypoint
ENTRYPOINT ["/usr/local/bin/verdant-mysql-entrypoint"]
CMD ["mysqld"]
