/** Configuration centrale du front (URLs publiques vues par le navigateur). */
export const appSettings = {
  keycloak: {
    url: 'http://localhost:8080',
    realm: 'ecommerce',
    clientId: 'ecommerce-frontend',
  },
  /** Toutes les API passent par la gateway Kong. */
  apiUrl: 'http://localhost:8100/api',
};
