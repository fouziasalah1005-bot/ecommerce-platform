import { CurrencyPipe } from '@angular/common';
import { Component, ElementRef, effect, inject, signal, viewChild } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { messageErreur } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { PanierService } from '../core/panier.service';

/**
 * Mini-panier : tiroir latéral ouvert à chaque ajout.
 * L'utilisateur voit immédiatement le résultat de son action et choisit
 * entre « Continuer mes achats » et « Passer la commande », sans changer de page.
 */
@Component({
  selector: 'app-mini-panier',
  imports: [CurrencyPipe, RouterLink],
  host: { '(document:keydown.escape)': 'fermer()' },
  template: `
    @if (panier.tiroirOuvert()) {
      <div class="tiroir-fond" (click)="fermer()" aria-hidden="true"></div>
      <aside class="tiroir" role="dialog" aria-modal="true" aria-labelledby="titre-mini-panier">
        <header class="tiroir-entete">
          @if (panier.dernierAjout(); as produit) {
            <h2 id="titre-mini-panier" class="confirmation"><span aria-hidden="true">✓</span> Ajouté au panier</h2>
          } @else {
            <h2 id="titre-mini-panier">Mon panier</h2>
          }
          <button #boutonFermer class="icone" (click)="fermer()" aria-label="Fermer le panier">✕</button>
        </header>

        @if (panier.lignes().length === 0) {
          <div class="tiroir-vide">
            <p class="muted">Votre panier est vide.</p>
            <button class="secondary" (click)="fermer()">Voir le catalogue</button>
          </div>
        } @else {
          <ul class="tiroir-lignes">
            @for (l of panier.lignes(); track l.produit) {
              <li [class.mise-en-avant]="l.produit === panier.dernierAjout()">
                <div class="ligne-infos">
                  <strong>{{ l.produit }}</strong>
                  <span class="muted">{{ l.prixUnitaire | currency: 'EUR' }} l'unité</span>
                </div>
                <div class="ligne-actions">
                  <div class="stepper" role="group" [attr.aria-label]="'Quantité de ' + l.produit">
                    <button class="secondary" (click)="panier.changerQuantite(l.produit, -1)"
                            [attr.aria-label]="'Retirer un ' + l.produit">−</button>
                    <span aria-live="polite">{{ l.quantite }}</span>
                    <button class="secondary" (click)="panier.changerQuantite(l.produit, 1)"
                            [attr.aria-label]="'Ajouter un ' + l.produit">+</button>
                  </div>
                  <strong class="sous-total">{{ l.quantite * l.prixUnitaire | currency: 'EUR' }}</strong>
                  <button class="icone" (click)="panier.retirer(l.produit)"
                          [attr.aria-label]="'Supprimer ' + l.produit + ' du panier'" title="Supprimer">🗑</button>
                </div>
              </li>
            }
          </ul>

          <footer class="tiroir-pied">
            <div class="row total-ligne">
              <span>Total ({{ panier.nbArticles() }} article{{ panier.nbArticles() > 1 ? 's' : '' }})</span>
              <strong>{{ panier.total() | currency: 'EUR' }}</strong>
            </div>
            @if (erreur()) { <p class="error" role="alert">{{ erreur() }}</p> }

            @if (auth.isClient()) {
              <button class="pleine-largeur" (click)="commander()" [disabled]="enCours()">
                {{ enCours() ? 'Commande en cours…' : 'Passer la commande' }}
              </button>
            } @else if (auth.authenticated()) {
              <p class="muted">Seul un compte client peut passer commande.</p>
            } @else {
              <button class="pleine-largeur" (click)="auth.login('/panier')">Se connecter pour commander</button>
              <p class="muted petit">Votre panier est conservé pendant la connexion.</p>
            }
            <button class="secondary pleine-largeur" (click)="fermer()">Continuer mes achats</button>
            <a routerLink="/panier" (click)="fermer()" class="lien-detail">Voir le panier détaillé</a>
          </footer>
        }
      </aside>
    }
  `,
})
export class MiniPanier {
  protected readonly panier = inject(PanierService);
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  private readonly boutonFermer = viewChild<ElementRef<HTMLButtonElement>>('boutonFermer');
  /** Élément qui avait le focus avant l'ouverture (bouton « Ajouter »), pour l'y ramener à la fermeture. */
  private focusPrecedent: HTMLElement | null = null;

  constructor() {
    effect(() => {
      const bouton = this.boutonFermer();
      if (bouton) {
        this.focusPrecedent ??= document.activeElement as HTMLElement | null;
        bouton.nativeElement.focus();
      }
    });
  }

  protected fermer(): void {
    if (!this.panier.tiroirOuvert()) return;
    this.panier.fermer();
    this.erreur.set(null);
    this.focusPrecedent?.focus();
    this.focusPrecedent = null;
  }

  protected commander(): void {
    this.enCours.set(true);
    this.erreur.set(null);
    this.panier.commander().subscribe({
      next: (commande) => {
        this.enCours.set(false);
        this.panier.fermer();
        this.focusPrecedent = null;
        this.router.navigate(['/commandes', commande.id, 'paiement']);
      },
      error: (e) => {
        this.erreur.set(messageErreur(e));
        this.enCours.set(false);
      },
    });
  }
}
