# Build from tivnox-console/: docker build -t tivnox-console .
# nginx/nginx-unprivileged runs as uid 101 and listens on 8080.
# TIVNOX_API_BASE is written into config.js when the container starts.
# Leave it empty so the browser stays on this origin and nginx proxies /api and /ws.
# This image was not built on the authoring PC: Docker is not installed there.
FROM node:22-alpine AS build
WORKDIR /src
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx/nginx-unprivileged:stable-alpine
USER root
RUN apk upgrade --no-cache
COPY nginx.conf /etc/nginx/nginx.conf
COPY docker-entrypoint.d/40-tivnox-config.sh /docker-entrypoint.d/40-tivnox-config.sh
COPY --from=build /src/dist /usr/share/nginx/html
RUN chmod +x /docker-entrypoint.d/40-tivnox-config.sh \
    && chown -R 101:101 /usr/share/nginx/html
USER 101
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=10s --retries=5 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/ || exit 1
