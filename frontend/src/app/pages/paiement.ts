import { CurrencyPipe } from '@angular/common';
import { Component, OnInit, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../core/api.service';
import { Commande, MoyenPaiement, Paiement } from '../core/models';
import { StatutBadge } from './statut';

@Component({
  selector: 'app-paiement',
  imports: [CurrencyPipe, FormsModule, RouterLink, StatutBadge],
  template: `
    <h1>Paiement de la commande n° {{ id() }}</h1>
    @if (erreur()) { <p class="error">{{ erreur() }}</p> }

    @if (resultat(); as p) {
      <article class="card">
        <div class="row"><h3>Résultat</h3><app-statut [statut]="p.statut" /></div>
        @if (p.statut === 'ACCEPTE') {
          <p>Paiement de {{ p.montant | currency: 'EUR' }} accepté. Référence : <code>{{ p.referenceTransaction }}</code></p>
          <p class="muted">paiement-service a notifié commande-service (jeton client_credentials) : la commande est maintenant « Payée ».</p>
          <a class="button" routerLink="/commandes">Voir mes commandes</a>
        } @else {
          <p>{{ p.motifRefus }}</p>
          <button (click)="resultat.set(null)">Réessayer</button>
        }
      </article>
    } @else if (commande(); as c) {
      <article class="card">
        <p>Montant à régler : <strong>{{ c.montantTotal | currency: 'EUR' }}</strong></p>
        @if (c.statut !== 'EN_ATTENTE_PAIEMENT') {
          <p>Cette commande est déjà <app-statut [statut]="c.statut" />.</p>
        } @else {
          <!-- La commande est déjà enregistrée : le client choisit de la régler tout de suite ou plus tard -->
          <p class="info" role="status">
            Votre commande est enregistrée. Payez-la maintenant, ou plus tard depuis « Mes commandes ».
          </p>
          <form (ngSubmit)="payer()">
            <label>Moyen de paiement
              <select name="moyen" [(ngModel)]="moyen">
                <option value="CARTE">Carte bancaire</option>
                <option value="PAYPAL">PayPal</option>
              </select>
            </label>
            @if (moyen === 'CARTE') {
              <label>Numéro de carte (16 chiffres)
                <input name="carte" [(ngModel)]="numeroCarte" maxlength="16" pattern="\\d{16}" required />
              </label>
              <p class="muted">Astuce : une carte se terminant par <code>0000</code> est refusée (simulation).</p>
            }
            <div class="choix-paiement">
              <button type="submit" [disabled]="enCours()">
                {{ enCours() ? 'Paiement en cours…' : 'Payer maintenant ' + (c.montantTotal | currency: 'EUR') }}
              </button>
              <a class="button secondary" routerLink="/commandes" [queryParams]="{ nouvelle: c.id }">Payer plus tard</a>
            </div>
          </form>
        }
      </article>
    }
  `,
})
export class PaiementPage implements OnInit {
  /** Paramètre de route :id (withComponentInputBinding). */
  readonly id = input.required<string>();

  private readonly api = inject(ApiService);
  protected readonly commande = signal<Commande | null>(null);
  protected readonly resultat = signal<Paiement | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly enCours = signal(false);

  protected moyen: MoyenPaiement = 'CARTE';
  protected numeroCarte = '4242424242424242';

  ngOnInit(): void {
    this.api.commande(+this.id()).subscribe({
      next: (c) => this.commande.set(c),
      error: (e) => this.erreur.set(messageErreur(e)),
    });
  }

  protected payer(): void {
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.payer(+this.id(), this.moyen, this.numeroCarte).subscribe({
      next: (p) => {
        this.resultat.set(p);
        this.enCours.set(false);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.enCours.set(false);
      },
    });
  }
}
