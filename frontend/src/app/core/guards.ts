import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

/** Fabrique un guard : connexion Keycloak si besoin, puis contrôle du rôle du realm. */
function roleGuard(role: 'CLIENT' | 'ADMIN'): CanActivateFn {
  return async (_route, state) => {
    const auth = inject(AuthService);
    const router = inject(Router);
    if (!auth.authenticated()) {
      await auth.login(state.url);
      return false;
    }
    return auth.roles().includes(role) ? true : router.createUrlTree(['/']);
  };
}

/** Pages réservées au rôle CLIENT (commandes, paiement). */
export const clientGuard = roleGuard('CLIENT');

/** Pages réservées au rôle ADMIN. */
export const adminGuard = roleGuard('ADMIN');
