import { createRouter, createWebHistory } from 'vue-router';

// Cada tela é carregada só quando alguém abre a rota: () => import(...) vira um arquivo .js separado no build.
// Assim quem abre o login não baixa o código da landing (three.js, animações) nem o leitor de Excel (xlsx).
const Home = () => import('../Views/Home.vue')
const LoginPage = () => import('../Views/LoginPage.vue')
const Upload = () => import('../Views/Upload.vue')
const Painel = () => import('../Views/Painel.vue')
const Clientes = () => import('../Views/Clientes.vue')
const ClienteDetalhe = () => import('../Views/ClienteDetalhe.vue')
const Inteligencia = () => import('../Views/Inteligencia.vue')
const Consultores = () => import('../Views/Consultores.vue')
const Cenarios = () => import('../Views/Cenarios.vue')
const Precos = () => import('../Views/Precos.vue')
const Necessidades = () => import('../Views/Necessidades.vue')
import { useAuthStore } from '../Stores/authStore.js'

// O Swagger do backend não mora no site (frontend): fica no endereço da API, em /swagger-ui.html.
// Com VITE_API_URL ("https://.../api") tira o "/api"; em desenvolvimento o backend está em localhost:8080.
const API = import.meta.env?.VITE_API_URL ?? '/api'
const URL_SWAGGER = API.startsWith('http') ? API.replace(/\/api\/?$/, '') + '/swagger-ui.html' : 'http://localhost:8080/swagger-ui.html'

const routes = [ 
    {path: '/', name: 'home', component: Home},
    {path: '/login', name: 'login', component: LoginPage, meta: {titulo: 'Entrar'}},
    // meta.requerLogin: o guard lá embaixo manda para /login quem não está logado.
    {path: '/upload', name: 'upload', component: Upload, meta: {titulo: 'Enviar planilha', requerLogin: true}},
    {path: '/painel', name: 'painel', component: Painel, meta: {titulo: 'Painel', requerLogin: true}},
    // O mesmo painel, só com os clientes que vieram naquela planilha (o seletor do Painel leva para cá).
    {path: '/painel/planilha/:envioId(\\d+)', name: 'painel-planilha', component: Painel, props: true, meta: {titulo: 'Painel da planilha', requerLogin: true}},
    {path: '/clientes', name: 'clientes', component: Clientes, meta: {titulo: 'Clientes', requerLogin: true}},
    // :id é um parâmetro: /clientes/7 abre o cliente 7 (lido com useRoute().params.id)
    {path: '/clientes/:id', name: 'cliente', component: ClienteDetalhe, props: true, meta: {titulo: 'Cliente', requerLogin: true}},
    {path: '/inteligencia', name: 'inteligencia', component: Inteligencia, meta: {titulo: 'Inteligência', requerLogin: true}},
    {path: '/consultores', name: 'consultores', component: Consultores, meta: {titulo: 'Consultores', requerLogin: true}},
    {path: '/cenarios', name: 'cenarios', component: Cenarios, meta: {titulo: 'Cenários', requerLogin: true}},
    {path: '/precos', name: 'precos', component: Precos, meta: {titulo: 'Preços dos serviços', requerLogin: true}},
    {path: '/necessidades', name: 'necessidades', component: Necessidades, meta: {titulo: 'Necessidades por segmento', requerLogin: true}},
    // Atalho: quem digita <site>/swagger cai na documentação da API (o guard abaixo deixa passar, ela é aberta).
    {path: '/swagger', name: 'swagger', beforeEnter: () => { window.location.assign(URL_SWAGGER); return false }, component: Home},
    // Qualquer outro caminho que não existe: volta para o início (logado, o início é o Painel) em vez de uma tela preta vazia.
    {path: '/:pathMatch(.*)*', redirect: '/'},
]

const router = createRouter({
    history: createWebHistory(),
    routes
})

router.beforeEach((to) => {
    // O guard só esconde as telas: quem protege os dados de verdade é o backend (401 sem token).
    const auth = useAuthStore()

    if (to.meta.requerLogin && !auth.logado){
        // "volta" lembra a tela pedida, para o login levar de volta para ela.
        return {path: '/login', query: {volta: to.fullPath}}
    }
    // Logado, a página principal é o Painel: a landing é só para quem ainda não entrou.
    if (to.name === 'home' && auth.logado){
        return '/painel'
    }
    // Já logado não precisa ver o login de novo.
    if (to.name === 'login' && auth.logado){
        return '/painel'
    }
})

// Título da aba: "Painel — Kairos". Ajuda a achar a aba certa e é o primeiro texto que o leitor de tela anuncia.
// A landing (/) usa o título do index.html. A ficha do cliente troca para o nome dele quando carrega (ClienteDetalhe).
const TITULO_PADRAO = document.title
router.afterEach((to) => {
    document.title = to.meta.titulo ? `${to.meta.titulo} — Kairos` : TITULO_PADRAO
})

export default router