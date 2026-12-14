package com.ecommerce.commande.entity;

import com.ecommerce.commande.entity.enums.StatutCommande;
import com.ecommerce.commande.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Test unitaire : règles métier de la commande, sans Spring ni base de données. */
class CommandeTest {

    @Test
    void nouvelleCommande_estEnAttenteDePaiement_etSansMontant() {
        Commande commande = new Commande("client-1");

        assertThat(commande.getStatut()).isEqualTo(StatutCommande.EN_ATTENTE_PAIEMENT);
        assertThat(commande.getMontantTotal()).isEqualByComparingTo("0");
        assertThat(commande.getDateCreation()).isNotNull();
    }

    @Test
    void ajouterLigne_additionneLesSousTotaux() {
        Commande commande = new Commande("client-1");

        commande.ajouterLigne(new LigneCommande("Casque", 2, new BigDecimal("129.90")));
        commande.ajouterLigne(new LigneCommande("Souris", 1, new BigDecimal("19.99")));

        assertThat(commande.getLignes()).hasSize(2);
        assertThat(commande.getMontantTotal()).isEqualByComparingTo("279.79");
    }

    @Test
    void changerStatut_depuisEnAttente_estAccepte() {
        Commande commande = new Commande("client-1");

        commande.changerStatut(StatutCommande.PAYEE);

        assertThat(commande.getStatut()).isEqualTo(StatutCommande.PAYEE);
    }

    @Test
    void changerStatut_commandeDejaPayee_estRefuse() {
        Commande commande = new Commande("client-1");
        commande.changerStatut(StatutCommande.PAYEE);

        assertThatThrownBy(() -> commande.changerStatut(StatutCommande.ANNULEE))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("déjà PAYEE");
    }

    @Test
    void lignes_neSontPasModifiablesDeLExterieur() {
        Commande commande = new Commande("client-1");

        assertThatThrownBy(() -> commande.getLignes().add(new LigneCommande("X", 1, BigDecimal.ONE)))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
