package com.ecommerce.paiement.config;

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

    /** Principal technique : le jeton client_credentials est partagé et non lié à un utilisateur. */
    private static final Authentication SERVICE_PRINCIPAL = new AnonymousAuthenticationToken(
            "paiement-service", "paiement-service", AuthorityUtils.createAuthorityList("ROLE_SERVICE"));

    @Value("${commande-service.url}")
    private String commandeServiceUrl;

    /** Obtient (et met en cache / renouvelle) les jetons client_credentials auprès de Keycloak. */
    @Bean
    OAuth2AuthorizedClientManager authorizedClientManager(ClientRegistrationRepository clientRegistrationRepository,
                                                          OAuth2AuthorizedClientService authorizedClientService) {
        var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(
                clientRegistrationRepository, authorizedClientService);
        manager.setAuthorizedClientProvider(OAuth2AuthorizedClientProviderBuilder.builder().clientCredentials().build());
        return manager;
    }

    /**
     * Appels avec le jeton de l'utilisateur courant (token relay) : on recopie l'en-tête
     * {@code Authorization} reçu de Kong. L'appel repasse par Kong, qui le revérifie
     * et pose les en-têtes d'identité de l'utilisateur pour commande-service.
     */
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
        return builder.clone().baseUrl(commandeServiceUrl).requestInterceptor(tokenRelay).build();
    }

    /** Appels avec le jeton technique du micro-service (client_credentials, rôle SERVICE), via Kong. */
    @Bean
    RestClient commandeServiceRestClient(RestClient.Builder builder, OAuth2AuthorizedClientManager authorizedClientManager) {
        var oauth2 = new OAuth2ClientHttpRequestInterceptor(authorizedClientManager);
        oauth2.setClientRegistrationIdResolver(request -> KEYCLOAK_REGISTRATION_ID);
        oauth2.setPrincipalResolver(request -> SERVICE_PRINCIPAL);
        return builder.clone().baseUrl(commandeServiceUrl).requestInterceptor(oauth2).build();
    }
}
