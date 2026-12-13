import { CurrencyPipe } from '@angular/common';
import { Component, inject, input } from '@angular/core';
import { LigneCommande } from '../core/models';
import { PanierService } from '../core/panier.service';

/**
 * Une ligne du panier, partagée par le mini-panier et la page /panier (même comportement partout).
 *
 * Choix d'ergonomie :
 *  - le bouton « − » s'arrête à 1 : on ne supprime jamais un article par un clic de trop ;
 *    la suppression passe par le bouton « Supprimer », explicite et libellé en texte ;
 *  - boutons de 40 px minimum (cible tactile confortable) ;
 *  - prix unitaire rappelé sous le nom, sous-total aligné à droite (lecture en colonne des montants).
 */
@Component({
  selector: 'app-ligne-panier',
  imports: [CurrencyPipe],
  host: { class: 'ligne-panier', '[class.mise-en-avant]': 'miseEnAvant()' },
  template: `
    <div class="ligne-infos">
      <strong class="ligne-nom">{{ ligne().produit }}</strong>
      <span class="muted">{{ ligne().prixUnitaire | currency: 'EUR' }} l'unité</span>
    </div>
    <div class="ligne-actions">
      <div class="stepper" role="group" [attr.aria-label]="'Quantité de ' + ligne().produit">
        <button type="button" class="secondary" (click)="panier.changerQuantite(ligne().produit, -1)"
                [disabled]="ligne().quantite <= 1"
                [attr.aria-label]="'Diminuer la quantité de ' + ligne().produit">−</button>
        <span class="stepper-valeur" aria-live="polite">{{ ligne().quantite }}</span>
        <button type="button" class="secondary" (click)="panier.changerQuantite(ligne().produit, 1)"
                [attr.aria-label]="'Augmenter la quantité de ' + ligne().produit">+</button>
      </div>
      <strong class="montant sous-total">{{ ligne().quantite * ligne().prixUnitaire | currency: 'EUR' }}</strong>
    </div>
    <button type="button" class="lien-supprimer" (click)="panier.retirer(ligne().produit)"
            [attr.aria-label]="'Supprimer ' + ligne().produit + ' du panier'">Supprimer</button>
  `,
})
export class LignePanier {
  protected readonly panier = inject(PanierService);
  readonly ligne = input.required<LigneCommande>();
  /** Surligne le produit qui vient d'être ajouté (retour visuel de l'action). */
  readonly miseEnAvant = input(false);
}
