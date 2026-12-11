// ÉTAPE 1 — Démarrage du front : on lit les URLs posées par env.js dans window.__env.
interface Environnement {
  keycloakUrl?: string;
  apiUrl?: string;
}
const env: Environnement = (window as { __env?: Environnement }).__env ?? {};

export const appSettings = {
  keycloak: {
    url: env.keycloakUrl ?? 'http://localhost:8080',
    // Le "realm" est l'espace Keycloak qui contient nos utilisateurs, nos rôles (CLIENT, ADMIN, SERVICE)
    // et nos clients. Il apparaît dans l'URL de l'émetteur des jetons : <url>/realms/ecommerce.
    realm: 'ecommerce',
    // Le "client" est l'application qui demande un jeton. "ecommerce-frontend" est un client PUBLIC :
    // il n'a pas de secret, car tout code envoyé au navigateur est lisible par n'importe qui.
    // Sa sécurité repose sur PKCE (ÉTAPE 3) et sur la liste des URLs de redirection autorisées dans Keycloak.
    clientId: 'ecommerce-frontend',
  },
  // Tous les appels d'API vont vers Kong, jamais directement vers un micro-service.
  // auth.interceptor.ts se sert de ce préfixe pour décider à quelles requêtes ajouter le jeton (ÉTAPE 5).
  apiUrl: env.apiUrl ?? 'http://localhost:8100/api',
};
