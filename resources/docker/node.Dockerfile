# =============================================================================
# node.Dockerfile — template for Node.js servers (Express, NestJS, Fastify, ...)
#
# Expects package.json to have a "start" script. A "build" script (TypeScript,
# NestJS) is run automatically when present.
#
# Build args:
#   NODE_VERSION  Node.js major version (default 22, read from package.json "engines")
#
# Runtime: listens on $PORT (default 3000) and runs as the unprivileged "node" user.
# =============================================================================
ARG NODE_VERSION=22

# ---------- Stage 1: install + (optional) build ----------
FROM node:${NODE_VERSION}-alpine AS builder
WORKDIR /app

COPY package.json package-lock.json* yarn.lock* pnpm-lock.yaml* ./
RUN if [ -f pnpm-lock.yaml ]; then corepack enable && pnpm install --frozen-lockfile; \
    elif [ -f yarn.lock ]; then corepack enable && yarn install --frozen-lockfile; \
    elif [ -f package-lock.json ]; then npm ci; \
    else npm install; fi

COPY . .
RUN npm run build --if-present
RUN if [ ! -f yarn.lock ] && [ ! -f pnpm-lock.yaml ]; then npm prune --omit=dev; fi

# ---------- Stage 2: runtime ----------
FROM node:${NODE_VERSION}-alpine
WORKDIR /app
ENV NODE_ENV=production \
    PORT=3000
COPY --from=builder --chown=node:node /app ./
USER node
EXPOSE 3000
CMD ["npm", "start"]
