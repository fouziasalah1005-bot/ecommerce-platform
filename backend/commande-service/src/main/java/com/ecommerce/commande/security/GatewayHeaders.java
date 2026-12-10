package com.ecommerce.commande.security;

/** En-têtes d'identité ajoutés par la gateway Kong après vérification du JWT. */
public final class GatewayHeaders {

    /** Identifiant technique de l'utilisateur (claim {@code sub}). */
    public static final String USER_ID = "X-User-Id";

    /** Nom de l'utilisateur (claim {@code preferred_username}). */
    public static final String USER_NAME = "X-User-Name";

    /** Rôles du realm, séparés par des virgules (claim {@code realm_access.roles}). */
    public static final String USER_ROLES = "X-User-Roles";

    /** Secret partagé : prouve que la requête a bien traversé Kong. */
    public static final String GATEWAY_SECRET = "X-Gateway-Secret";

    private GatewayHeaders() {
    }
}
