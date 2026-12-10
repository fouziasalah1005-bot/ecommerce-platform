package com.ecommerce.commande.security;

import com.ecommerce.commande.repository.CommandeRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Règles d'appartenance utilisées dans les expressions {@code @PreAuthorize}
 * (ex. {@code @commandeSecurity.estProprietaire(#id, authentication)}).
 */
@Component("commandeSecurity")
public class CommandeSecurity {

    private final CommandeRepository commandeRepository;

    public CommandeSecurity(CommandeRepository commandeRepository) {
        this.commandeRepository = commandeRepository;
    }

    /**
     * Vrai si l'utilisateur authentifié est le propriétaire de la commande.
     * Une commande inexistante n'est pas refusée ici : le service renverra alors un 404 explicite.
     */
    public boolean estProprietaire(Long commandeId, Authentication authentication) {
        return commandeRepository.findClientUsernameById(commandeId)
                .map(proprietaire -> proprietaire.equals(authentication.getName()))
                .orElse(true);
    }
}
