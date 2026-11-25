package com.Kairos.Backend.config;

import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)
        throws Exception{
        return http
            .authorizeHttpRequests(auth -> auth
                // Login é a única rota da API aberta: é ela que entrega o token.
                // Fica dentro de /api para o proxy do Vite (vite.config.js) e o api.js do front
                // tratarem tudo pelo mesmo prefixo.
                // "/error": quando a API responde 400 ou 404, o Spring repassa para a rota /error montar a resposta.
                // Se /error exigir login, todo erro vira 401 e o frontend não vê a mensagem real.
                .requestMatchers("/api/auth/login", "/error")
                .permitAll()
                // GET (consultar) = qualquer usuário logado, CONSULTOR ou CLIENTE.
                .requestMatchers(HttpMethod.GET, "/api/**")
                .authenticated()
                // Simulação de cenários: é POST (leva as premissas no corpo), mas não grava nada.
                // Consultar e simular é permitido a qualquer usuário logado.
                .requestMatchers(HttpMethod.POST, "/api/cenarios/**")
                .authenticated()
                // Todo o resto (POST, PUT, PATCH: criar, editar, enviar planilha, cadastrar usuário)
                // só para CONSULTOR. O CLIENTE só consulta (PRODUCT.md).
                // "SCOPE_CONSULTOR": o Spring lê o claim "scope" do token (UsuarioService.gerarToken)
                // e transforma cada valor numa permissão com o prefixo SCOPE_.
                .requestMatchers("/api/**")
                .hasAuthority("SCOPE_CONSULTOR")
                .anyRequest()
                .authenticated()
            )
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .csrf(csrf -> csrf.disable()
            )
            // CORS: deixa o front publicado em OUTRO endereço chamar a API (ver corsConfigurationSource lá embaixo).
            // Vem antes da checagem de login: a pergunta "posso?" do navegador (OPTIONS) não leva token.
            .cors(Customizer.withDefaults()
            )
            // Resource server: em toda requisição, lê o "Authorization: Bearer <token>",
            // confere a assinatura com o JwtDecoder lá embaixo e descobre quem é o usuário.
            // Sem token ou com token inválido/vencido -> 401. Token válido mas sem permissão -> 403.
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults())
            )
            .build();
        }
        @Value("${jwt.secret}")
        private String secret;


        // CORS (Cross-Origin Resource Sharing).
        // O navegador só deixa uma página de https://front.exemplo chamar https://api.exemplo se a API disser
        // que aceita aquela origem. Em desenvolvimento não precisa: o proxy do Vite faz front e API parecerem
        // o mesmo endereço. Em produção (VITE_API_URL apontando para outro endereço), precisa.
        //
        // KAIROS_CORS_ORIGENS no .env: endereços do front separados por vírgula, sem barra no fim.
        //   KAIROS_CORS_ORIGENS=https://kairos.azurestaticapps.net,http://localhost:5173
        // Origem fora da lista: o Spring responde 403 e o navegador bloqueia.
        @Value("${kairos.cors.origens}")
        private List<String> origensCors;

        @Bean
        CorsConfigurationSource corsConfigurationSource(){
            CorsConfiguration config = new CorsConfiguration();
            config.setAllowedOrigins(origensCors);
            config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
            // Os dois cabeçalhos que o api.js manda: o token e o tipo do corpo (JSON).
            config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
            // Sem cookies: o login vai no cabeçalho Authorization, então não precisa de allowCredentials.
            UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
            source.registerCorsConfiguration("/api/**", config);
            return source;
        }

        @Bean
        PasswordEncoder passwordEncoder(){
            return PasswordEncoderFactories.createDelegatingPasswordEncoder();
        }

        @Bean
        SecretKey jwtSecretKey(){
            return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        }

        // JwtDecoder: é quem LÊ e confere a assinatura do token que chega no header
        // "Authorization: Bearer <token>". O .oauth2ResourceServer(jwt) lá em cima exige este bean;
        // sem ele o backend nem sobe ("required a bean of type JwtDecoder").
        // Ele usa a mesma SecretKey (HmacSHA256) que você criou acima.
        @Bean
        JwtDecoder jwtDecoder(SecretKey jwtSecretKey){
            return NimbusJwtDecoder.withSecretKey(jwtSecretKey).build();
        }

        // JwtEncoder: o par do decoder. É quem GERA (assina) o token no login (UsuarioService.gerarToken).
        // Mesma chave dos dois lados: o que o encoder assina, o decoder consegue conferir.
        // Por isso o JWT_SECRET precisa ter pelo menos 32 caracteres (256 bits, exigência do HmacSHA256)
        // e nunca pode ir para o GitHub: com ele, qualquer um fabricaria um token válido.
        @Bean
        JwtEncoder jwtEncoder(SecretKey jwtSecretKey){
            return NimbusJwtEncoder.withSecretKey(jwtSecretKey).build();
        }
}
