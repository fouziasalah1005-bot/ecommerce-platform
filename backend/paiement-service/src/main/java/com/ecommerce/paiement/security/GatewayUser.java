package com.ecommerce.paiement.security;

import org.springframework.security.core.AuthenticatedPrincipal;

// ÉTAPE 7 — Le "principal" : la représentation de l'utilisateur connecté dans Spring Security.
// Il ne contient que le sub reçu de Kong. getName() le renvoie : partout où le code ou une règle @PreAuthorize
// lit authentication.name, il obtient donc le sub de l'utilisateur.
public record GatewayUser(String id) implements AuthenticatedPrincipal {

    @Override
    public String getName() {
        return id;
    }
}
