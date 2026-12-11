ARG CRS_IMAGE
FROM ${CRS_IMAGE}
COPY --chmod=444 infra/gateway/edge.conf.template /etc/nginx/templates/conf.d/default.conf.template
COPY --chmod=444 infra/gateway/proxy-policy.inc /etc/nginx/templates/conf.d/proxy-policy.inc.template
COPY --chmod=555 infra/gateway/95-demo-tls.sh /docker-entrypoint.d/95-demo-tls.sh
COPY --chmod=444 infra/gateway/waf-audit.awk /etc/nginx/waf-audit.awk
COPY --chmod=555 infra/gateway/98-safe-waf-audit.sh /docker-entrypoint.d/98-safe-waf-audit.sh
