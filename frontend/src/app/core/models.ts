export type StatutCommande = 'EN_ATTENTE_PAIEMENT' | 'PAYEE' | 'ANNULEE';
export type MoyenPaiement = 'CARTE' | 'PAYPAL';
export type StatutPaiement = 'ACCEPTE' | 'REFUSE';

export interface Produit {
  id: number;
  nom: string;
  description: string;
  prix: number;
  emoji: string;
}

export interface LigneCommande {
  produit: string;
  quantite: number;
  prixUnitaire: number;
}

export interface Commande {
  id: number;
  clientUsername: string;
  dateCreation: string;
  statut: StatutCommande;
  montantTotal: number;
  lignes: LigneCommande[];
}

export interface Paiement {
  id: number;
  commandeId: number;
  clientUsername: string;
  montant: number;
  moyen: MoyenPaiement;
  statut: StatutPaiement;
  carteMasquee: string | null;
  referenceTransaction: string | null;
  motifRefus: string | null;
  datePaiement: string;
}
