# Frontend image: build the Vite bundle, then serve static files with nginx.
# Build:  docker build --build-arg VITE_API_BASE_URL=https://api.example.com/api/v1 -t learnanywhere-frontend .
# VITE_* values are compiled into the bundle at build time (they are public, never put secrets here).

# ---- Stage 1: build ----
FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
ARG VITE_API_BASE_URL=http://localhost:8080/api/v1
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL
RUN npm run build

# ---- Stage 2: serve ----
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
