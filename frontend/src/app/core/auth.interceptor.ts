import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { from, switchMap } from 'rxjs';
import { appSettings } from '../config';
import { AuthService } from './auth.service';

/** Ajoute "Authorization: Bearer <access_token>" à chaque appel vers la gateway Kong. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.startsWith(appSettings.apiUrl)) {
    return next(req);
  }
  const auth = inject(AuthService);
  return from(auth.getValidToken()).pipe(
    switchMap((token) =>
      next(token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req),
    ),
  );
};
