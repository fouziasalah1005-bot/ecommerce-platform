import { CurrencyPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { messageErreur } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { PanierService } from '../core/panier.service';
import { LignePanier } from '../layout/ligne-panier';

/**
 * Page panier, centrée : liste des articles à gauche, récapitulatif à droite (empilés sur mobile).
 * Le récapitulatif reste visible pendant le défilement et porte l'action principale « Passer la commande ».
 */
@Component({
  selector: 'app-panier',
  imports: [CurrencyPipe, RouterLink, LignePanier],
  template: `
    <section class="page-panier" aria-labelledby="titre-panier">
      <h1 id="titre-panier">
        Mon panier
        @if (panier.nbArticles() > 0) {
          <span class="muted titre-compte">({{ panier.nbArticles() }} article{{ panier.nbArticles() > 1 ? 's' : '' }})</span>
        }
      </h1>

      @if (panier.lignes().length === 0) {
        <div class="card etat-vide">
          <div class="etat-vide-icone" aria-hidden="true">🛒</div>
          <h2>Votre panier est vide</h2>
          <p class="muted">Ajoutez des produits depuis le catalogue pour passer commande.</p>
          <a routerLink="/" class="button">Voir le catalogue</a>
        </div>
      } @else {
        <div class="panier-grille">
          <div class="card panier-lignes">
            @for (l of panier.lignes(); track l.produit) {
              <app-ligne-panier [ligne]="l" />
            }
          </div>

          <aside class="card recapitulatif" aria-labelledby="titre-recap">
            <h2 id="titre-recap">Récapitulatif</h2>
            <div class="row">
              <span>Sous-total</span>
              <span class="montant">{{ panier.total() | currency: 'EUR' }}</span>
            </div>
            <div class="row recap-total" aria-live="polite">
              <span>Total</span>
              <strong class="montant">{{ panier.total() | currency: 'EUR' }}</strong>
            </div>

            @if (erreur()) { <p class="error" role="alert">{{ erreur() }}</p> }

            @if (auth.isClient()) {
              <button type="button" class="pleine-largeur" (click)="commander()" [disabled]="enCours()">
                {{ enCours() ? 'Commande en cours…' : 'Passer la commande' }}
              </button>
            } @else if (auth.authenticated()) {
              <p class="muted petit">Seul un compte client peut passer commande.</p>
            } @else {
              <button type="button" class="pleine-largeur" (click)="auth.login('/panier')">Se connecter pour commander</button>
              <p class="muted petit">Votre panier est conservé pendant la connexion.</p>
            }
            <a routerLink="/" class="lien-retour">← Continuer mes achats</a>
          </aside>
        </div>
      }
    </section>
  `,
})
export class PanierPage {
  protected readonly panier = inject(PanierService);
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected commander(): void {
    this.enCours.set(true);
    this.erreur.set(null);
    this.panier.commander().subscribe({
      next: (commande) => {
        this.router.navigate(['/commandes', commande.id, 'paiement']);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.enCours.set(false);
      },
    });
  }
}
