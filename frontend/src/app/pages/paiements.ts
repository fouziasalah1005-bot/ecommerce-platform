import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ApiService, messageErreur } from '../core/api.service';
import { Paiement } from '../core/models';
import { StatutBadge } from './statut';

@Component({
  selector: 'app-paiements',
  imports: [CurrencyPipe, DatePipe, StatutBadge],
  template: `
    <h1>Mes paiements</h1>
    @if (erreur()) { <p class="error">{{ erreur() }}</p> }
    <table>
      <thead>
        <tr><th>Date</th><th>Commande</th><th>Montant</th><th>Moyen</th><th>Statut</th><th>Référence / motif</th></tr>
      </thead>
      <tbody>
        @for (p of paiements(); track p.id) {
          <tr>
            <td>{{ p.datePaiement | date: 'dd/MM/yyyy HH:mm' }}</td>
            <td>n° {{ p.commandeId }}</td>
            <td>{{ p.montant | currency: 'EUR' }}</td>
            <td>{{ p.moyen }} {{ p.carteMasquee }}</td>
            <td><app-statut [statut]="p.statut" /></td>
            <td>{{ p.referenceTransaction ?? p.motifRefus }}</td>
          </tr>
        } @empty {
          <tr><td colspan="6" class="muted">Aucun paiement.</td></tr>
        }
      </tbody>
    </table>
  `,
})
export class PaiementsPage implements OnInit {
  private readonly api = inject(ApiService);
  protected readonly paiements = signal<Paiement[]>([]);
  protected readonly erreur = signal<string | null>(null);

  ngOnInit(): void {
    this.api.mesPaiements().subscribe({
      next: (p) => this.paiements.set(p),
      error: (e) => this.erreur.set(messageErreur(e)),
    });
  }
}
