// ÉTAPE 1 — Démarrage du front : premier fichier exécuté, avant même Angular.
//
// Il dit au navigateur OÙ se trouvent les deux serveurs qu'il doit appeler :
//   - keycloakUrl : le serveur d'identité, où l'utilisateur tape son mot de passe ;
//   - apiUrl      : la gateway Kong, seule porte d'entrée vers les micro-services.
//
// Ce sont des URLs "vues par le navigateur" (localhost), pas des noms Docker internes :
// le navigateur de l'utilisateur ne connaît ni "keycloak" ni "kong".
//
// Fichier séparé du code compilé : la même image du front sert partout.
// Sur Kubernetes, une ConfigMap remplace ce fichier par l'URL publique du site.
window.__env = {
  keycloakUrl: 'http://localhost:8080',
  apiUrl: 'http://localhost:8100/api',
};
