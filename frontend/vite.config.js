import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import tailwindcss from '@tailwindcss/vite'
import path from "path";

export default defineConfig({
  plugins: [vue(), tailwindcss()],
  // Em desenvolvimento, tudo que começa com /api vai para o backend Spring Boot (porta 8080).
  // Para o navegador é o mesmo endereço do site, então não precisa configurar CORS no backend.
  server: {
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  resolve: {
    alias: {

    "@" : path.resolve(__dirname, "./src"),
    },
  },
})
