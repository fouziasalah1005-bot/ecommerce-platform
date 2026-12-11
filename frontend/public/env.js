// URLs publiques vues par le navigateur, lues au démarrage par src/app/config.ts.
// Valeurs locales (Docker Compose) ; sur Kubernetes ce fichier est remplacé par une ConfigMap.
window.__env = {
  keycloakUrl: 'http://localhost:8080',
  apiUrl: 'http://localhost:8100/api',
};
