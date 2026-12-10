package com.ecommerce.paiement.controller;

import com.ecommerce.paiement.dto.request.PaiementRequest;
import com.ecommerce.paiement.dto.response.PaiementResponse;
import com.ecommerce.paiement.service.PaiementService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * Ressource REST {@code /api/paiements}.
 * <pre>
 * GET   /api/paiements?clientUsername=…&amp;commandeId=…   collection (filtres optionnels)
 * POST  /api/paiements                                   création (paiement d'une commande)
 * GET   /api/paiements/{id}                              lecture
 * </pre>
 */
@RestController
@RequestMapping("/api/paiements")
public class PaiementController {

    private final PaiementService paiementService;

    public PaiementController(PaiementService paiementService) {
        this.paiementService = paiementService;
    }

    /**
     * Collection des paiements. L'admin peut tout lister ;
     * un client doit filtrer sur lui-même ({@code ?clientUsername=<son identifiant>}).
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or (hasRole('CLIENT') and #clientUsername == authentication.name)")
    public List<PaiementResponse> rechercher(@RequestParam(required = false) String clientUsername,
                                             @RequestParam(required = false) Long commandeId) {
        return paiementService.rechercher(clientUsername, commandeId);
    }

    /** Le client paie une de ses commandes (l'appartenance est contrôlée par commande-service). */
    @PostMapping
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<PaiementResponse> payer(@Valid @RequestBody PaiementRequest request) {
        PaiementResponse paiement = paiementService.payer(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}").buildAndExpand(paiement.id()).toUri();
        return ResponseEntity.created(location).body(paiement);
    }

    /** Détail : l'admin voit tout, le client uniquement ses paiements (contrôle sur l'objet renvoyé). */
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CLIENT', 'ADMIN')")
    @PostAuthorize("hasRole('ADMIN') or returnObject.clientUsername() == authentication.name")
    public PaiementResponse trouver(@PathVariable Long id) {
        return paiementService.trouverParId(id);
    }
}
