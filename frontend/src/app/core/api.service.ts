import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { appSettings } from '../config';
import { AuthService } from './auth.service';
import { Commande, LigneCommande, MoyenPaiement, Paiement, StatutCommande } from './models';

// ÉTAPE 5 — Point de départ d'un appel d'API. Ce service ne s'occupe jamais du jeton :
// auth.interceptor.ts l'ajoute automatiquement à chaque requête vers Kong.
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly commandesUrl = `${appSettings.apiUrl}/commandes`;
  private readonly paiementsUrl = `${appSettings.apiUrl}/paiements`;

  // Kong envoie /api/commandes vers commande-service et /api/paiements vers paiement-service (ÉTAPE 6).

  // Le client demande SES commandes en donnant son sub. Le backend vérifie que ce sub est bien
  // celui du jeton (X_USER_ID posé par Kong) : demander le sub de quelqu'un d'autre donne 403 (ÉTAPE 7).
  mesCommandes(): Observable<Commande[]> {
    return this.http.get<Commande[]>(this.commandesUrl, { params: this.filtreClientConnecte() });
  }

  toutesLesCommandes(): Observable<Commande[]> {
    return this.http.get<Commande[]>(this.commandesUrl);
  }

  commande(id: number): Observable<Commande> {
    return this.http.get<Commande>(`${this.commandesUrl}/${id}`);
  }

  creerCommande(lignes: LigneCommande[]): Observable<Commande> {
    return this.http.post<Commande>(this.commandesUrl, { lignes });
  }

  annulerCommande(id: number): Observable<Commande> {
    const statut: StatutCommande = 'ANNULEE';
    return this.http.patch<Commande>(`${this.commandesUrl}/${id}`, { statut });
  }

  payer(commandeId: number, moyen: MoyenPaiement, numeroCarte?: string): Observable<Paiement> {
    return this.http.post<Paiement>(this.paiementsUrl, {
      commandeId,
      moyen,
      numeroCarte: moyen === 'CARTE' ? numeroCarte : null,
    });
  }

  mesPaiements(): Observable<Paiement[]> {
    return this.http.get<Paiement[]>(this.paiementsUrl, { params: this.filtreClientConnecte() });
  }

  tousLesPaiements(): Observable<Paiement[]> {
    return this.http.get<Paiement[]>(this.paiementsUrl);
  }

  private filtreClientConnecte(): HttpParams {
    return new HttpParams().set('clientId', this.auth.userId() ?? '');
  }
}

// ÉTAPE 9 — Retour au front : traduit les refus en messages. Chaque code a une origine précise :
//   0   : Kong ne répond pas du tout ;
//   401 : jeton absent, mal signé, expiré ou d'un autre émetteur (plugin jwt de Kong),
//         ou en-têtes d'identité non reconnus par le backend ;
//   403 : le jeton est valide, mais l'utilisateur n'a pas le droit de faire ça (@PreAuthorize du backend) ;
//   429 : trop de requêtes pour cet utilisateur (plugin rate-limiting de Kong).
export function messageErreur(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) return 'Gateway injoignable (Kong est-il démarré ?)';
    if (err.status === 401) return 'Non authentifié (jeton refusé par la gateway ou le service)';
    if (err.status === 429) {
      // Kong indique dans Retry-After le nombre de secondes à attendre. Le front peut le lire
      // uniquement parce que le plugin cors de Kong l'a listé dans exposed_headers.
      const delai = Number(err.headers.get('Retry-After'));
      const message = (err.error as { message?: string } | null)?.message ?? 'Trop de requêtes';
      return delai > 0 ? `${message} (encore ${delai} s).` : message;
    }
    const body = err.error as { detail?: string; message?: string } | null;
    return body?.detail ?? body?.message ?? `Erreur ${err.status}`;
  }
  return 'Erreur inattendue';
}
