package com.ecommerce.commande.dto.response;

import java.math.BigDecimal;

public record LigneCommandeResponse(String produit, int quantite, BigDecimal prixUnitaire) {
}
