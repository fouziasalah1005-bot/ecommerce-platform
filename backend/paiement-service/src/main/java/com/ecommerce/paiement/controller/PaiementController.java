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

// ÉTAPE 7 — Autorisation des paiements, même principe que CommandeController :
// hasRole('X') lit les rôles venus de X_ROLE_ID, authentication.name est le sub venu de X_USER_ID.
@RestController
@RequestMapping("/api/paiements")
public class PaiementController {

    private final PaiementService paiementService;

    public PaiementController(PaiementService paiementService) {
        this.paiementService = paiementService;
    }

    // ADMIN : tout ; CLIENT : uniquement ?clientId=<son propre sub>, sinon 403.
    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or (hasRole('CLIENT') and #clientId == authentication.name)")
    public List<PaiementResponse> rechercher(@RequestParam(required = false) String clientId,
                                             @RequestParam(required = false) Long commandeId) {
        return paiementService.rechercher(clientId, commandeId);
    }

    // Ici on vérifie seulement le rôle CLIENT. Savoir si la commande lui appartient est décidé par commande-service,
    // que paiement-service interroge avec le jeton de l'utilisateur (ÉTAPE 8, voir CommandeClient).
    @PostMapping
    @PreAuthorize("hasRole('CLIENT')")
    public ResponseEntity<PaiementResponse> payer(@Valid @RequestBody PaiementRequest request) {
        PaiementResponse paiement = paiementService.payer(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}").buildAndExpand(paiement.id()).toUri();
        return ResponseEntity.created(location).body(paiement);
    }

    // @PostAuthorize s'évalue APRÈS la méthode, sur l'objet renvoyé (returnObject) : on lit le paiement, puis on
    // vérifie que son clientId est le sub de l'utilisateur. Sinon 403, et l'objet n'est pas renvoyé.
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CLIENT', 'ADMIN')")
    @PostAuthorize("hasRole('ADMIN') or returnObject.clientId() == authentication.name")
    public PaiementResponse trouver(@PathVariable Long id) {
        return paiementService.trouverParId(id);
    }
}
