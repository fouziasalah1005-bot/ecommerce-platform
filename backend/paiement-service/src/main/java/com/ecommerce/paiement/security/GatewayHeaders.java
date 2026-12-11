package com.ecommerce.paiement.security;

/**
 * En-têtes d'identité ajoutés par la gateway Kong après vérification du JWT.
 * <p>
 * Kong efface toute valeur envoyée par le client avant de poser les siennes (anti-usurpation).
 */
public final class GatewayHeaders {

    /** Identifiant de l'utilisateur : claim {@code sub} du jeton. Sert d'identité dans tout le backend. */
    public static final String USER_ID = "X_USER_ID";
    /** Rôles du realm, séparés par des virgules : claim {@code realm_access.roles}. */
    public static final String ROLE_ID = "X_ROLE_ID";
    /** Secret partagé : prouve que la requête a bien traversé Kong. */
    public static final String GATEWAY_SECRET = "X-Gateway-Secret";

    private GatewayHeaders() {
    }
}
