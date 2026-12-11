package com.ecommerce.paiement.service;

import com.ecommerce.paiement.dto.request.PaiementRequest;
import com.ecommerce.paiement.dto.response.PaiementResponse;

import java.util.List;

public interface PaiementService {

    PaiementResponse payer(PaiementRequest request);

    /**
     * @param clientId filtre optionnel sur le client ({@code null} = tous)
     * @param commandeId     filtre optionnel sur la commande ({@code null} = toutes)
     */
    List<PaiementResponse> rechercher(String clientId, Long commandeId);

    PaiementResponse trouverParId(Long id);
}
