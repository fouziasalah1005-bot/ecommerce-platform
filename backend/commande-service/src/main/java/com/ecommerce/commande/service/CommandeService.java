package com.ecommerce.commande.service;

import com.ecommerce.commande.dto.request.CommandeRequest;
import com.ecommerce.commande.dto.response.CommandeResponse;
import com.ecommerce.commande.entity.enums.StatutCommande;

import java.util.List;

public interface CommandeService {

    CommandeResponse creer(CommandeRequest request, String clientUsername);

    /** @param clientUsername filtre optionnel ({@code null} = toutes les commandes) */
    List<CommandeResponse> rechercher(String clientUsername);

    CommandeResponse trouverParId(Long id);

    CommandeResponse modifierStatut(Long id, StatutCommande statut);
}
