# E-Commerce : Angular + Kong + Keycloak + micro-services Spring Boot

## Architecture

```
                 ┌──────────────────────────┐
                 │  Keycloak :8080          │  realm "ecommerce"
        ┌───────►│  (OIDC / OAuth2)         │◄──────────────┐
        │ ①login └──────────────────────────┘               │ ⑤ client_credentials
        │ code+PKCE        ▲ JWKS (clés publiques)          │   (compte de service)
┌───────┴────────┐         │                         ┌──────┴────────────┐
│ Angular :4200  │ ② Bearer JWT   ┌─────────────┐ ③  │ paiement-service  │
│ (keycloak-js)  ├───────────────►│ Kong :8100  ├───►│ :8082             │
└────────────────┘                │ - JWT RS256 │    └──────┬────────────┘
                                  │ - CORS      │ ③         │ ⑥ PATCH statut (rôle SERVICE)
                                  │ - rate limit├───►┌──────▼────────────┐
                                  │ - corr. id  │    │ commande-service  │
                                  └─────────────┘    │ :8081             │
                                                     └───────────────────┘
                     PostgreSQL :5440  (keycloak, commandes_db, paiements_db)
```

### Flux d'authentification

1. **Connexion** : Angular (client public `ecommerce-frontend`) redirige vers Keycloak — *Authorization Code Flow + PKCE S256*. Au démarrage, un SSO silencieux (`check-sso`) restaure la session si elle existe.
2. **Appel API** : l'intercepteur HTTP rafraîchit le jeton si besoin (`updateToken(30)`) et ajoute `Authorization: Bearer <access_token>` à chaque appel vers `http://localhost:8100/api/...`.
3. **Gateway Kong** (DB-less, `kong/kong.yml`) : traite le preflight CORS, vérifie la **signature RS256** et l'**expiration** du JWT (plugin `jwt`, le claim `iss` désigne le consumer qui porte la clé publique du realm), applique un rate limiting et ajoute un `X-Correlation-ID`. Un jeton absent ou invalide est rejeté en 401 sans atteindre les services.
   Le plugin `pre-function` (Lua, exécuté **en premier**, avant `jwt` qui vérifie ensuite ce même jeton et répond 401 s'il est invalide) **propage l'identité** :
   - il **supprime** tout en-tête `X_USER_ID` / `X_ROLE_ID` (et leurs variantes à tirets) / `X-Gateway-Secret` envoyé par le client (anti-usurpation) ;
   - il décode le jeton et ajoute `X_USER_ID` (`sub`) et `X_ROLE_ID` (`realm_access.roles`, séparés par des virgules) ;
   - il ajoute `X-Gateway-Secret`, un secret partagé qui prouve au backend que la requête a traversé Kong.

   L'en-tête `Authorization` est transmis tel quel (utile au *token relay*).
4. **Services** : les micro-services **ne valident plus le JWT**, ils font confiance aux en-têtes posés par Kong. La sécurité y est découpée en deux temps :
   - **Authentification — `SecurityFilterChain`** : `GatewayAuthenticationFilter` vérifie `X-Gateway-Secret` (comparaison en temps constant), puis construit l'objet `Authentication` (`PreAuthenticatedAuthenticationToken`) : principal `GatewayUser(id)` (`authentication.getName()` = `X_USER_ID`, le `sub`), autorités = `X_ROLE_ID` préfixés `ROLE_`. Secret absent ou faux : les en-têtes sont ignorés et la requête reste anonyme, donc **401**. La chaîne exige seulement d'être authentifié.
   - **Pourquoi le secret ?** Un en-tête est du texte que n'importe qui peut écrire. Sans ce secret, quiconque joint un service directement (port 8081/8082 en dev local) pourrait envoyer `X_ROLE_ID: ADMIN`. En production, on ajoute idéalement un réseau privé ou du mTLS entre Kong et les services.
   - **Autorisation — `@PreAuthorize`** sur chaque méthode de controller (`@EnableMethodSecurity`), avec un bean `@commandeSecurity` pour les règles d'appartenance et un `@PostAuthorize` pour contrôler l'objet renvoyé. Un refus renvoie un 403 au format `application/problem+json`.

   Rôles :
   - `CLIENT` (`client1`, et tout compte créé via « Créer un compte ») : crée, annule et paie **ses** commandes ;
   - `ADMIN` (`admin`) : consulte toutes les commandes et tous les paiements, sans pouvoir acheter ni payer ;
   - `SERVICE` (compte de service `paiement-service`) : lit les commandes et change leur statut, rien d'autre.

   Chaque compte porte un seul rôle.
5. **Machine-to-machine** : lors d'un paiement, `paiement-service` obtient un jeton auprès de Keycloak via **client_credentials** (client confidentiel `paiement-service`, compte de service avec le rôle `SERVICE`). Le jeton est mis en cache et renouvelé automatiquement.
6. Ces appels **repassent par Kong** (`COMMANDE_SERVICE_URL` = `http://kong:8000` en Docker, `http://localhost:8100` en local), qui vérifie chaque jeton et pose les en-têtes d'identité. La commande est d'abord lue avec le **jeton de l'utilisateur** (*token relay* : l'en-tête `Authorization` reçu est recopié). commande-service applique alors les droits de ce client et refuse (403) si la commande ne lui appartient pas. Ensuite, avec le jeton technique (rôle `SERVICE`), paiement-service la passe à `PAYEE` (`PATCH /api/commandes/{id}` avec `{"statut":"PAYEE"}`). Un client ne peut donc pas marquer lui-même sa commande comme payée.

> La clé de signature RSA du realm est fixée dans `keycloak/import/realm-ecommerce.json` (clé générée dans `keycloak/keys/`) pour que Kong puisse la connaître à l'avance.
> **C'est réservé au développement** : en production, ne versionnez jamais une clé privée, et générez une nouvelle clé (puis mettez à jour `kong/kong.yml`).

## Démarrage

Prérequis : Docker Desktop.

```bash
docker compose up -d --build
```

| Composant          | URL                                   | Identifiants      |
|--------------------|---------------------------------------|-------------------|
| Front Angular      | http://localhost:4200                 |                   |
| Gateway Kong       | http://localhost:8100/api/...         |                   |
| Kong Admin API     | http://localhost:8101                 |                   |
| Keycloak (console) | http://localhost:8080/admin           | admin / admin     |
| Utilisateur client | (connexion depuis le front)           | client1 / client1 |
| Utilisateur admin  | (connexion depuis le front)           | admin / admin     |

Le premier démarrage de Keycloak (import du realm) prend environ 30 secondes.

### Développement du front sans Docker

```bash
docker compose up -d --build postgres keycloak commande-service paiement-service kong
cd frontend
npm install
npm start          # http://localhost:4200
```

## API (via Kong)

Chaque micro-service expose **une ressource** (nom pluriel), manipulée par les verbes HTTP. Les listes se filtrent par paramètres de requête, et un changement d'état est une modification partielle (`PATCH`) de la ressource, sans verbe dans l'URL.

| Méthode | Route | Autorisation | Réponse |
|---------|-------|--------------|---------|
| GET     | `/api/commandes` | `hasRole('ADMIN')` |  200 : toutes les commandes |
| GET     | `/api/commandes?clientId={mon sub}` | CLIENT, filtre = son identifiant (`#clientId == authentication.name`) | 200 : ses commandes |
| POST    | `/api/commandes` | `hasRole('CLIENT')` | 201 + `Location` |
| GET     | `/api/commandes/{id}` | `hasAnyRole('ADMIN','SERVICE')` ou CLIENT propriétaire | 200 |
| PATCH   | `/api/commandes/{id}` `{"statut":"ANNULEE"}` | CLIENT propriétaire | 200 / 409 si déjà payée |
| PATCH   | `/api/commandes/{id}` `{"statut":"PAYEE"}` | `hasRole('SERVICE')` (paiement-service) | 200 |
| GET     | `/api/paiements` | `hasRole('ADMIN')` | 200 : tous les paiements |
| GET     | `/api/paiements?clientId={mon sub}` | CLIENT, filtre = son identifiant | 200 : ses paiements |
| GET     | `/api/paiements?commandeId={id}` | ADMIN (un CLIENT peut combiner avec `clientId={mon sub}`) | 200 |
| POST    | `/api/paiements` `{commandeId, moyen, numeroCarte}` | `hasRole('CLIENT')` (+ appartenance vérifiée par commande-service) | 201 + `Location` |
| GET     | `/api/paiements/{id}` | `hasAnyRole('CLIENT','ADMIN')` + `@PostAuthorize` (le client ne voit que les siens) | 200 |

Les erreurs sont renvoyées au format RFC 7807 (`application/problem+json`) : 400 validation, 401 non authentifié, 403 accès refusé, 404 introuvable, 409 règle métier, 502 service distant indisponible.


Simulation : une carte se terminant par `0000` est refusée.

### Test rapide en ligne de commande

Le client du front n'autorise pas le flux par mot de passe. Pour tester avec curl, utilisez le compte de service :

```bash
TOKEN=$(curl -s -d grant_type=client_credentials -d client_id=paiement-service \
  -d client_secret=paiement-service-secret \
  http://localhost:8080/realms/ecommerce/protocol/openid-connect/token | jq -r .access_token)

curl -i http://localhost:8100/api/commandes                                  # 401 (refusé par Kong)
curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8100/api/commandes/1 # 200 (rôle SERVICE), ou 404
curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8100/api/commandes   # 403 (réservé à ADMIN)
```

## Rate limiting (Kong)

| Portée | Limite | Compté par |
|---|---|---|
| Toutes les routes (plugin global) | 50 req/min, 2000 req/h | utilisateur (`X_USER_ID` = claim `sub`) |
| `POST /api/paiements` (route `paiements-creation-route`) | 5 req/min, 30 req/h | utilisateur |

- Au-delà : **429** avec `Retry-After` et un message en français ; chaque réponse porte `RateLimit-Limit` / `RateLimit-Remaining` / `RateLimit-Reset` (exposés en CORS, lus par le front).
- Pourquoi `limit_by: header` ? Par défaut Kong compte par *consumer* ; or tous les jetons Keycloak ont le même consumer (le realm) : tous les utilisateurs partageraient un compteur.
- `X_USER_ID` est posé par `pre-function` (priorité 1000000) avant `rate-limiting` (910) ; une valeur envoyée par le client est effacée.
- Les requêtes sans jeton valide sont rejetées par `jwt` (1450) **avant** le rate limiting : elles ne sont pas comptées.
- `policy: local` : compteurs en mémoire du nœud Kong. Avec plusieurs nœuds, utiliser `policy: redis` pour un compteur partagé.

## Monitoring (Prometheus + Grafana)

| Outil | URL | Accès |
|---|---|---|
| Grafana | http://localhost:3000 | `admin` / `admin` (tableau de bord « E-commerce : vue d'ensemble » en page d'accueil) |
| Prometheus | http://localhost:9090 | onglet *Status → Targets* : les 3 cibles doivent être `UP` |

```
Kong (plugin prometheus) ──┐  kong:8007/metrics
commande-service ──────────┼─ /actuator/prometheus ──> Prometheus (toutes les 15 s) ──> Grafana
paiement-service ──────────┘
```

Les points de collecte ne sont joignables que sur le réseau Docker interne : Kong ne route que `/api/**` et les ports des services ne sont pas publiés.

Ce que montre le tableau de bord :
- **Vue d'ensemble** : requêtes reçues, débit, rejets 401, taux de 5xx, latence p95, services UP ; commandes créées, paiements acceptés/refusés, montant encaissé, panier moyen.
- **Gateway Kong** : requêtes/s par service et par code HTTP, latence p50/p95, temps passé dans Kong vs dans le micro-service.
- **Micro-services** : requêtes/s, codes HTTP et latence p95 par endpoint ; appels sortants paiement-service → Kong → commande-service.
- **Métier** : commandes et paiements par tranche de 5 min, répartition par moyen de paiement et par statut.
- **Ressources** : mémoire heap, connexions Postgres (HikariCP), CPU.

Métriques métier (Micrometer, dans les `ServiceImpl`) : `ecommerce_commandes_creees_total`, `ecommerce_commandes_montant_euros`, `ecommerce_commandes_statut_total{statut}`, `ecommerce_paiements_total{statut,moyen}`, `ecommerce_paiements_montant_encaisse_euros`.

Configuration : `monitoring/prometheus/prometheus.yml`, `monitoring/grafana/provisioning/` (source de données), `monitoring/grafana/dashboards/ecommerce.json` (tableau de bord).

## Tests et qualité

```bash
cd backend/commande-service        # idem paiement-service
./mvnw test                        # tests unitaires (*Test.java)
./mvnw verify                      # + tests d'intégration (*IT.java, vrai Postgres lancé par Testcontainers : Docker requis)
                                   #   et couverture JaCoCo (target/site/jacoco/index.html)
```

SonarQube (docker compose) : http://localhost:9000, admin/admin au premier démarrage. Créer un jeton (My Account > Security), puis :

```bash
./mvnw verify sonar:sonar -Dsonar.host.url=http://localhost:9000 -Dsonar.token=<jeton>
```

## CI/CD (GitHub Actions, `.github/workflows/`)

| Workflow | Quand | Étapes |
|---|---|---|
| `ci.yml` | push sur une branche de feature, pull request vers main | gitleaks (secrets dans les nouveaux commits) → tests unitaires → tests d'intégration → analyse SonarQube (couverture fusionnée, barrière qualité), pour chacun des 2 services · en parallèle : build et analyse SonarQube du front |
| `cd.yml` | merge (push) sur main, ou à la main (Run workflow) | images multi-architecture (amd64 + arm64) `sha-<commit>` poussées sur Docker Hub · `kubectl apply` sur EKS · attente du déploiement · vérification du site |

À renseigner dans GitHub (Settings > Secrets and variables > Actions) :
- secrets : `DOCKERHUB_USERNAME`, `DOCKERHUB_TOKEN`, `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `EKS_SECRETS_ENV` et `EKS_GRAFANA_SECRETS_ENV` (contenu des deux fichiers `*.env` de `k8s/overlays/eks`), `SONAR_TOKEN` ;
- variable : `SONAR_HOST_URL` (sans elle, l'analyse Sonar est sautée avec un avertissement).

## Déploiement Kubernetes (`k8s/`)

```
k8s/
├── base/                     Deployments, StatefulSet Postgres, Services ClusterIP (communs)
└── overlays/
    ├── docker-desktop/       Services LoadBalancer sur localhost (mêmes URL que Docker Compose)
    └── eks/                  Ingress Traefik + HTTPS, images Docker Hub arm64, namespace ecommerce-test
```

Les fichiers de configuration du projet (`kong/kong.yml`, realm Keycloak, `init.sql`, Prometheus, Grafana) sont réutilisés tels quels via `configMapGenerator` / `secretGenerator` : une seule source pour Docker Compose et Kubernetes (d'où `--load-restrictor LoadRestrictionsNone`).

### Déploiement de test sur EKS : https://fouzia-ecommerce.check-consulting.net

| Chemin | Composant |
|---|---|
| `/` | front Angular |
| `/api` | Kong → micro-services |
| `/auth` | Keycloak (émetteur `https://fouzia-ecommerce.check-consulting.net/auth/realms/ecommerce`) |
| `/grafana` | Grafana |

```powershell
# 1. images arm64 (nœuds Graviton t4g) poussées sur Docker Hub
docker buildx build --builder desktop-linux --platform linux/arm64 -t fouziasalah/ecommerce-commande-service:eks-test-3 --push backend/commande-service
#    (idem paiement-service et frontend ; le tag est dans k8s/overlays/eks/kustomization.yaml)
# 2. mots de passe admin : k8s/overlays/eks/secrets.env et grafana-secrets.env (non versionnés, voir *.example)
# 3. déploiement (vérifier le contexte avant !)
kubectl config current-context
kubectl kustomize k8s/overlays/eks --load-restrictor LoadRestrictionsNone | kubectl apply -f -
kubectl -n ecommerce-test get pods
# Tout supprimer (Ingress, entrée DNS, certificat, volume EBS compris)
kubectl delete namespace ecommerce-test
```

- **Ingress Traefik** : external-dns crée l'entrée DNS, cert-manager le certificat Let's Encrypt ; tout est sur la même origine (pas de CORS côté navigateur).
- **Même image partout** : le front lit ses URL dans `env.js` (valeurs locales dans l'image, remplacé par une ConfigMap sur EKS) ; Kong accepte les deux émetteurs (deux `jwt_secrets`, même clé publique) ; le realm autorise les deux URL de redirection.
- **Sécurité** : seuls front, `/api`, `/auth` et `/grafana` sont exposés ; services, Postgres, Prometheus et l'admin Kong restent internes (Services ClusterIP, aucun load balancer AWS créé) ; admin Keycloak et Grafana avec mots de passe aléatoires.
- Kong reste à 1 réplica (rate limiting `policy: local`).

### Docker Desktop (Kubernetes activé)

```powershell
docker compose build ; docker compose down        # mêmes ports
kubectl config use-context docker-desktop
kubectl kustomize k8s/overlays/docker-desktop --load-restrictor LoadRestrictionsNone | kubectl apply -f -
```

## Structure

```
docker-compose.yml
postgres/init.sql            création des 3 bases
keycloak/import/             realm importé au démarrage (rôles, clients, utilisateurs, clé RSA)
keycloak/realm-template.json modèle du realm (clé injectée à la génération)
kong/kong.yml                configuration déclarative de la gateway
monitoring/                  Prometheus (cibles) + Grafana (source de données, tableau de bord)
backend/commande-service/    Spring Boot 3.5, Java 21, JPA, Spring Security (identité via en-têtes Kong)
backend/paiement-service/    Spring Boot 3.5, Java 21, JPA, Spring Security (en-têtes Kong) + OAuth2 Client
frontend/                    Angular 22 (standalone, signals), keycloak-js
```

### Organisation d'un micro-service

```
com.ecommerce.commande
├── CommandeServiceApplication
├── controller/        endpoints REST + règles @PreAuthorize
├── service/           interfaces métier
│   └── impl/          implémentations (@Service, @Transactional)
├── repository/        Spring Data JPA
├── entity/            entités JPA (+ enums/)
├── dto/
│   ├── request/       corps de requête validés (@Valid)
│   └── response/      réponses exposées
├── mapper/            conversions entité <-> DTO
├── exception/         exceptions métier + GlobalExceptionHandler (ProblemDetail)
└── security/          SecurityFilterChain, GatewayAuthenticationFilter (en-têtes Kong → Authentication), beans d'autorisation
```

paiement-service ajoute :
- `client/` : client HTTP de commande-service (+ `client/dto/`) ;
- `config/RestClientConfig` : deux `RestClient` vers commande-service **via Kong**, un qui relaie le jeton utilisateur, l'autre qui utilise le jeton client_credentials ;
- `service/PrestatairePaiement` : abstraction du prestataire de paiement, avec une implémentation simulée.

Les tests `*ControllerSecurityTest` (`@WebMvcTest` + `spring-security-test`) vérifient chaque règle `@PreAuthorize` par rôle :

```bash
cd backend/commande-service && mvn test
```
