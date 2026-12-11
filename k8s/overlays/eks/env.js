// URLs vues par le navigateur sur EKS : tout est sur la même origine (Ingress).
window.__env = {
  keycloakUrl: window.location.origin + '/auth',
  apiUrl: window.location.origin + '/api',
};
