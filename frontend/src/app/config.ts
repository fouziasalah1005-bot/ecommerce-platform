/** Valeurs fournies par /env.js (chargé par index.html) : la même image sert en local et sur Kubernetes. */
interface Environnement {
  keycloakUrl?: string;
  apiUrl?: string;
}
const env: Environnement = (window as { __env?: Environnement }).__env ?? {};

/** Configuration centrale du front (URLs publiques vues par le navigateur). */
export const appSettings = {
  keycloak: {
    url: env.keycloakUrl ?? 'http://localhost:8080',
    realm: 'ecommerce',
    clientId: 'ecommerce-frontend',
  },
  /** Toutes les API passent par la gateway Kong. */
  apiUrl: env.apiUrl ?? 'http://localhost:8100/api',
};
