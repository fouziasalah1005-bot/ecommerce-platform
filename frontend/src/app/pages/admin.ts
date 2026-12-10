import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { forkJoin } from 'rxjs';
import { ApiService, messageErreur } from '../core/api.service';
import { Commande, Paiement } from '../core/models';
import { StatutBadge } from './statut';

@Component({
  selector: 'app-admin',
  imports: [CurrencyPipe, DatePipe, StatutBadge],
  template: `
    <h1>Administration</h1>
    <p class="muted">Rôle ADMIN : consultation de toutes les commandes et de tous les paiements (lecture seule).</p>
    @if (erreur()) { <p class="error">{{ erreur() }}</p> }

    <div class="grid stats">
      <div class="card"><span class="muted">Commandes</span><strong>{{ commandes().length }}</strong></div>
      <div class="card"><span class="muted">Payées</span><strong>{{ nbPayees() }}</strong></div>
      <div class="card"><span class="muted">Chiffre d'affaires</span><strong>{{ ca() | currency: 'EUR' }}</strong></div>
    </div>

    <h2>Toutes les commandes</h2>
    <table>
      <thead><tr><th>N°</th><th>Client</th><th>Date</th><th>Montant</th><th>Statut</th></tr></thead>
      <tbody>
        @for (c of commandes(); track c.id) {
          <tr>
            <td>{{ c.id }}</td><td>{{ c.clientUsername }}</td>
            <td>{{ c.dateCreation | date: 'dd/MM/yyyy HH:mm' }}</td>
            <td>{{ c.montantTotal | currency: 'EUR' }}</td>
            <td><app-statut [statut]="c.statut" /></td>
          </tr>
        }
      </tbody>
    </table>

    <h2>Tous les paiements</h2>
    <table>
      <thead><tr><th>N°</th><th>Client</th><th>Commande</th><th>Montant</th><th>Statut</th></tr></thead>
      <tbody>
        @for (p of paiements(); track p.id) {
          <tr>
            <td>{{ p.id }}</td><td>{{ p.clientUsername }}</td><td>{{ p.commandeId }}</td>
            <td>{{ p.montant | currency: 'EUR' }}</td>
            <td><app-statut [statut]="p.statut" /></td>
          </tr>
        }
      </tbody>
    </table>
  `,
})
export class AdminPage implements OnInit {
  private readonly api = inject(ApiService);
  protected readonly commandes = signal<Commande[]>([]);
  protected readonly paiements = signal<Paiement[]>([]);
  protected readonly erreur = signal<string | null>(null);
  protected readonly nbPayees = computed(() => this.commandes().filter((c) => c.statut === 'PAYEE').length);
  protected readonly ca = computed(() =>
    this.commandes().filter((c) => c.statut === 'PAYEE').reduce((t, c) => t + c.montantTotal, 0),
  );

  ngOnInit(): void {
    forkJoin([this.api.toutesLesCommandes(), this.api.tousLesPaiements()]).subscribe({
      next: ([c, p]) => {
        this.commandes.set(c);
        this.paiements.set(p);
      },
      error: (e) => this.erreur.set(messageErreur(e)),
    });
  }
}
