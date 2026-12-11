# =============================================================================
# nextjs.Dockerfile — template for Next.js apps (server rendering with `next start`)
#
# Build args:
#   NODE_VERSION  Node.js major version (default 22, read from package.json "engines")
#
# Runtime: listens on $PORT (default 3000) and runs as the unprivileged "node" user.
# =============================================================================
ARG NODE_VERSION=22

# ---------- Stage 1: install + build ----------
FROM node:${NODE_VERSION}-alpine AS builder
WORKDIR /app
ENV NEXT_TELEMETRY_DISABLED=1

COPY package.json package-lock.json* yarn.lock* pnpm-lock.yaml* ./
RUN if [ -f pnpm-lock.yaml ]; then corepack enable && pnpm install --frozen-lockfile; \
    elif [ -f yarn.lock ]; then corepack enable && yarn install --frozen-lockfile; \
    elif [ -f package-lock.json ]; then npm ci; \
    else npm install; fi

COPY . .
RUN npm run build
# Drop devDependencies so the runtime image is smaller (npm projects only;
# yarn/pnpm keep their node_modules as is).
RUN if [ ! -f yarn.lock ] && [ ! -f pnpm-lock.yaml ]; then npm prune --omit=dev; fi

# ---------- Stage 2: runtime ----------
FROM node:${NODE_VERSION}-alpine
WORKDIR /app
ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    PORT=3000 \
    HOSTNAME=0.0.0.0
COPY --from=builder --chown=node:node /app ./
USER node
EXPOSE 3000
CMD ["npm", "start"]
