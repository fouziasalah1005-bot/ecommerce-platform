package com.ecommerce.commande.service.impl;

import com.ecommerce.commande.dto.request.CommandeRequest;
import com.ecommerce.commande.dto.response.CommandeResponse;
import com.ecommerce.commande.entity.Commande;
import com.ecommerce.commande.entity.enums.StatutCommande;
import com.ecommerce.commande.exception.ResourceNotFoundException;
import com.ecommerce.commande.mapper.CommandeMapper;
import com.ecommerce.commande.repository.CommandeRepository;
import com.ecommerce.commande.service.CommandeService;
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
public class CommandeServiceImpl implements CommandeService {

    private static final Logger log = LoggerFactory.getLogger(CommandeServiceImpl.class);

    private final CommandeRepository commandeRepository;
    private final CommandeMapper commandeMapper;
    private final MeterRegistry meterRegistry;
    private final Counter commandesCreees;
    private final DistributionSummary montantCommandes;

    public CommandeServiceImpl(CommandeRepository commandeRepository, CommandeMapper commandeMapper,
                               MeterRegistry meterRegistry) {
        this.commandeRepository = commandeRepository;
        this.commandeMapper = commandeMapper;
        this.meterRegistry = meterRegistry;
        // Métriques métier, exposées sur /actuator/prometheus et affichées dans Grafana
        this.commandesCreees = Counter.builder("ecommerce.commandes.creees")
                .description("Nombre de commandes créées")
                .register(meterRegistry);
        this.montantCommandes = DistributionSummary.builder("ecommerce.commandes.montant")
                .description("Montant des commandes créées")
                .baseUnit("euros")
                .register(meterRegistry);
        for (StatutCommande statut : StatutCommande.values()) {
            compteurStatut(statut);
        }
    }

    @Override
    @Transactional
    public CommandeResponse creer(CommandeRequest request, String clientUsername) {
        Commande commande = commandeRepository.save(commandeMapper.toEntity(request, clientUsername));
        log.info("Commande {} créée par {} ({} €)", commande.getId(), clientUsername, commande.getMontantTotal());
        commandesCreees.increment();
        montantCommandes.record(commande.getMontantTotal().doubleValue());
        return commandeMapper.toResponse(commande);
    }

    @Override
    public List<CommandeResponse> rechercher(String clientUsername) {
        return commandeRepository.rechercher(clientUsername).stream()
                .map(commandeMapper::toResponse)
                .toList();
    }

    @Override
    public CommandeResponse trouverParId(Long id) {
        return commandeMapper.toResponse(chargerCommande(id));
    }

    @Override
    @Transactional
    public CommandeResponse modifierStatut(Long id, StatutCommande statut) {
        Commande commande = chargerCommande(id);
        commande.changerStatut(statut);
        log.info("Commande {} passée au statut {}", id, statut);
        compteurStatut(statut).increment();
        return commandeMapper.toResponse(commande);
    }

    private Counter compteurStatut(StatutCommande statut) {
        return Counter.builder("ecommerce.commandes.statut")
                .description("Changements de statut des commandes")
                .tag("statut", statut.name())
                .register(meterRegistry);
    }

    private Commande chargerCommande(Long id) {
        return commandeRepository.findWithLignesById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Commande", id));
    }
}
