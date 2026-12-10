package com.ecommerce.paiement.dto.response;

import com.ecommerce.paiement.entity.enums.MoyenPaiement;
import com.ecommerce.paiement.entity.enums.StatutPaiement;

import java.math.BigDecimal;
import java.time.Instant;

public record PaiementResponse(
        Long id,
        Long commandeId,
        String clientUsername,
        BigDecimal montant,
        MoyenPaiement moyen,
        StatutPaiement statut,
        String carteMasquee,
        String referenceTransaction,
        String motifRefus,
        Instant datePaiement) {
}
