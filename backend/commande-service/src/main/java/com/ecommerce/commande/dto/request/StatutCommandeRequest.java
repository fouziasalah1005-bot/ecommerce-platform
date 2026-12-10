package com.ecommerce.commande.dto.request;

import com.ecommerce.commande.entity.enums.StatutCommande;
import jakarta.validation.constraints.NotNull;

/** Corps d'un {@code PATCH /api/commandes/{id}} : modification partielle du statut. */
public record StatutCommandeRequest(@NotNull StatutCommande statut) {
}
