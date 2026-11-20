package com.Kairos.Backend.config;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) 
        throws Exception{
        return http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/auth/login", "/auth/cadastro")
                .permitAll()
                // TODO(provisório): libera toda a API sem login enquanto o JWT não está pronto.
                // O frontend (Painel, Upload) e o script Python chamam /api/** sem token.
                // Quando o login estiver funcionando, apague esta linha: tudo em /api/**
                // volta a cair no anyRequest().authenticated() logo abaixo e passa a exigir o token.
                // "/error": quando a API responde 400 ou 404, o Spring repassa para a rota /error montar a resposta.
                // Se /error exigir login, todo erro vira 401 e o frontend não vê a mensagem real.
                // Esta parte pode ficar mesmo depois do JWT pronto.
                .requestMatchers("/api/**", "/error")
                .permitAll()
                .anyRequest()
                .authenticated()
            )
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .csrf(csrf -> csrf.disable()
            )
            .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults())
            )
            .build();
        }
        @Value("${jwt.secret}")
        private String secret;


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
        //
        // O que AINDA FALTA para o login funcionar (fica para você):
        //   - um JwtEncoder (o par deste decoder) para GERAR o token;
        //   - o endpoint /auth/login: confere a senha (UsuarioService.loginUsuario) e devolve o token;
        //   - o endpoint /auth/cadastro.
        @Bean
        JwtDecoder jwtDecoder(SecretKey jwtSecretKey){
            return NimbusJwtDecoder.withSecretKey(jwtSecretKey).build();
        }
}   
