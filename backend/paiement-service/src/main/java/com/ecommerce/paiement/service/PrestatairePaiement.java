package com.ecommerce.paiement.service;

import com.ecommerce.paiement.entity.enums.MoyenPaiement;

import java.math.BigDecimal;

/** Abstraction du prestataire de paiement externe (banque, PSP…). */
public interface PrestatairePaiement {

    ResultatTransaction autoriser(BigDecimal montant, MoyenPaiement moyen, String numeroCarte);

    record ResultatTransaction(boolean accepte, String reference, String motifRefus) {

        public static ResultatTransaction acceptee(String reference) {
            return new ResultatTransaction(true, reference, null);
        }

        public static ResultatTransaction refusee(String motif) {
            return new ResultatTransaction(false, null, motif);
        }
    }
}
