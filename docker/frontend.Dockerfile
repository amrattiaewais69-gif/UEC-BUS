# syntax=docker/dockerfile:1
# UTMS frontend image (static SPA behind nginx) — build context is the repo root:
#   docker build -f docker/frontend.Dockerfile .

# ---------- build stage: typecheck + production bundle ----------
FROM node:20-alpine AS build
WORKDIR /build

COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci

COPY frontend/ ./
RUN npm run build

# ---------- runtime stage: nginx serving the SPA, proxying /api ----------
FROM nginx:1.27-alpine
COPY docker/nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /build/dist /usr/share/nginx/html
EXPOSE 80
