import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

// ÉTAPE 3 — Les guards décident si une page du front peut s'afficher.
// Ce n'est que du confort d'utilisation : masquer une page ne protège aucune donnée, puisqu'un utilisateur
// peut toujours appeler l'API à la main. La vraie protection est faite par Kong (ÉTAPE 6) et par le backend (ÉTAPE 7).
function roleGuard(role: 'CLIENT' | 'ADMIN'): CanActivateFn {
  return async (_route, state) => {
    const auth = inject(AuthService);
    const router = inject(Router);
    // Pas connecté : on lance la connexion Keycloak et on demande à revenir sur la page visée (state.url).
    if (!auth.authenticated()) {
      await auth.login(state.url);
      return false;
    }
    // Connecté sans le bon rôle (rôles lus dans le jeton) : retour au catalogue.
    return auth.roles().includes(role) ? true : router.createUrlTree(['/']);
  };
}

export const clientGuard = roleGuard('CLIENT');

export const adminGuard = roleGuard('ADMIN');
