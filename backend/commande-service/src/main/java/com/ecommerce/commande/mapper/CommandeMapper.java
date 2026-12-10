package com.ecommerce.commande.mapper;

import com.ecommerce.commande.dto.request.CommandeRequest;
import com.ecommerce.commande.dto.response.CommandeResponse;
import com.ecommerce.commande.dto.response.LigneCommandeResponse;
import com.ecommerce.commande.entity.Commande;
import com.ecommerce.commande.entity.LigneCommande;
import org.springframework.stereotype.Component;

@Component
public class CommandeMapper {

    public Commande toEntity(CommandeRequest request, String clientUsername) {
        Commande commande = new Commande(clientUsername);
        request.lignes().forEach(ligne ->
                commande.ajouterLigne(new LigneCommande(ligne.produit(), ligne.quantite(), ligne.prixUnitaire())));
        return commande;
    }

    public CommandeResponse toResponse(Commande commande) {
        return new CommandeResponse(
                commande.getId(),
                commande.getClientUsername(),
                commande.getDateCreation(),
                commande.getStatut(),
                commande.getMontantTotal(),
                commande.getLignes().stream().map(this::toResponse).toList());
    }

    private LigneCommandeResponse toResponse(LigneCommande ligne) {
        return new LigneCommandeResponse(ligne.getProduit(), ligne.getQuantite(), ligne.getPrixUnitaire());
    }
}
