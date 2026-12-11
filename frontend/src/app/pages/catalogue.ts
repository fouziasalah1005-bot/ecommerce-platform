import { CurrencyPipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { Produit } from '../core/models';
import { AuthService } from '../core/auth.service';
import { PanierService } from '../core/panier.service';

@Component({
  selector: 'app-catalogue',
  imports: [CurrencyPipe],
  template: `
    <h1>Catalogue</h1>
    <div class="grid">
      @for (p of produits; track p.id) {
        <article class="card produit">
          <div class="emoji">{{ p.emoji }}</div>
          <h3>{{ p.nom }}</h3>
          <p class="muted">{{ p.description }}</p>
          <div class="row">
            <strong class="prix">{{ p.prix | currency: 'EUR' }}</strong>
            @if (!auth.isAdmin()) {
              <button (click)="panier.ajouter(p)" [attr.aria-label]="'Ajouter ' + p.nom + ' au panier'">
                Ajouter au panier
              </button>
            }
          </div>
          @if (panier.quantiteDe(p.nom); as qte) {
            <button class="dans-panier" (click)="panier.ouvrir()">
              <span aria-hidden="true">✓</span> {{ qte }} dans le panier
            </button>
          }
        </article>
      }
    </div>
  `,
})
export class CataloguePage {
  protected readonly panier = inject(PanierService);
  protected readonly auth = inject(AuthService);

  protected readonly produits: Produit[] = [
    { id: 1, nom: 'Casque audio', description: 'Réduction de bruit active', prix: 129.9, emoji: '🎧' },
    { id: 2, nom: 'Clavier mécanique', description: 'Switches tactiles, rétroéclairé', prix: 89.0, emoji: '⌨️' },
    { id: 3, nom: 'Souris sans fil', description: 'Capteur 16 000 DPI', prix: 49.5, emoji: '🖱️' },
    { id: 4, nom: 'Écran 27"', description: 'QHD 165 Hz', prix: 279.0, emoji: '🖥️' },
    { id: 5, nom: 'Webcam HD', description: '1080p, micro intégré', prix: 59.9, emoji: '📷' },
    { id: 6, nom: 'Lampe de bureau', description: 'LED, intensité réglable', prix: 34.0, emoji: '💡' },
  ];
}
