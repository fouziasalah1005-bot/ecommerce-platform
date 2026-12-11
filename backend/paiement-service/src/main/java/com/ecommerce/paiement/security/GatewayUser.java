package com.ecommerce.paiement.security;

import org.springframework.security.core.AuthenticatedPrincipal;

/**
 * Principal de l'objet {@code Authentication} : l'utilisateur tel que transmis par Kong.
 * {@link #getName()} renvoie son identifiant (claim {@code sub}), donc {@code authentication.getName()} aussi.
 */
public record GatewayUser(String id) implements AuthenticatedPrincipal {

    @Override
    public String getName() {
        return id;
    }
}
