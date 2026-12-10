package com.ecommerce.paiement.service.impl;

import com.ecommerce.paiement.entity.enums.MoyenPaiement;
import com.ecommerce.paiement.service.PrestatairePaiement;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/** Prestataire simulé : toute carte se terminant par 0000 est refusée. */
@Component
public class PrestatairePaiementSimule implements PrestatairePaiement {

    private static final String SUFFIXE_CARTE_REFUSEE = "0000";

    @Override
    public ResultatTransaction autoriser(BigDecimal montant, MoyenPaiement moyen, String numeroCarte) {
        if (moyen == MoyenPaiement.CARTE && numeroCarte.endsWith(SUFFIXE_CARTE_REFUSEE)) {
            return ResultatTransaction.refusee("Carte refusée par la banque (simulation)");
        }
        return ResultatTransaction.acceptee("TX-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }
}
