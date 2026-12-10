package com.ecommerce.paiement.client.dto;

public record StatutCommandeClientRequest(String statut) {

    public static StatutCommandeClientRequest payee() {
        return new StatutCommandeClientRequest("PAYEE");
    }
}
