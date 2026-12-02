# Stage 1: Build React/Vite static bundle
FROM node:22-alpine AS build
WORKDIR /app

ARG VITE_API_ENABLED=true
ARG VITE_API_BASE_URL=/api
ENV VITE_API_ENABLED=${VITE_API_ENABLED}
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}

COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# Stage 2: Nginx reverse proxy + SPA static server
FROM nginx:1.27-alpine
RUN rm -f /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1/ >/dev/null || exit 1
