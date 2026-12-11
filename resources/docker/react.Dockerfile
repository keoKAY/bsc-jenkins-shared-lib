# =============================================================================
# react.Dockerfile — template for React single-page apps (Create React App or Vite)
#
# Used by vars/resolveDockerfile.groovy when the app has no Dockerfile.
# Stage 1 builds static files with Node, stage 2 serves them with nginx.
#
# Build args (the library sets them from what it detected):
#   NODE_VERSION  Node.js major version used for the build   (default 22)
#   BUILD_DIR     folder `npm run build` writes to: build (CRA) or dist (Vite)
#
# The nginx.conf next to package.json is used; the library writes a default
# one (resources/nginx/nginx.conf) when the app does not have its own.
# =============================================================================
ARG NODE_VERSION=22

# ---------- Stage 1: build the static files ----------
FROM node:${NODE_VERSION}-alpine AS builder
WORKDIR /app

# Copy only the dependency manifests first: as long as they do not change,
# Docker reuses the cached "install" layer and the build is much faster.
COPY package.json package-lock.json* yarn.lock* pnpm-lock.yaml* ./
RUN if [ -f pnpm-lock.yaml ]; then corepack enable && pnpm install --frozen-lockfile; \
    elif [ -f yarn.lock ]; then corepack enable && yarn install --frozen-lockfile; \
    elif [ -f package-lock.json ]; then npm ci; \
    else npm install; fi

COPY . .
ARG BUILD_DIR=build
RUN npm run build && mv "${BUILD_DIR}" /app/static-output

# ---------- Stage 2: serve with nginx ----------
FROM nginx:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=builder /app/static-output /usr/share/nginx/html
EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]
