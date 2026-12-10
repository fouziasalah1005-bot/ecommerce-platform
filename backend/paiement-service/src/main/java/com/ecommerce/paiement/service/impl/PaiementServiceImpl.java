package com.ecommerce.paiement.service.impl;

import com.ecommerce.paiement.client.CommandeClient;
import com.ecommerce.paiement.client.dto.CommandeClientResponse;
import com.ecommerce.paiement.dto.request.PaiementRequest;
import com.ecommerce.paiement.dto.response.PaiementResponse;
import com.ecommerce.paiement.entity.Paiement;
import com.ecommerce.paiement.entity.enums.MoyenPaiement;
import com.ecommerce.paiement.entity.enums.StatutPaiement;
import com.ecommerce.paiement.exception.BusinessRuleException;
import com.ecommerce.paiement.exception.ResourceNotFoundException;
import com.ecommerce.paiement.mapper.PaiementMapper;
import com.ecommerce.paiement.repository.PaiementRepository;
import com.ecommerce.paiement.service.PaiementService;
import com.ecommerce.paiement.service.PrestatairePaiement;
import com.ecommerce.paiement.service.PrestatairePaiement.ResultatTransaction;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class PaiementServiceImpl implements PaiementService {

    private static final Logger log = LoggerFactory.getLogger(PaiementServiceImpl.class);

    private final PaiementRepository paiementRepository;
    private final PaiementMapper paiementMapper;
    private final CommandeClient commandeClient;
    private final PrestatairePaiement prestatairePaiement;
    private final MeterRegistry meterRegistry;

    public PaiementServiceImpl(PaiementRepository paiementRepository, PaiementMapper paiementMapper,
                               CommandeClient commandeClient, PrestatairePaiement prestatairePaiement,
                               MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
        // Séries créées à 0 dès le démarrage : Grafana affiche 0 plutôt que "No data"
        for (StatutPaiement statut : StatutPaiement.values()) {
            for (MoyenPaiement moyen : MoyenPaiement.values()) {
                compteurPaiements(statut, moyen);
            }
        }
        montantEncaisse();
        this.paiementRepository = paiementRepository;
        this.paiementMapper = paiementMapper;
        this.commandeClient = commandeClient;
        this.prestatairePaiement = prestatairePaiement;
    }

    /**
     * La commande est lue avec le jeton de l'utilisateur : commande-service refuse (403) si elle ne lui appartient pas.
     * En cas de succès, le statut est mis à jour avec le jeton technique du micro-service.
     */
    @Override
    @Transactional
    public PaiementResponse payer(PaiementRequest request) {
        CommandeClientResponse commande = commandeClient.recupererPourUtilisateur(request.commandeId());
        verifierPayable(commande);

        Paiement paiement = new Paiement(commande.id(), commande.clientUsername(), commande.montantTotal(),
                request.moyen(), masquer(request.numeroCarte()));

        ResultatTransaction resultat = prestatairePaiement.autoriser(
                commande.montantTotal(), request.moyen(), request.numeroCarte());
        if (resultat.accepte()) {
            paiement.accepter(resultat.reference());
        } else {
            paiement.refuser(resultat.motifRefus());
        }
        paiement = paiementRepository.save(paiement);
        log.info("Paiement {} de la commande {} : {}", paiement.getId(), commande.id(), paiement.getStatut());
        enregistrerMetriques(paiement);

        if (paiement.estAccepte()) {
            commandeClient.marquerPayee(commande.id());
        }
        return paiementMapper.toResponse(paiement);
    }

    @Override
    public List<PaiementResponse> rechercher(String clientUsername, Long commandeId) {
        return paiementRepository.rechercher(clientUsername, commandeId).stream()
                .map(paiementMapper::toResponse)
                .toList();
    }

    @Override
    public PaiementResponse trouverParId(Long id) {
        return paiementRepository.findById(id)
                .map(paiementMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement", id));
    }

    /** Métriques métier : nombre de paiements par statut et par moyen, montant encaissé. */
    private void enregistrerMetriques(Paiement paiement) {
        compteurPaiements(paiement.getStatut(), paiement.getMoyen()).increment();
        if (paiement.estAccepte()) {
            montantEncaisse().record(paiement.getMontant().doubleValue());
        }
    }

    private Counter compteurPaiements(StatutPaiement statut, MoyenPaiement moyen) {
        return Counter.builder("ecommerce.paiements")
                .description("Nombre de paiements par statut et par moyen")
                .tag("statut", statut.name())
                .tag("moyen", moyen.name())
                .register(meterRegistry);
    }

    private DistributionSummary montantEncaisse() {
        return DistributionSummary.builder("ecommerce.paiements.montant.encaisse")
                .description("Montant des paiements acceptés")
                .baseUnit("euros")
                .register(meterRegistry);
    }

    private void verifierPayable(CommandeClientResponse commande) {
        if (!commande.estEnAttenteDePaiement()
                || paiementRepository.existsByCommandeIdAndStatut(commande.id(), StatutPaiement.ACCEPTE)) {
            throw new BusinessRuleException("La commande %d n'est pas en attente de paiement".formatted(commande.id()));
        }
    }

    private static String masquer(String numeroCarte) {
        return numeroCarte == null ? null : "**** **** **** " + numeroCarte.substring(numeroCarte.length() - 4);
    }
}
