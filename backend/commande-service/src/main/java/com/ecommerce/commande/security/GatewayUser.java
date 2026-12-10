package com.ecommerce.commande.security;

import org.springframework.security.core.AuthenticatedPrincipal;

/**
 * Principal de l'objet {@code Authentication} : l'utilisateur tel que transmis par Kong.
 * {@link #getName()} renvoie le nom d'utilisateur, donc {@code authentication.getName()} aussi.
 */
public record GatewayUser(String id, String username) implements AuthenticatedPrincipal {

    @Override
    public String getName() {
        return username;
    }
}
