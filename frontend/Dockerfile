FROM node:22-alpine AS base
RUN apk add --no-cache libc6-compat ffmpeg

# Install dependencies only when needed
FROM base AS deps
WORKDIR /app

# Install dependencies based on the preferred package manager
COPY package.json package-lock.json ./
RUN npm ci

# Rebuild the source code only when needed
FROM base AS builder
WORKDIR /app
COPY --from=deps /app/node_modules ./node_modules
COPY . .

# Public Invidious URL used by the browser for playback/thumbnails. Inlined
# into the client bundle at build time, so it must be passed as a build arg
# (or overridden via --build-arg) — a runtime env alone won't affect the client.
ARG NEXT_PUBLIC_INVIDIOUS_URL=""
ENV NEXT_PUBLIC_INVIDIOUS_URL=$NEXT_PUBLIC_INVIDIOUS_URL

# Next.js telemetry is disabled
ENV NEXT_TELEMETRY_DISABLED 1

RUN npm run build

# Production image, copy all the files and run next
FROM base AS runner
WORKDIR /app

ENV NODE_ENV production
ENV NEXT_TELEMETRY_DISABLED 1

RUN addgroup --system --gid 1001 nodejs
RUN adduser --system --uid 1001 nextjs

COPY --from=builder /app/public ./public

# Set the correct permission for prerender cache & persistent OAuth data volume
RUN mkdir -p .next /app/data
RUN chown -R nextjs:nodejs .next /app/data
VOLUME ["/app/data"]

# Automatically leverage output traces to reduce image size
# https://nextjs.org/docs/advanced-features/output-file-tracing
COPY --from=builder --chown=nextjs:nodejs /app/.next/standalone ./
COPY --from=builder --chown=nextjs:nodejs /app/.next/static ./.next/static

USER nextjs

EXPOSE 3000

ENV PORT=3000
ENV HOSTNAME="0.0.0.0"
ENV KVTUBE_DATA_DIR=/app/data
ENV REQUIRE_YOUTUBE_LOGIN=true

# server.js is created by next build from the standalone output
# https://nextjs.org/docs/pages/api-reference/next-config-js/output
CMD ["node", "server.js"]
