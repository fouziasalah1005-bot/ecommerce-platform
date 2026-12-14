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

// ÉTAPE 7 — Configuration de Spring Security : la chaîne de filtres que traverse chaque requête HTTP.
// Le partage des rôles :
//   - cette classe répond à "QUI es-tu ?" (authentification) : on exige seulement un utilisateur reconnu ;
//   - les @PreAuthorize des controllers répondent à "AS-TU LE DROIT ?" (autorisation).
// @EnableMethodSecurity active justement les annotations @PreAuthorize / @PostAuthorize.
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    // Accessibles sans identité : santé du service et métriques Prometheus. Kong ne route que /api/**,
    // ces adresses ne sont donc joignables que depuis le réseau interne (sondes Docker et Kubernetes, Prometheus).
    private static final String[] PUBLIC_ENDPOINTS = {"/actuator/health/**", "/actuator/info", "/actuator/prometheus", "/error"};

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            @Value("${gateway.shared-secret}") String gatewaySharedSecret) throws Exception {
        return http
                // CSRF protège les sites qui s'appuient sur un cookie de session envoyé automatiquement par le navigateur.
                // Ici, l'identité arrive dans des en-têtes posés par Kong à partir d'un jeton Bearer, jamais d'un cookie :
                // la protection est inutile.
                // On désactive aussi les modes de connexion intégrés (basic, formulaire, logout) : c'est le rôle de Keycloak.
                .csrf(AbstractHttpConfigurer::disable) // NOSONAR java:S4502 : API sans état, aucun cookie (voir ci-dessus)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                // STATELESS : aucune session HTTP, aucun cookie JSESSIONID. Chaque requête apporte sa propre identité.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Notre filtre passe avant AnonymousAuthenticationFilter, qui marquerait sinon la requête comme anonyme.
                .addFilterBefore(new GatewayAuthenticationFilter(gatewaySharedSecret), AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .anyRequest().authenticated())
                // Sans identité : 401 "qui es-tu ?". Spring renverrait 403 par défaut ; or 403 signifie
                // "je sais qui tu es, mais c'est interdit", ce qui est réservé aux refus des @PreAuthorize.
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }
}
