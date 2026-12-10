import { Component, input } from '@angular/core';

const LIBELLES: Record<string, string> = {
  EN_ATTENTE_PAIEMENT: 'En attente de paiement',
  PAYEE: 'Payée',
  ANNULEE: 'Annulée',
  ACCEPTE: 'Accepté',
  REFUSE: 'Refusé',
};

@Component({
  selector: 'app-statut',
  template: `<span class="badge {{ statut() }}">{{ libelle() }}</span>`,
})
export class StatutBadge {
  readonly statut = input.required<string>();
  protected libelle(): string {
    return LIBELLES[this.statut()] ?? this.statut();
  }
}
