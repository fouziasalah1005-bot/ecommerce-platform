import { Injectable, computed, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { appSettings } from '../config';

/**
 * Encapsule keycloak-js :
 *  - Authorization Code Flow + PKCE (S256) avec le client public "ecommerce-frontend"
 *  - SSO silencieux au démarrage (check-sso)
 *  - rafraîchissement automatique du jeton avant chaque appel API
 *  - jetons conservés dans le sessionStorage : un rechargement de page les réutilise
 *    (supprimés à la déconnexion et à la fermeture de l'onglet)
 */
const CLE_JETONS = 'ecommerce.jetons';

interface JetonsStockes {
  token: string;
  refreshToken: string;
  idToken?: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly keycloak = new Keycloak({
    url: appSettings.keycloak.url,
    realm: appSettings.keycloak.realm,
    clientId: appSettings.keycloak.clientId,
  });

  readonly authenticated = signal(false);
  readonly username = signal<string | null>(null);
  /** Identifiant de l'utilisateur (claim sub) : c'est lui que Kong transmet au backend dans X_USER_ID. */
  readonly userId = signal<string | null>(null);
  readonly roles = signal<string[]>([]);
  readonly isAdmin = computed(() => this.roles().includes('ADMIN'));
  readonly isClient = computed(() => this.roles().includes('CLIENT'));

  async init(): Promise<void> {
    try {
      const jetons = this.lireJetons();
      const ok = await this.keycloak.init({
        // Jetons du sessionStorage : keycloak-js les renouvelle (refresh token) ;
        // s'ils ne sont plus valides, il retombe sur le SSO silencieux (check-sso).
        token: jetons?.token,
        refreshToken: jetons?.refreshToken,
        idToken: jetons?.idToken,
        onLoad: 'check-sso',
        pkceMethod: 'S256',
        silentCheckSsoRedirectUri: `${window.location.origin}/silent-check-sso.html`,
        checkLoginIframe: false,
      });
      this.keycloak.onAuthRefreshSuccess = () => this.syncState();
      this.keycloak.onAuthLogout = () => this.syncState();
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

  login(redirectPath?: string): Promise<void> {
    return this.keycloak.login({
      redirectUri: window.location.origin + (redirectPath ?? window.location.pathname),
    });
  }

  register(): Promise<void> {
    return this.keycloak.register({ redirectUri: window.location.origin });
  }

  logout(): Promise<void> {
    sessionStorage.removeItem(CLE_JETONS);
    return this.keycloak.logout({ redirectUri: window.location.origin });
  }

  accountManagement(): Promise<void> {
    return this.keycloak.accountManagement();
  }

  /** Renvoie un access token valide au moins 30 s (rafraîchi via le refresh token si besoin). */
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

  private syncState(): void {
    const parsed = this.keycloak.tokenParsed;
    this.authenticated.set(!!this.keycloak.authenticated);
    this.username.set((parsed?.['preferred_username'] as string) ?? null);
    this.userId.set(parsed?.sub ?? null);
    this.roles.set(parsed?.realm_access?.roles ?? []);
    this.sauverJetons();
  }

  /** Copie les jetons courants dans le sessionStorage (ou les efface si l'utilisateur est déconnecté). */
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
