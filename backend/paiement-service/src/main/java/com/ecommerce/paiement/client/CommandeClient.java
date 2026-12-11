package com.ecommerce.paiement.client;

import com.ecommerce.paiement.client.dto.CommandeClientResponse;
import com.ecommerce.paiement.client.dto.StatutCommandeClientRequest;
import com.ecommerce.paiement.exception.RemoteServiceException;
import com.ecommerce.paiement.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

// ÉTAPE 8 — Appels de paiement-service vers commande-service. Un service n'est pas un navigateur :
// il doit lui aussi présenter un jeton, et l'appel passe par Kong comme les autres (ÉTAPE 6 puis 7 côté commande).
// Deux identités différentes selon l'appel :
//   1. recupererPourUtilisateur : avec le jeton DE L'UTILISATEUR. commande-service voit donc le client lui-même
//      et applique ses règles : si la commande n'est pas à lui, il répond 403, converti ici en refus du paiement ;
//   2. marquerPayee : avec le jeton DU SERVICE (rôle SERVICE). Seul ce rôle a le droit de passer une commande
//      à PAYEE : le client ne peut pas le faire lui-même.
@Component
public class CommandeClient {

    private static final Logger log = LoggerFactory.getLogger(CommandeClient.class);

    private static final String COMMANDE_URI = "/api/commandes/{id}";
    
    private final RestClient userRestClient;
    private final RestClient serviceRestClient;

    public CommandeClient(@Qualifier("commandeUserRestClient") RestClient userRestClient,
                          @Qualifier("commandeServiceRestClient") RestClient serviceRestClient) {
        this.userRestClient = userRestClient;
        this.serviceRestClient = serviceRestClient;
    }

    public CommandeClientResponse recupererPourUtilisateur(Long commandeId) {
        log.info("Appel commande-service via Kong : GET commande {} avec le jeton de l'utilisateur (token relay)", commandeId);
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
        log.info("Appel commande-service via Kong : PATCH commande {} -> PAYEE avec le jeton du service (rôle SERVICE)", commandeId);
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
