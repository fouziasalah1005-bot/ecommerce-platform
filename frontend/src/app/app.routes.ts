import { Routes } from '@angular/router';
import { adminGuard, clientGuard } from './core/guards';
import { CataloguePage } from './pages/catalogue';
import { PanierPage } from './pages/panier';

export const routes: Routes = [
  { path: '', component: CataloguePage, title: 'Catalogue' },
  { path: 'panier', component: PanierPage, title: 'Panier' },
  {
    path: 'commandes',
    canActivate: [clientGuard],
    loadComponent: () => import('./pages/commandes').then((m) => m.CommandesPage),
    title: 'Mes commandes',
  },
  {
    path: 'commandes/:id/paiement',
    canActivate: [clientGuard],
    loadComponent: () => import('./pages/paiement').then((m) => m.PaiementPage),
    title: 'Paiement',
  },
  {
    path: 'paiements',
    canActivate: [clientGuard],
    loadComponent: () => import('./pages/paiements').then((m) => m.PaiementsPage),
    title: 'Mes paiements',
  },
  {
    path: 'admin',
    canActivate: [adminGuard],
    loadComponent: () => import('./pages/admin').then((m) => m.AdminPage),
    title: 'Administration',
  },
  { path: '**', redirectTo: '' },
];
