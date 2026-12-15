ARG NODE_IMAGE
ARG NGINX_IMAGE
FROM ${NODE_IMAGE} AS build
WORKDIR /app
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ .
ENV VITE_API_URL=/ VITE_DEMO_MODE=false
RUN npm run build
FROM ${NGINX_IMAGE}
RUN apk upgrade --no-cache
COPY infra/domain/web.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
