package com.ecommerce.paiement.service.impl;

import com.ecommerce.paiement.client.CommandeClient;
import com.ecommerce.paiement.client.dto.CommandeClientResponse;
import com.ecommerce.paiement.dto.request.PaiementRequest;
import com.ecommerce.paiement.dto.response.PaiementResponse;
import com.ecommerce.paiement.entity.Paiement;
import com.ecommerce.paiement.entity.enums.MoyenPaiement;
import com.ecommerce.paiement.entity.enums.StatutPaiement;
import com.ecommerce.paiement.exception.BusinessRuleException;
import com.ecommerce.paiement.mapper.PaiementMapper;
import com.ecommerce.paiement.repository.PaiementRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

/** Test unitaire du service de paiement : dépôt et client HTTP simulés avec Mockito, vrai prestataire simulé. */
class PaiementServiceImplTest {

    private static final CommandeClientResponse COMMANDE_EN_ATTENTE =
            new CommandeClientResponse(7L, "client-a", "EN_ATTENTE_PAIEMENT", new BigDecimal("49.90"));

    private final PaiementRepository paiementRepository = mock(PaiementRepository.class);
    private final CommandeClient commandeClient = mock(CommandeClient.class);
    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
    private PaiementServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PaiementServiceImpl(paiementRepository, new PaiementMapper(), commandeClient,
                new PrestatairePaiementSimule(), meterRegistry);
        given(paiementRepository.save(any(Paiement.class))).willAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void carteValide_paiementAccepte_carteMasquee_commandeMarqueePayee() {
        given(commandeClient.recupererPourUtilisateur(7L)).willReturn(COMMANDE_EN_ATTENTE);

        PaiementResponse paiement = service.payer(new PaiementRequest(7L, MoyenPaiement.CARTE, "4111111111111111"));

        assertThat(paiement.statut()).isEqualTo(StatutPaiement.ACCEPTE);
        assertThat(paiement.montant()).isEqualByComparingTo("49.90");
        assertThat(paiement.clientId()).isEqualTo("client-a");
        assertThat(paiement.carteMasquee()).isEqualTo("**** **** **** 1111");
        assertThat(paiement.referenceTransaction()).startsWith("TX-");
        verify(commandeClient).marquerPayee(7L);
        assertThat(meterRegistry.get("ecommerce.paiements").tags("statut", "ACCEPTE", "moyen", "CARTE")
                .counter().count()).isEqualTo(1);
    }

    @Test
    void carteSeTerminantPar0000_paiementRefuse_commandeNonModifiee() {
        given(commandeClient.recupererPourUtilisateur(7L)).willReturn(COMMANDE_EN_ATTENTE);

        PaiementResponse paiement = service.payer(new PaiementRequest(7L, MoyenPaiement.CARTE, "4111111111110000"));

        assertThat(paiement.statut()).isEqualTo(StatutPaiement.REFUSE);
        assertThat(paiement.motifRefus()).contains("refusée");
        verify(commandeClient, never()).marquerPayee(any());
    }

    @Test
    void paypal_sansCarte_accepte() {
        given(commandeClient.recupererPourUtilisateur(7L)).willReturn(COMMANDE_EN_ATTENTE);

        PaiementResponse paiement = service.payer(new PaiementRequest(7L, MoyenPaiement.PAYPAL, null));

        assertThat(paiement.statut()).isEqualTo(StatutPaiement.ACCEPTE);
        assertThat(paiement.carteMasquee()).isNull();
    }

    @Test
    void commandeDejaPayee_409_sansAppelAuPrestataire() {
        given(commandeClient.recupererPourUtilisateur(7L))
                .willReturn(new CommandeClientResponse(7L, "client-a", "PAYEE", new BigDecimal("49.90")));

        assertThatThrownBy(() -> service.payer(new PaiementRequest(7L, MoyenPaiement.PAYPAL, null)))
                .isInstanceOf(BusinessRuleException.class);
        verify(paiementRepository, never()).save(any());
    }

    @Test
    void paiementDejaAccepteEnBase_409() {
        given(commandeClient.recupererPourUtilisateur(7L)).willReturn(COMMANDE_EN_ATTENTE);
        given(paiementRepository.existsByCommandeIdAndStatut(7L, StatutPaiement.ACCEPTE)).willReturn(true);

        assertThatThrownBy(() -> service.payer(new PaiementRequest(7L, MoyenPaiement.PAYPAL, null)))
                .isInstanceOf(BusinessRuleException.class);
    }
}
