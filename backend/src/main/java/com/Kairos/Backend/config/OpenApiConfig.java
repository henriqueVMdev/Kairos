package com.Kairos.Backend.config;

import java.util.List;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

// Documentação da API (Swagger UI em /swagger-ui.html, especificação em /v3/api-docs).
//
// Como testar pela tela: 1) abra POST /api/auth/login, "Try it out", entre com e-mail e senha e copie o campo "token";
// 2) clique em "Authorize" (cadeado, no topo), cole SÓ o token (sem a palavra Bearer) e confirme;
// 3) agora todas as rotas com cadeado respondem como o front: GET para qualquer perfil, o resto só para CONSULTOR.
@Configuration
public class OpenApiConfig {

    private static final String ESQUEMA_JWT = "jwt";

    @Bean
    public OpenAPI openApi() {
        return new OpenAPI()
            .info(new Info()
                .title("Kairós: API")
                .version("1.0")
                .description("""
                    API do Kairós (CTI Insights): carteira de clientes, contratos, sinais, previsões e cenários.

                    **Como usar:** faça login em `POST /api/auth/login`, copie o `token` da resposta, clique em **Authorize** \
                    e cole o token. As rotas de consulta (GET) servem a qualquer usuário logado; criar, editar, excluir e \
                    enviar planilha exigem o perfil CONSULTOR (403 para os outros).

                    O backend só valida e repassa: quem grava os dados da carteira é o serviço Python."""))
            .components(new Components().addSecuritySchemes(ESQUEMA_JWT, new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")
                .description("Token devolvido por POST /api/auth/login. Cole só o token, sem a palavra Bearer.")))
            // Todas as rotas pedem o token por padrão (o cadeado); as abertas são destravadas no customizador abaixo.
            .addSecurityItem(new SecurityRequirement().addList(ESQUEMA_JWT));
    }

    // Login e "Criar conta" são abertos: tira o cadeado deles para a tela não sugerir que precisam de token.
    @Bean
    public OpenApiCustomizer rotasAbertas() {
        return openApi -> openApi.getPaths().forEach((caminho, item) -> {
            if (caminho.equals("/api/auth/login") || caminho.equals("/api/auth/registro")) {
                item.readOperations().forEach(operacao -> operacao.setSecurity(List.of()));
            }
        });
    }
}
