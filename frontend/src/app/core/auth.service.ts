import { Injectable, computed, signal } from '@angular/core';
import Keycloak from 'keycloak-js';
import { appSettings } from '../config';

/**
 * Encapsule keycloak-js :
 *  - Authorization Code Flow + PKCE (S256) avec le client public "ecommerce-frontend"
 *  - SSO silencieux au démarrage (check-sso)
 *  - rafraîchissement automatique du jeton avant chaque appel API
 */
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
      const ok = await this.keycloak.init({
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
  }
}
