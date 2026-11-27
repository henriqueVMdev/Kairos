# Front Vue: o Node gera o dist/, o nginx serve os arquivos e repassa /api para o backend.
# Mesmo endereço para site e API: sem CORS e sem VITE_API_URL.
FROM node:22-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
