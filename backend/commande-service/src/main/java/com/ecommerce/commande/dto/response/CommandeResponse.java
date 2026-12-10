package com.ecommerce.commande.dto.response;

import com.ecommerce.commande.entity.enums.StatutCommande;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record CommandeResponse(
        Long id,
        String clientUsername,
        Instant dateCreation,
        StatutCommande statut,
        BigDecimal montantTotal,
        List<LigneCommandeResponse> lignes) {
}
