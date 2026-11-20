import { createRouter, createWebHistory } from 'vue-router';

import Home from '../Views/Home.vue'
import LoginPage from '../Views/LoginPage.vue'
import Upload from '../Views/Upload.vue'
import Painel from '../Views/Painel.vue'
import Clientes from '../Views/Clientes.vue'
import ClienteDetalhe from '../Views/ClienteDetalhe.vue'

const routes = [ 
    {path: '/', name: 'home', component: Home},
    {path: '/login', name: 'login', component: LoginPage},
    {path: '/upload', name: 'upload', component: Upload},
    {path: '/painel', name: 'painel', component: Painel},
    {path: '/clientes', name: 'clientes', component: Clientes},
    // :id é um parâmetro: /clientes/7 abre o cliente 7 (lido com useRoute().params.id)
    {path: '/clientes/:id', name: 'cliente', component: ClienteDetalhe, props: true},
]

const router = createRouter({
    history: createWebHistory(),
    routes
})

router.beforeEach((to) => {
    const logado = localStorage.getItem('cti_logado') === 'true'

    if (to.meta.requerLogin && !logado){
        return '/login'
    }
})

export default router