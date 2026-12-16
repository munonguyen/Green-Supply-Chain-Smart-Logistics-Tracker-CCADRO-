ARG NGINX_IMAGE
FROM ${NGINX_IMAGE}
# Patch distro packages in the release image; retain/scan its final image ID.
RUN apk upgrade --no-cache && rm -f /etc/nginx/conf.d/default.conf
ENV NGINX_ENVSUBST_FILTER=PUBLIC_HOST
COPY --chmod=444 infra/domain/ingress.conf.template /etc/nginx/templates/domain.conf.template
