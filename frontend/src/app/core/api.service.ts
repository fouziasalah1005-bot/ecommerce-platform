import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { appSettings } from '../config';
import { AuthService } from './auth.service';
import { Commande, LigneCommande, MoyenPaiement, Paiement, StatutCommande } from './models';

/** Accès aux ressources REST exposées par la gateway Kong. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly auth = inject(AuthService);
  private readonly commandesUrl = `${appSettings.apiUrl}/commandes`;
  private readonly paiementsUrl = `${appSettings.apiUrl}/paiements`;

  // ---- /api/commandes (commande-service) ----

  /** GET /api/commandes?clientUsername=<moi> */
  mesCommandes(): Observable<Commande[]> {
    return this.http.get<Commande[]>(this.commandesUrl, { params: this.filtreClientConnecte() });
  }

  /** GET /api/commandes (ADMIN) */
  toutesLesCommandes(): Observable<Commande[]> {
    return this.http.get<Commande[]>(this.commandesUrl);
  }

  /** GET /api/commandes/{id} */
  commande(id: number): Observable<Commande> {
    return this.http.get<Commande>(`${this.commandesUrl}/${id}`);
  }

  /** POST /api/commandes */
  creerCommande(lignes: LigneCommande[]): Observable<Commande> {
    return this.http.post<Commande>(this.commandesUrl, { lignes });
  }

  /** PATCH /api/commandes/{id} { statut: 'ANNULEE' } */
  annulerCommande(id: number): Observable<Commande> {
    const statut: StatutCommande = 'ANNULEE';
    return this.http.patch<Commande>(`${this.commandesUrl}/${id}`, { statut });
  }

  // ---- /api/paiements (paiement-service) ----

  /** POST /api/paiements */
  payer(commandeId: number, moyen: MoyenPaiement, numeroCarte?: string): Observable<Paiement> {
    return this.http.post<Paiement>(this.paiementsUrl, {
      commandeId,
      moyen,
      numeroCarte: moyen === 'CARTE' ? numeroCarte : null,
    });
  }

  /** GET /api/paiements?clientUsername=<moi> */
  mesPaiements(): Observable<Paiement[]> {
    return this.http.get<Paiement[]>(this.paiementsUrl, { params: this.filtreClientConnecte() });
  }

  /** GET /api/paiements (ADMIN) */
  tousLesPaiements(): Observable<Paiement[]> {
    return this.http.get<Paiement[]>(this.paiementsUrl);
  }

  private filtreClientConnecte(): HttpParams {
    return new HttpParams().set('clientUsername', this.auth.username() ?? '');
  }
}

/** Message lisible à partir d'une erreur HTTP (Kong ou ProblemDetail Spring). */
export function messageErreur(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) return 'Gateway injoignable (Kong est-il démarré ?)';
    if (err.status === 401) return 'Non authentifié (jeton refusé par la gateway ou le service)';
    if (err.status === 429) {
      // Retry-After (en secondes) est envoyé par le plugin rate-limiting de Kong
      const delai = Number(err.headers.get('Retry-After'));
      const message = (err.error as { message?: string } | null)?.message ?? 'Trop de requêtes';
      return delai > 0 ? `${message} (encore ${delai} s).` : message;
    }
    const body = err.error as { detail?: string; message?: string } | null;
    return body?.detail ?? body?.message ?? `Erreur ${err.status}`;
  }
  return 'Erreur inattendue';
}
