package com.ecommerce.commande.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record LigneCommandeRequest(
        @NotBlank String produit,
        @Min(1) int quantite,
        @NotNull @DecimalMin("0.01") BigDecimal prixUnitaire) {
}
