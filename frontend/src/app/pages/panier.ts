import { CurrencyPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { ApiService, messageErreur } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { PanierService } from '../core/panier.service';

@Component({
  selector: 'app-panier',
  imports: [CurrencyPipe, RouterLink],
  template: `
    <h1>Mon panier</h1>
    @if (panier.lignes().length === 0) {
      <p class="muted">Votre panier est vide. <a routerLink="/">Voir le catalogue</a></p>
    } @else {
      <table>
        <thead><tr><th>Produit</th><th>Prix</th><th>Quantité</th><th>Sous-total</th></tr></thead>
        <tbody>
          @for (l of panier.lignes(); track l.produit) {
            <tr>
              <td>{{ l.produit }}</td>
              <td>{{ l.prixUnitaire | currency: 'EUR' }}</td>
              <td>
                <button class="small secondary" (click)="panier.changerQuantite(l.produit, -1)">−</button>
                {{ l.quantite }}
                <button class="small secondary" (click)="panier.changerQuantite(l.produit, 1)">+</button>
              </td>
              <td>{{ l.quantite * l.prixUnitaire | currency: 'EUR' }}</td>
            </tr>
          }
        </tbody>
      </table>
      <div class="row total">
        <span>Total : <strong>{{ panier.total() | currency: 'EUR' }}</strong></span>
        @if (auth.isClient()) {
          <button (click)="commander()" [disabled]="enCours()">Passer la commande</button>
        } @else if (auth.authenticated()) {
          <span class="muted">Seul un compte client peut passer commande.</span>
        } @else {
          <button (click)="auth.login('/panier')">Se connecter pour commander</button>
        }
      </div>
      @if (erreur()) { <p class="error">{{ erreur() }}</p> }
    }
  `,
})
export class PanierPage {
  protected readonly panier = inject(PanierService);
  protected readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  private readonly router = inject(Router);

  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected commander(): void {
    this.enCours.set(true);
    this.erreur.set(null);
    this.api.creerCommande(this.panier.lignes()).subscribe({
      next: (commande) => {
        this.panier.vider();
        this.router.navigate(['/commandes', commande.id, 'paiement']);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.enCours.set(false);
      },
    });
  }
}
