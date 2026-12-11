import { Component, effect, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth.service';
import { PanierService } from './core/panier.service';
import { MiniPanier } from './layout/mini-panier';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, MiniPanier],
  templateUrl: './app.html',
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly panier = inject(PanierService);

  /** Petite animation de l'icône panier quand le nombre d'articles change. */
  protected readonly rebond = signal(false);

  constructor() {
    let precedent = this.panier.nbArticles();
    effect(() => {
      const n = this.panier.nbArticles();
      if (n > precedent) {
        this.rebond.set(true);
        setTimeout(() => this.rebond.set(false), 400);
      }
      precedent = n;
    });
  }

  /** Le panier est stocké dans le navigateur : on le vide pour ne pas le laisser au prochain utilisateur. */
  protected deconnexion(): void {
    this.panier.vider();
    this.auth.logout();
  }
}
