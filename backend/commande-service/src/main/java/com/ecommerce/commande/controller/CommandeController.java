package com.ecommerce.commande.controller;

import com.ecommerce.commande.dto.request.CommandeRequest;
import com.ecommerce.commande.dto.request.StatutCommandeRequest;
import com.ecommerce.commande.dto.response.CommandeResponse;
import com.ecommerce.commande.service.CommandeService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

// ÉTAPE 7 — Dernier contrôle avant le code métier : l'AUTORISATION.
// Quand une méthode est appelée, l'utilisateur est déjà connu (GatewayAuthenticationFilter).
// Chaque @PreAuthorize est évalué AVANT la méthode : s'il est faux, Spring répond 403 et la méthode ne s'exécute pas.
// Dans ces expressions :
//   - hasRole('X')        : l'utilisateur a-t-il le rôle X ? (rôles venus de X_ROLE_ID) ;
//   - authentication.name : son sub (venu de X_USER_ID) ;
//   - #nom                : la valeur du paramètre de la méthode qui porte ce nom.
@RestController
@RequestMapping("/api/commandes")
public class CommandeController {

    private static final String STATUT = "T(com.ecommerce.commande.entity.enums.StatutCommande)";

    private final CommandeService commandeService;
    // Métrique : nombre de fois où la liste des commandes a été consultée (GET /api/commandes).
    // Exposée par /actuator/prometheus sous le nom number_of_time_command_list_total, lue par Prometheus.
    private final Counter nombreListesCommandes;

    public CommandeController(CommandeService commandeService, MeterRegistry meterRegistry) {
        this.commandeService = commandeService;
        this.nombreListesCommandes = Counter.builder("number.of.time.command.list")
                .description("Nombre de fois où la liste des commandes a été récupérée (GET /api/commandes)")
                .register(meterRegistry);
    }

    // ADMIN : peut tout lister, avec ou sans filtre.
    // CLIENT : doit filtrer sur lui-même. "#clientId == authentication.name" compare le paramètre ?clientId=
    // avec SON sub. Demander les commandes d'un autre client, ou toutes les commandes, donne 403.
    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or (hasRole('CLIENT') and #clientId == authentication.name)")
    public List<CommandeResponse> rechercher(@RequestParam(required = false) String clientId) {
        // Compté seulement si @PreAuthorize a accepté l'appel : une demande refusée (403) n'est pas une liste consultée.
        nombreListesCommandes.increment();
        return commandeService.rechercher(clientId);
    }

    // Le propriétaire est authentication.getName(), donc le sub fourni par Kong, jamais une valeur du corps
    // de la requête : un client ne peut pas créer une commande au nom de quelqu'un d'autre.
    @PostMapping
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<CommandeResponse> creer(@Valid @RequestBody CommandeRequest request,
                                                  Authentication authentication) {
        CommandeResponse commande = commandeService.creer(request, authentication.getName());
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}").buildAndExpand(commande.id()).toUri();
        return ResponseEntity.created(location).body(commande);
    }

    // ADMIN et SERVICE (paiement-service, ÉTAPE 8) voient toutes les commandes ;
    // un CLIENT seulement les siennes (contrôle d'appartenance de CommandeSecurity).
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SERVICE') or "
            + "(hasRole('CLIENT') and @commandeSecurity.estProprietaire(#id, authentication))")
    public CommandeResponse trouver(@PathVariable Long id) {
        return commandeService.trouverParId(id);
    }

    // La règle dépend aussi du statut demandé (#request.statut()) :
    //   - PAYEE   : seulement le rôle SERVICE, c'est-à-dire paiement-service avec son propre jeton (ÉTAPE 8).
    //               Un client ne peut donc pas marquer sa commande payée sans payer ;
    //   - ANNULEE : seulement le client propriétaire de la commande.
    @PatchMapping("/{id}")
    @PreAuthorize("(hasRole('SERVICE') and #request.statut() == " + STATUT + ".PAYEE) or "
            + "(hasRole('CLIENT') and #request.statut() == " + STATUT + ".ANNULEE "
            + "and @commandeSecurity.estProprietaire(#id, authentication))")
    public CommandeResponse modifierStatut(@PathVariable Long id, @Valid @RequestBody StatutCommandeRequest request) {
        return commandeService.modifierStatut(id, request.statut());
    }
}
