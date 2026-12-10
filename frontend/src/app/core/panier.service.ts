import { Injectable, computed, signal } from '@angular/core';
import { LigneCommande, Produit } from './models';

@Injectable({ providedIn: 'root' })
export class PanierService {
  readonly lignes = signal<LigneCommande[]>([]);
  readonly nbArticles = computed(() => this.lignes().reduce((n, l) => n + l.quantite, 0));
  readonly total = computed(() => this.lignes().reduce((t, l) => t + l.quantite * l.prixUnitaire, 0));

  ajouter(p: Produit): void {
    this.lignes.update((lignes) => {
      const existante = lignes.find((l) => l.produit === p.nom);
      return existante
        ? lignes.map((l) => (l === existante ? { ...l, quantite: l.quantite + 1 } : l))
        : [...lignes, { produit: p.nom, quantite: 1, prixUnitaire: p.prix }];
    });
  }

  changerQuantite(produit: string, delta: number): void {
    this.lignes.update((lignes) =>
      lignes
        .map((l) => (l.produit === produit ? { ...l, quantite: l.quantite + delta } : l))
        .filter((l) => l.quantite > 0),
    );
  }

  vider(): void {
    this.lignes.set([]);
  }
}
