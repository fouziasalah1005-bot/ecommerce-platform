package com.ecommerce.commande.security;

// ÉTAPE 7 — Les en-têtes que Kong ajoute à chaque requête après avoir vérifié le jeton (plugin pre-function de kong.yml).
// Le backend ne voit jamais de JWT à décoder : il lit uniquement ces trois valeurs simples.
public final class GatewayHeaders {

    // Le claim "sub" du jeton : identifiant unique et stable de l'utilisateur dans Keycloak (un UUID).
    // Il devient authentication.getName() dans tout le service, et c'est lui qui est enregistré comme
    // propriétaire d'une commande (colonne client_id).
    public static final String USER_ID = "X_USER_ID";

    // Les rôles du realm (claim realm_access.roles), séparés par des virgules, ex. "CLIENT,offline_access".
    public static final String ROLE_ID = "X_ROLE_ID";

    // Le secret partagé entre Kong et les services. Un en-tête n'est que du texte que n'importe qui peut écrire :
    // sans ce secret, quiconque joindrait le service directement pourrait s'annoncer "X_ROLE_ID: ADMIN".
    public static final String GATEWAY_SECRET = "X-Gateway-Secret";

    private GatewayHeaders() {
    }
}
