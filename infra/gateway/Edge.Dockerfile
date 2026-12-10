ARG CRS_IMAGE
FROM ${CRS_IMAGE}
COPY --chmod=444 infra/gateway/edge.conf.template /etc/nginx/templates/conf.d/default.conf.template
COPY --chmod=444 infra/gateway/proxy-policy.inc /etc/nginx/templates/conf.d/proxy-policy.inc.template
COPY --chmod=555 infra/gateway/95-demo-tls.sh /docker-entrypoint.d/95-demo-tls.sh
