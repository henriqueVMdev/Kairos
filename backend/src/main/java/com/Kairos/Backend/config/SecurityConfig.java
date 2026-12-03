package com.Kairos.Backend.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

// Quem pode chamar o quê. A autorização é decidida AQUI, num lugar só, e não em cada controller.
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtFiltro jwtFiltro) throws Exception {
        return http
            .authorizeHttpRequests(auth -> auth
                // Login é a única rota da API aberta: é ela que entrega o token.
                // "/error": quando algo dá errado fora dos controllers, o Spring repassa para /error montar a resposta.
                // /api/auth/registro: "Criar conta" aberto; só cria CONSULTOR (ver UsuarioController.registro).
                .requestMatchers("/api/auth/login", "/api/auth/registro", "/api/saude", "/error").permitAll()
                // Documentação da API (Swagger UI e a especificação OpenAPI): a página é aberta, mas as rotas que ela
                // chama continuam pedindo o token (botão "Authorize"). Ver OpenApiConfig.
                .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
                // GET (consultar) = qualquer usuário logado, CONSULTOR ou CLIENTE.
                .requestMatchers(HttpMethod.GET, "/api/**").authenticated()
                // Simulação de cenários: é POST (leva as premissas no corpo), mas não grava nada.
                .requestMatchers(HttpMethod.POST, "/api/cenarios/**").authenticated()
                // Todo o resto (criar, editar, excluir, enviar planilha, cadastrar usuário) só para CONSULTOR.
                // hasRole("CONSULTOR") procura a permissão "ROLE_CONSULTOR", que o JwtFiltro cria a partir do token.
                .requestMatchers("/api/**").hasRole("CONSULTOR")
                .anyRequest().authenticated())
            // STATELESS: o servidor não guarda sessão. Cada requisição se identifica sozinha pelo token.
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // CSRF protege sessões com cookie. Aqui o login vai no cabeçalho Authorization, então não se aplica.
            .csrf(csrf -> csrf.disable())
            // CORS: deixa o front publicado em OUTRO endereço chamar a API (ver corsConfigurationSource).
            .cors(Customizer.withDefaults())
            // O JwtFiltro roda antes do filtro padrão de login do Spring e diz quem é o usuário.
            .addFilterBefore(jwtFiltro, UsernamePasswordAuthenticationFilter.class)
            // Sem token (ou token inválido/vencido) -> 401. Logado mas sem permissão -> 403.
            // As duas respostas saem no mesmo formato JSON dos outros erros (TratamentoDeErros).
            .exceptionHandling(erros -> erros
                .authenticationEntryPoint((req, resp, e) -> TratamentoDeErros.escrever(resp, req,
                    HttpStatus.UNAUTHORIZED, "Faça login para continuar."))
                .accessDeniedHandler((req, resp, e) -> TratamentoDeErros.escrever(resp, req,
                    HttpStatus.FORBIDDEN, "Seu perfil só pode consultar os dados. Peça a um consultor para fazer esta alteração.")))
            .build();
    }

    // CORS (Cross-Origin Resource Sharing).
    // O navegador só deixa uma página de https://front.exemplo chamar https://api.exemplo se a API disser
    // que aceita aquela origem. Em desenvolvimento não precisa: o proxy do Vite faz front e API parecerem
    // o mesmo endereço. Em produção (VITE_API_URL apontando para outro endereço), precisa.
    // KAIROS_CORS_ORIGENS no .env: endereços do front separados por vírgula, sem barra no fim.
    @Value("${kairos.cors.origens}")
    private List<String> origensCors;

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origensCors);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        // Os dois cabeçalhos que o front manda: o token e o tipo do corpo (JSON).
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    // BCrypt (com o prefixo {bcrypt} no hash, para dar para trocar de algoritmo no futuro sem perder as senhas).
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
