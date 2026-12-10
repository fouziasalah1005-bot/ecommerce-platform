package com.ecommerce.paiement.client.dto;

import java.math.BigDecimal;

/** Vue partielle d'une commande renvoyée par commande-service. */
public record CommandeClientResponse(Long id, String clientUsername, String statut, BigDecimal montantTotal) {

    public static final String STATUT_EN_ATTENTE = "EN_ATTENTE_PAIEMENT";

    public boolean estEnAttenteDePaiement() {
        return STATUT_EN_ATTENTE.equals(statut);
    }
}
