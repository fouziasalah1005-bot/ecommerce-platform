import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { ApiService } from './api.service';
import { Commande, LigneCommande, Produit } from './models';

/** Clé de stockage : le panier survit au rechargement et à la redirection vers Keycloak (connexion). */
const CLE_STOCKAGE = 'ecommerce.panier';

@Injectable({ providedIn: 'root' })
export class PanierService {
  private readonly api = inject(ApiService);

  readonly lignes = signal<LigneCommande[]>(PanierService.charger());
  readonly nbArticles = computed(() => this.lignes().reduce((n, l) => n + l.quantite, 0));
  readonly total = computed(() => this.lignes().reduce((t, l) => t + l.quantite * l.prixUnitaire, 0));

  /** État du mini-panier (tiroir latéral) et dernier produit ajouté, pour le message de confirmation. */
  readonly tiroirOuvert = signal(false);
  readonly dernierAjout = signal<string | null>(null);

  constructor() {
    // Le panier ne contient aucune donnée sensible (pas de jeton) : localStorage convient
    effect(() => localStorage.setItem(CLE_STOCKAGE, JSON.stringify(this.lignes())));
  }

  quantiteDe(produit: string): number {
    return this.lignes().find((l) => l.produit === produit)?.quantite ?? 0;
  }

  /** Ajoute un produit et ouvre le mini-panier : retour visuel immédiat, sans quitter la page. */
  ajouter(p: Produit): void {
    this.lignes.update((lignes) => {
      const existante = lignes.find((l) => l.produit === p.nom);
      return existante
        ? lignes.map((l) => (l === existante ? { ...l, quantite: l.quantite + 1 } : l))
        : [...lignes, { produit: p.nom, quantite: 1, prixUnitaire: p.prix }];
    });
    this.dernierAjout.set(p.nom);
    this.tiroirOuvert.set(true);
  }

  changerQuantite(produit: string, delta: number): void {
    this.lignes.update((lignes) =>
      lignes
        .map((l) => (l.produit === produit ? { ...l, quantite: l.quantite + delta } : l))
        .filter((l) => l.quantite > 0),
    );
  }

  retirer(produit: string): void {
    this.lignes.update((lignes) => lignes.filter((l) => l.produit !== produit));
  }

  vider(): void {
    this.lignes.set([]);
  }

  ouvrir(): void {
    this.dernierAjout.set(null);
    this.tiroirOuvert.set(true);
  }

  fermer(): void {
    this.tiroirOuvert.set(false);
  }

  /** Crée la commande à partir du panier, puis le vide en cas de succès. */
  commander(): Observable<Commande> {
    return this.api.creerCommande(this.lignes()).pipe(tap(() => this.vider()));
  }

  private static charger(): LigneCommande[] {
    try {
      const brut = JSON.parse(localStorage.getItem(CLE_STOCKAGE) ?? '[]');
      return Array.isArray(brut) ? brut : [];
    } catch {
      return [];
    }
  }
}
