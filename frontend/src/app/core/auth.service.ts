import { Injectable, computed, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { appSettings } from '../config';

// ÉTAPE 4 — Les jetons sont gardés dans le sessionStorage sous cette clé.
// Le sessionStorage est propre à l'onglet : il survit à un rechargement (F5),
// mais il est vidé à la fermeture de l'onglet et n'est pas partagé avec les autres onglets.
// Contrepartie : un script injecté dans la page (faille XSS) pourrait le lire.
const CLE_JETONS = 'ecommerce.jetons';

// Les trois jetons qu'émet Keycloak, tous au format JWT (en-tête.contenu.signature, en base64url) :
//   - token        : l'ACCESS token, le seul envoyé à l'API. Il dure peu (5 min par défaut) et contient
//                    iss (l'émetteur), sub (l'identifiant de l'utilisateur), exp (l'expiration),
//                    azp (le client qui l'a demandé) et realm_access.roles (les rôles) ;
//   - refreshToken : sert UNIQUEMENT à demander à Keycloak un nouvel access token, sans retaper le mot de passe.
//                    Il n'est jamais envoyé à Kong ;
//   - idToken      : décrit l'utilisateur pour le front (nom, e-mail). Keycloak s'en sert aussi à la déconnexion.
interface JetonsStockes {
  token: string;
  refreshToken: string;
  idToken?: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  // keycloak-js est la bibliothèque officielle de Keycloak. Elle se charge de tout le protocole OpenID Connect :
  // redirections, PKCE, échange du code contre les jetons, renouvellement, déconnexion.
  private readonly keycloak = new Keycloak({
    url: appSettings.keycloak.url,
    realm: appSettings.keycloak.realm,
    clientId: appSettings.keycloak.clientId,
  });

  // État lu par les composants et les guards. Ces valeurs sont extraites de l'access token,
  // pour l'affichage uniquement : le vrai contrôle d'accès est fait par Kong (ÉTAPE 6) et le backend (ÉTAPE 7).
  // Modifier ces valeurs dans la console du navigateur ne donne donc aucun droit.
  readonly authenticated = signal(false);
  readonly username = signal<string | null>(null);
  // Le claim "sub" est l'identifiant stable de l'utilisateur dans Keycloak (un UUID).
  // C'est cette même valeur que Kong transmet au backend dans X_USER_ID :
  // le front l'utilise pour demander "mes commandes" (?clientId=<sub>).
  readonly userId = signal<string | null>(null);
  readonly roles = signal<string[]>([]);
  readonly isAdmin = computed(() => this.roles().includes('ADMIN'));
  readonly isClient = computed(() => this.roles().includes('CLIENT'));

  // ÉTAPE 2 — Restauration de la session au démarrage (appelée par app.config.ts).
  // Trois cas possibles :
  //   a) des jetons sont dans le sessionStorage (simple rechargement) : keycloak-js les reprend
  //      et les renouvelle aussitôt avec le refresh token ; aucune redirection ;
  //   b) pas de jetons, mais une session Keycloak est encore ouverte (cookie posé par Keycloak sur SON domaine) :
  //      "check-sso" ouvre une iframe invisible vers Keycloak, qui reconnaît son cookie et renvoie un code
  //      à silent-check-sso.html ; keycloak-js l'échange contre des jetons ; l'utilisateur ne voit rien ;
  //   c) aucune session : l'utilisateur reste anonyme et le catalogue s'affiche quand même.
  async init(): Promise<void> {
    try {
      const jetons = this.lireJetons();
      const ok = await this.keycloak.init({
        token: jetons?.token,
        refreshToken: jetons?.refreshToken,
        idToken: jetons?.idToken,
        onLoad: 'check-sso',
        // PKCE (ÉTAPE 3) : protège l'échange du code contre les jetons, indispensable pour un client public.
        pkceMethod: 'S256',
        silentCheckSsoRedirectUri: `${window.location.origin}/silent-check-sso.html`,
        checkLoginIframe: false,
      });
      // Après chaque renouvellement ou déconnexion, on met à jour l'état affiché et le sessionStorage.
      this.keycloak.onAuthRefreshSuccess = () => this.syncState();
      this.keycloak.onAuthLogout = () => this.syncState();
      // keycloak-js prévient quand l'access token expire : on tente de le renouveler,
      // et si le refresh token est lui aussi expiré, retour à la page de connexion.
      this.keycloak.onTokenExpired = () => this.keycloak.updateToken(30).catch(() => this.login());
      if (ok) {
        this.syncState();
      } else {
        sessionStorage.removeItem(CLE_JETONS);
      }
    } catch (e) {
      console.error('Keycloak indisponible', e);
    }
  }

  // ÉTAPE 3 — Connexion : flux "Authorization Code + PKCE".
  //   1. keycloak-js tire au sort un secret à usage unique, le code_verifier, et le garde dans le navigateur.
  //      Il en calcule l'empreinte SHA-256, le code_challenge ;
  //   2. le navigateur part sur la page de connexion de Keycloak, avec client_id, redirect_uri et code_challenge.
  //      Le mot de passe est tapé chez Keycloak : l'application ne le voit jamais ;
  //   3. Keycloak vérifie que redirect_uri fait partie des URLs autorisées pour ce client,
  //      puis renvoie le navigateur vers cette URL avec un "code" à usage unique, valable quelques secondes ;
  //   4. keycloak-js envoie à Keycloak le code ET le code_verifier. Keycloak recalcule l'empreinte et la compare
  //      au code_challenge reçu au point 2 : quelqu'un qui aurait intercepté le code ne peut rien en faire
  //      sans le code_verifier. Keycloak répond alors avec les trois jetons (ÉTAPE 4).
  login(redirectPath?: string): Promise<void> {
    return this.keycloak.login({
      redirectUri: window.location.origin + (redirectPath ?? window.location.pathname),
    });
  }

  register(): Promise<void> {
    return this.keycloak.register({ redirectUri: window.location.origin });
  }

  // Déconnexion : on efface d'abord les jetons de l'onglet, puis keycloak-js envoie le navigateur
  // chez Keycloak, qui ferme la session (cookie) et révoque le refresh token.
  // Un access token déjà émis reste techniquement valide jusqu'à son "exp" : d'où sa durée de vie courte.
  logout(): Promise<void> {
    sessionStorage.removeItem(CLE_JETONS);
    return this.keycloak.logout({ redirectUri: window.location.origin });
  }

  accountManagement(): Promise<void> {
    return this.keycloak.accountManagement();
  }

  // ÉTAPE 5 — Appelée par auth.interceptor.ts avant CHAQUE appel d'API.
  // updateToken(30) : si l'access token expire dans moins de 30 s, keycloak-js en demande un nouveau
  // à Keycloak avec le refresh token. Sinon il ne fait rien.
  // Kong reçoit ainsi toujours un jeton non expiré, sans quoi le plugin jwt répondrait 401 (ÉTAPE 6).
  async getValidToken(): Promise<string | undefined> {
    if (!this.keycloak.authenticated) {
      return undefined;
    }
    try {
      await this.keycloak.updateToken(30);
      return this.keycloak.token;
    } catch {
      await this.login();
      return undefined;
    }
  }

  // keycloak-js a déjà décodé l'access token dans tokenParsed. Attention : décoder n'est pas vérifier.
  // Le front lit le contenu sans contrôler la signature ; c'est Kong qui la vérifie (ÉTAPE 6).
  private syncState(): void {
    const parsed = this.keycloak.tokenParsed;
    this.authenticated.set(!!this.keycloak.authenticated);
    this.username.set((parsed?.['preferred_username'] as string) ?? null);
    this.userId.set(parsed?.sub ?? null);
    this.roles.set(parsed?.realm_access?.roles ?? []);
    this.sauverJetons();
  }

  // ÉTAPE 4 — Recopie les jetons courants dans le sessionStorage. C'est appelé après la connexion et après
  // chaque renouvellement : le sessionStorage contient donc toujours les jetons les plus récents.
  private sauverJetons(): void {
    const { token, refreshToken, idToken, authenticated } = this.keycloak;
    if (authenticated && token && refreshToken) {
      const jetons: JetonsStockes = { token, refreshToken, idToken };
      sessionStorage.setItem(CLE_JETONS, JSON.stringify(jetons));
    } else {
      sessionStorage.removeItem(CLE_JETONS);
    }
  }

  private lireJetons(): JetonsStockes | null {
    try {
      return JSON.parse(sessionStorage.getItem(CLE_JETONS) ?? 'null') as JetonsStockes | null;
    } catch {
      return null;
    }
  }
}
