package com.ecommerce.paiement.client;

import com.ecommerce.paiement.client.dto.CommandeClientResponse;
import com.ecommerce.paiement.client.dto.StatutCommandeClientRequest;
import com.ecommerce.paiement.exception.RemoteServiceException;
import com.ecommerce.paiement.exception.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Client HTTP de commande-service.
 * <ul>
 *     <li>{@link #recupererPourUtilisateur} : relaie le jeton de l'utilisateur, ce sont donc ses droits
 *     (règles {@code @PreAuthorize} de commande-service) qui s'appliquent ;</li>
 *     <li>{@link #marquerPayee} : utilise le jeton technique client_credentials (rôle SERVICE).</li>
 * </ul>
 */
@Component
public class CommandeClient {

    private static final String COMMANDE_URI = "/api/commandes/{id}";
    
    private final RestClient userRestClient;
    private final RestClient serviceRestClient;

    public CommandeClient(@Qualifier("commandeUserRestClient") RestClient userRestClient,
                          @Qualifier("commandeServiceRestClient") RestClient serviceRestClient) {
        this.userRestClient = userRestClient;
        this.serviceRestClient = serviceRestClient;
    }

    public CommandeClientResponse recupererPourUtilisateur(Long commandeId) {
        try {
            return userRestClient.get()
                    .uri(COMMANDE_URI, commandeId)
                    .retrieve()
                    .body(CommandeClientResponse.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw new ResourceNotFoundException("Commande", commandeId);
        } catch (HttpClientErrorException.Forbidden e) {
            throw new AccessDeniedException("La commande " + commandeId + " n'appartient pas à l'utilisateur");
        } catch (RestClientException e) {
            throw new RemoteServiceException("commande-service indisponible", e);
        }
    }

    public void marquerPayee(Long commandeId) {
        try {
            serviceRestClient.patch()
                    .uri(COMMANDE_URI, commandeId)
                    .body(StatutCommandeClientRequest.payee())
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new RemoteServiceException("Impossible de mettre à jour le statut de la commande " + commandeId, e);
        }
    }
}
