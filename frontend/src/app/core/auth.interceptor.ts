import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { from, switchMap } from 'rxjs';
import { appSettings } from '../config';
import { AuthService } from './auth.service';

// ÉTAPE 5 — Envoi du jeton : toute requête HttpClient passe ici avant de partir.
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  // On n'ajoute le jeton QUE pour les appels vers Kong. L'envoyer à un autre site
  // (police de caractères, CDN…) reviendrait à lui donner le droit d'agir au nom de l'utilisateur.
  if (!req.url.startsWith(appSettings.apiUrl)) {
    return next(req);
  }
  const auth = inject(AuthService);
  // getValidToken renouvelle le jeton s'il est presque expiré, puis on ajoute l'en-tête standard OAuth2 :
  //   Authorization: Bearer <access token>
  // "Bearer" signifie "porteur" : quiconque présente ce jeton est considéré comme l'utilisateur.
  // C'est pourquoi il circule uniquement en HTTPS en production, et qu'il expire vite.
  // Sans utilisateur connecté, la requête part sans jeton et Kong répondra 401.
  return from(auth.getValidToken()).pipe(
    switchMap((token) =>
      next(token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req),
    ),
  );
};
