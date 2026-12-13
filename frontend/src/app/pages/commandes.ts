import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, OnInit, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../core/api.service';
import { Commande } from '../core/models';
import { StatutBadge } from './statut';

@Component({
  selector: 'app-commandes',
  imports: [CurrencyPipe, DatePipe, RouterLink, StatutBadge],
  template: `
    <h1>Mes commandes</h1>
    <!-- Retour du choix « Payer plus tard » : on confirme que la commande est bien enregistrée -->
    @if (nouvelle()) {
      <p class="succes" role="status">
        <span aria-hidden="true">✓</span> Commande n° {{ nouvelle() }} enregistrée. Vous pourrez la payer quand vous le souhaitez avec le bouton « Payer ».
      </p>
    }
    @if (erreur()) { <p class="error" role="alert">{{ erreur() }}</p> }
    @for (c of commandes(); track c.id) {
      <article class="card" [class.carte-nouvelle]="+(nouvelle() ?? 0) === c.id">
        <div class="row">
          <h3>Commande n° {{ c.id }}</h3>
          <app-statut [statut]="c.statut" />
        </div>
        <p class="muted">{{ c.dateCreation | date: 'dd/MM/yyyy HH:mm' }}</p>
        <ul>
          @for (l of c.lignes; track l.produit) {
            <li>{{ l.quantite }} × {{ l.produit }} ({{ l.prixUnitaire | currency: 'EUR' }})</li>
          }
        </ul>
        <div class="row">
          <strong>{{ c.montantTotal | currency: 'EUR' }}</strong>
          @if (c.statut === 'EN_ATTENTE_PAIEMENT') {
            <span class="actions-commande">
              <button type="button" class="secondary" (click)="annuler(c)">Annuler</button>
              <a class="button" [routerLink]="['/commandes', c.id, 'paiement']"
                 [attr.aria-label]="'Payer la commande n° ' + c.id">Payer</a>
            </span>
          }
        </div>
      </article>
    } @empty {
      @if (!chargement()) { <p class="muted">Aucune commande pour l'instant.</p> }
    }
  `,
})
export class CommandesPage implements OnInit {
  /** Paramètre ?nouvelle=<id> posé par « Payer plus tard » (withComponentInputBinding). */
  readonly nouvelle = input<string>();

  private readonly api = inject(ApiService);
  protected readonly commandes = signal<Commande[]>([]);
  protected readonly chargement = signal(true);
  protected readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.charger();
  }

  protected annuler(c: Commande): void {
    this.api.annulerCommande(c.id).subscribe({
      next: () => this.charger(),
      error: (e) => this.erreur.set(messageErreur(e)),
    });
  }

  private charger(): void {
    this.api.mesCommandes().subscribe({
      next: (c) => {
        this.commandes.set(c);
        this.chargement.set(false);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.chargement.set(false);
      },
    });
  }
}
