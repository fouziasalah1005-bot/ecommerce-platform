package com.ecommerce.commande.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

/**
 * Chaîne de filtres : <b>authentification uniquement</b>.
 * <p>
 * Le JWT est vérifié par Kong, qui transmet l'identité dans des en-têtes ({@link GatewayHeaders}).
 * {@link GatewayAuthenticationFilter} construit l'objet {@code Authentication} à partir de ces en-têtes
 * et le place dans le {@code SecurityContext}.
 * <p>
 * Les règles d'<b>autorisation</b> sont portées par {@code @PreAuthorize} sur les controllers.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] PUBLIC_ENDPOINTS = {"/actuator/health/**", "/actuator/info", "/actuator/prometheus", "/error"};

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            @Value("${gateway.shared-secret}") String gatewaySharedSecret) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new GatewayAuthenticationFilter(gatewaySharedSecret), AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .anyRequest().authenticated())
                // Requête non authentifiée : 401 (et non 403 par défaut)
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }
}
