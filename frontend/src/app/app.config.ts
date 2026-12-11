import { registerLocaleData } from '@angular/common';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import localeFr from '@angular/common/locales/fr';
import {
  ApplicationConfig,
  inject,
  LOCALE_ID,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { routes } from './app.routes';
import { authInterceptor } from './core/auth.interceptor';
import { AuthService } from './core/auth.service';

registerLocaleData(localeFr);

export const appConfig: ApplicationConfig = {
  providers: [
    { provide: LOCALE_ID, useValue: 'fr-FR' },
    provideBrowserGlobalErrorListeners(),
    // ÉTAPE 2 — Angular attend la fin de AuthService.init() avant d'afficher la moindre page :
    // on sait ainsi dès le départ si l'utilisateur est connecté, et les guards (ÉTAPE 3) décident sur une info fiable.
    provideAppInitializer(() => inject(AuthService).init()),
    provideRouter(routes, withComponentInputBinding()),
    // ÉTAPE 5 — chaque requête HttpClient traverse authInterceptor, qui ajoute le jeton pour les appels vers Kong.
    provideHttpClient(withInterceptors([authInterceptor])),
  ],
};
