<script setup>
import { RouterLink, useRouter } from 'vue-router'
import KairosMark from './KairosMark.vue'
import { useAuthStore } from '../Stores/authStore.js'

const router = useRouter()
const auth = useAuthStore()

function sair() {
  auth.logout()
  router.push('/login')
}
</script>

<template>
  <header class="border-b border-white/10">
    <div class="kairos-container flex h-16 items-center justify-between gap-3 sm:gap-6">
      <RouterLink to="/" class="shrink-0 text-kairos-white" aria-label="Kairos, voltar ao início">
        <KairosMark class="max-sm:hidden" />
        <KairosMark compact class="sm:hidden" />
      </RouterLink>
      <!-- Em telas estreitas o menu rola para o lado em vez de quebrar a linha. -->
      <nav aria-label="Principal" class="nav flex min-w-0 items-center overflow-x-auto text-sm sm:gap-2">
        <RouterLink to="/painel" class="nav-link">Painel</RouterLink>
        <RouterLink to="/clientes" class="nav-link">Clientes</RouterLink>
        <RouterLink to="/inteligencia" class="nav-link"><span class="max-sm:hidden">Inteligência</span><span class="sm:hidden">Sinais</span></RouterLink>
        <RouterLink to="/cenarios" class="nav-link">Cenários</RouterLink>
        <RouterLink to="/consultores" class="nav-link">Consultores</RouterLink>
        <RouterLink to="/upload" class="nav-link"><span class="max-sm:hidden">Enviar planilha</span><span class="sm:hidden">Enviar</span></RouterLink>
        <button type="button" class="nav-link" @click="sair">Sair</button>
      </nav>
    </div>
  </header>
</template>

<style scoped>
.nav {
  scrollbar-width: none;
}
.nav::-webkit-scrollbar {
  display: none;
}
.nav-link {
  display: inline-flex;
  align-items: center;
  min-height: 2.5rem;
  padding-inline: 0.5rem;
  color: var(--muted);
  white-space: nowrap;
  transition: color 0.2s var(--ease-out);
}
.nav-link:hover,
.nav-link.router-link-active {
  color: var(--white);
}
.nav-link.router-link-active {
  text-decoration: underline;
  text-decoration-color: rgba(244, 242, 237, 0.4);
  text-underline-offset: 0.45em;
}
</style>
