package com.ecommerce.commande.controller;

import com.ecommerce.commande.dto.request.CommandeRequest;
import com.ecommerce.commande.dto.request.StatutCommandeRequest;
import com.ecommerce.commande.dto.response.CommandeResponse;
import com.ecommerce.commande.service.CommandeService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * Ressource REST {@code /api/commandes}.
 * <pre>
 * GET    /api/commandes?clientUsername=…   collection (filtre optionnel)
 * POST   /api/commandes                    création
 * GET    /api/commandes/{id}               lecture
 * PATCH  /api/commandes/{id}               modification partielle (statut)
 * </pre>
 */
@RestController
@RequestMapping("/api/commandes")
public class CommandeController {

    private static final String STATUT = "T(com.ecommerce.commande.entity.enums.StatutCommande)";

    private final CommandeService commandeService;

    public CommandeController(CommandeService commandeService) {
        this.commandeService = commandeService;
    }

    /**
     * Collection des commandes. L'admin peut tout lister ;
     * un client doit filtrer sur lui-même ({@code ?clientUsername=<son identifiant>}).
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or (hasRole('CLIENT') and #clientUsername == authentication.name)")
    public List<CommandeResponse> rechercher(@RequestParam(required = false) String clientUsername) {
        return commandeService.rechercher(clientUsername);
    }

    /** Le client crée une commande à son nom. */
    @PostMapping
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<CommandeResponse> creer(@Valid @RequestBody CommandeRequest request,
                                                  Authentication authentication) {
        CommandeResponse commande = commandeService.creer(request, authentication.getName());
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}").buildAndExpand(commande.id()).toUri();
        return ResponseEntity.created(location).body(commande);
    }

    /** Détail : l'admin et le micro-service paiement voient tout, le client uniquement ses commandes. */
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SERVICE') or "
            + "(hasRole('CLIENT') and @commandeSecurity.estProprietaire(#id, authentication))")
    public CommandeResponse trouver(@PathVariable Long id) {
        return commandeService.trouverParId(id);
    }

    /**
     * Modification du statut :
     * <ul>
     *     <li>{@code PAYEE} : uniquement par le micro-service paiement (rôle SERVICE) ;</li>
     *     <li>{@code ANNULEE} : uniquement par le client propriétaire de la commande.</li>
     * </ul>
     */
    @PatchMapping("/{id}")
    @PreAuthorize("(hasRole('SERVICE') and #request.statut() == " + STATUT + ".PAYEE) or "
            + "(hasRole('CLIENT') and #request.statut() == " + STATUT + ".ANNULEE "
            + "and @commandeSecurity.estProprietaire(#id, authentication))")
    public CommandeResponse modifierStatut(@PathVariable Long id, @Valid @RequestBody StatutCommandeRequest request) {
        return commandeService.modifierStatut(id, request.statut());
    }
}
