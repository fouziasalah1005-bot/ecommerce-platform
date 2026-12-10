package com.ecommerce.paiement.dto.request;

import com.ecommerce.paiement.entity.enums.MoyenPaiement;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record PaiementRequest(
        @NotNull Long commandeId,
        @NotNull MoyenPaiement moyen,
        @Pattern(regexp = "\\d{16}", message = "Le numéro de carte doit contenir 16 chiffres") String numeroCarte) {

    @AssertTrue(message = "Le numéro de carte est obligatoire pour un paiement par carte")
    public boolean isNumeroCarteFourniSiCarte() {
        return moyen != MoyenPaiement.CARTE || numeroCarte != null;
    }
}
