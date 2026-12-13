import { CurrencyPipe } from '@angular/common';
import { Component, ElementRef, effect, inject, signal, viewChild } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { messageErreur } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { PanierService } from '../core/panier.service';
import { LignePanier } from './ligne-panier';

/**
 * Mini-panier : fenêtre modale centrée, ouverte à chaque ajout.
 * L'utilisateur voit immédiatement le résultat de son action et choisit
 * entre « Continuer mes achats » et « Passer la commande », sans changer de page.
 *
 * Accessibilité d'une modale :
 *  - focus placé sur la fenêtre à l'ouverture, rendu au bouton d'origine à la fermeture ;
 *  - Tab / Maj+Tab restent dans la fenêtre (piège à focus) ;
 *  - fermeture par Échap, par le bouton ✕ ou par un clic sur le fond ;
 *  - la page derrière ne défile plus tant que la fenêtre est ouverte.
 */
@Component({
  selector: 'app-mini-panier',
  imports: [CurrencyPipe, RouterLink, LignePanier],
  host: { '(document:keydown.escape)': 'fermer()' },
  template: `
    @if (panier.tiroirOuvert()) {
      <div class="modale-fond" (click)="fermer()" aria-hidden="true"></div>
      <div #modale class="modale-panier" role="dialog" aria-modal="true" aria-labelledby="titre-mini-panier"
           (keydown.tab)="garderFocus($event)" (keydown.shift.tab)="garderFocus($event)">
        <header class="modale-entete">
          @if (panier.dernierAjout(); as produit) {
            <h2 id="titre-mini-panier" class="confirmation"><span aria-hidden="true">✓</span> Ajouté au panier</h2>
          } @else {
            <h2 id="titre-mini-panier">Mon panier</h2>
          }
          <button #boutonFermer type="button" class="icone" (click)="fermer()" aria-label="Fermer le panier">✕</button>
        </header>

        @if (panier.lignes().length === 0) {
          <div class="etat-vide">
            <div class="etat-vide-icone" aria-hidden="true">🛒</div>
            <p class="muted">Votre panier est vide.</p>
            <button type="button" (click)="fermer()">Voir le catalogue</button>
          </div>
        } @else {
          <div class="modale-corps">
            @for (l of panier.lignes(); track l.produit) {
              <app-ligne-panier [ligne]="l" [miseEnAvant]="l.produit === panier.dernierAjout()" />
            }
          </div>

          <footer class="modale-pied">
            <div class="row total-ligne" aria-live="polite">
              <span>Total ({{ panier.nbArticles() }} article{{ panier.nbArticles() > 1 ? 's' : '' }})</span>
              <strong class="montant">{{ panier.total() | currency: 'EUR' }}</strong>
            </div>
            @if (erreur()) { <p class="error" role="alert">{{ erreur() }}</p> }

            <!-- Action principale en premier et en couleur pleine, action secondaire en contour -->
            <div class="modale-actions">
              <button type="button" class="secondary" (click)="fermer()">Continuer mes achats</button>
              @if (auth.isClient()) {
                <button type="button" (click)="commander()" [disabled]="enCours()">
                  {{ enCours() ? 'Commande en cours…' : 'Passer la commande' }}
                </button>
              } @else if (!auth.authenticated()) {
                <button type="button" (click)="auth.login('/panier')">Se connecter pour commander</button>
              }
            </div>
            @if (auth.authenticated() && !auth.isClient()) {
              <p class="muted petit">Seul un compte client peut passer commande.</p>
            } @else if (!auth.authenticated()) {
              <p class="muted petit">Votre panier est conservé pendant la connexion.</p>
            }
            <a routerLink="/panier" (click)="fermer()" class="lien-detail">Voir le panier détaillé</a>
          </footer>
        }
      </div>
    }
  `,
})
export class MiniPanier {
  protected readonly panier = inject(PanierService);
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly enCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  private readonly modale = viewChild<ElementRef<HTMLElement>>('modale');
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
    // La page derrière la fenêtre ne défile plus pendant que la fenêtre est ouverte
    effect(() => document.body.classList.toggle('modale-ouverte', this.panier.tiroirOuvert()));
  }

  protected fermer(): void {
    if (!this.panier.tiroirOuvert()) return;
    this.panier.fermer();
    this.erreur.set(null);
    this.focusPrecedent?.focus();
    this.focusPrecedent = null;
  }

  /** Piège à focus : après le dernier élément on revient au premier, et inversement. */
  protected garderFocus(event: Event): void {
    const conteneur = this.modale()?.nativeElement;
    if (!conteneur) return;
    const focusables = Array.from(
      conteneur.querySelectorAll<HTMLElement>('button:not([disabled]), a[href], input, select, [tabindex]:not([tabindex="-1"])'),
    );
    if (focusables.length === 0) return;
    const premier = focusables[0];
    const dernier = focusables[focusables.length - 1];
    const arriere = (event as KeyboardEvent).shiftKey;
    if (arriere && document.activeElement === premier) {
      dernier.focus();
      event.preventDefault();
    } else if (!arriere && document.activeElement === dernier) {
      premier.focus();
      event.preventDefault();
    }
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
