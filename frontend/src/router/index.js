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

const routes = [ 
    {path: '/', name: 'home', component: Home},
    {path: '/login', name: 'login', component: LoginPage},
    // meta.requerLogin: o guard lá embaixo manda para /login quem não está logado.
    {path: '/upload', name: 'upload', component: Upload, meta: {requerLogin: true}},
    {path: '/painel', name: 'painel', component: Painel, meta: {requerLogin: true}},
    {path: '/clientes', name: 'clientes', component: Clientes, meta: {requerLogin: true}},
    // :id é um parâmetro: /clientes/7 abre o cliente 7 (lido com useRoute().params.id)
    {path: '/clientes/:id', name: 'cliente', component: ClienteDetalhe, props: true, meta: {requerLogin: true}},
    {path: '/inteligencia', name: 'inteligencia', component: Inteligencia, meta: {requerLogin: true}},
    {path: '/consultores', name: 'consultores', component: Consultores, meta: {requerLogin: true}},
    {path: '/cenarios', name: 'cenarios', component: Cenarios, meta: {requerLogin: true}},
    {path: '/precos', name: 'precos', component: Precos, meta: {requerLogin: true}},
    {path: '/necessidades', name: 'necessidades', component: Necessidades, meta: {requerLogin: true}},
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
    // Já logado não precisa ver o login de novo.
    if (to.name === 'login' && auth.logado){
        return '/painel'
    }
})

export default router