package com.Kairos.Backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.Kairos.Backend.service.FotografiaService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// Atualiza a fotografia do dia depois de QUALQUER alteração em clientes ou contratos.
//
// Por que um interceptor e não uma chamada em cada service: são muitos pontos que mudam a carteira
// (envio de planilha, edição, contrato novo, mudança de status, exclusões). Um interceptor fica no
// caminho de todas essas requisições, então não dá para esquecer nenhum, nem os que vierem depois.
//
// HandlerInterceptor: o Spring chama afterCompletion depois que o controller terminou e a transação
// do service já foi gravada no banco.
@Configuration
public class FotografiaAutomatica implements WebMvcConfigurer, HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(FotografiaAutomatica.class);

    private final FotografiaService fotografiaService;

    public FotografiaAutomatica(FotografiaService fotografiaService) {
        this.fotografiaService = fotografiaService;
    }

    // Registra este interceptor só nas rotas que alteram a carteira.
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/clientes/**", "/api/contratos/**");
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        boolean alterou = !"GET".equals(request.getMethod()) && ex == null && response.getStatus() < 400;
        if (!alterou) {
            return;
        }
        try {
            fotografiaService.registrarHoje();
        } catch (RuntimeException e) {
            // A alteração do usuário já foi gravada; uma falha na fotografia não pode virar erro para ele.
            log.warn("Não foi possível atualizar a fotografia do dia: {}", e.getMessage());
        }
    }
}
