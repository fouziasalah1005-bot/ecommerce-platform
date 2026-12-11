package com.ecommerce.paiement.config;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.client.OAuth2ClientHttpRequestInterceptor;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Configuration
public class RestClientConfig {

    private static final String KEYCLOAK_REGISTRATION_ID = "keycloak";

    // Le jeton du service n'appartient à aucun utilisateur : Spring le range sous ce nom technique,
    // et le même jeton est réutilisé pour tous les appels tant qu'il n'a pas expiré.
    private static final Authentication SERVICE_PRINCIPAL = new AnonymousAuthenticationToken(
            "paiement-service", "paiement-service", AuthorityUtils.createAuthorityList("ROLE_SERVICE"));

    // Recopie l'id de corrélation de la requête en cours (mis dans le MDC par GatewayAuthenticationFilter) :
    // Kong le garde au lieu d'en générer un nouveau, et l'appel vers commande-service porte le même id dans les logs.
    private static final ClientHttpRequestInterceptor CORRELATION_ID_RELAY = (request, body, execution) -> {
        String correlationId = MDC.get("correlationId");
        if (correlationId != null && !"-".equals(correlationId)) {
            request.getHeaders().set("X-Correlation-ID", correlationId);
        }
        return execution.execute(request, body);
    };

    @Value("${commande-service.url}")
    private String commandeServiceUrl;

    // ÉTAPE 8 — Flux "client_credentials" : le service s'authentifie lui-même auprès de Keycloak avec son
    // client_id et son client_secret (application.yml), sans aucun utilisateur ni navigateur.
    // Keycloak renvoie un jeton dont le sub est le compte de service "service-account-paiement-service",
    // avec le rôle SERVICE. Spring garde ce jeton en mémoire et en redemande un quand il expire.
    @Bean
    OAuth2AuthorizedClientManager authorizedClientManager(ClientRegistrationRepository clientRegistrationRepository,
                                                          OAuth2AuthorizedClientService authorizedClientService) {
        var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(
                clientRegistrationRepository, authorizedClientService);
        manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder().clientCredentials().build());
        return manager;
    }

    // ÉTAPE 8 — "Token relay" : on recopie l'en-tête Authorization de la requête reçue (celle du navigateur,
    // transmise par Kong) sur l'appel vers commande-service. Kong revérifie ce jeton, puis pose X_USER_ID et
    // X_ROLE_ID de l'utilisateur : commande-service applique alors les droits du client, pas ceux du service.
    @Bean
    RestClient commandeUserRestClient(RestClient.Builder builder) {
        ClientHttpRequestInterceptor tokenRelay = (request, body, execution) -> {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
                String authorization = attributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                if (authorization != null) {
                    request.getHeaders().set(HttpHeaders.AUTHORIZATION, authorization);
                }
            }
            return execution.execute(request, body);
        };
        return builder.clone().baseUrl(commandeServiceUrl).requestInterceptor(tokenRelay)
                .requestInterceptor(CORRELATION_ID_RELAY).build();
    }

    // ÉTAPE 8 — Appels avec le jeton du service : l'intercepteur OAuth2 de Spring ajoute
    // "Authorization: Bearer <jeton du service>" en l'obtenant auprès de Keycloak si besoin.
    @Bean
    RestClient commandeServiceRestClient(RestClient.Builder builder, OAuth2AuthorizedClientManager authorizedClientManager) {
        var oauth2 = new OAuth2ClientHttpRequestInterceptor(authorizedClientManager);
        oauth2.setClientRegistrationIdResolver(request -> KEYCLOAK_REGISTRATION_ID);
        oauth2.setPrincipalResolver(request -> SERVICE_PRINCIPAL);
        return builder.clone().baseUrl(commandeServiceUrl).requestInterceptor(oauth2)
                .requestInterceptor(CORRELATION_ID_RELAY).build();
    }
}
