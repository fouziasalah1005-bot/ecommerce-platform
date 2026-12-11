package com.ecommerce.commande.security;

import com.ecommerce.commande.repository.CommandeRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

// ÉTAPE 7 — Contrôle "cette commande est-elle à toi ?", que le rôle seul ne suffit pas à trancher :
// tous les clients ont le rôle CLIENT, mais chacun ne doit voir que SES commandes.
// Le nom du bean ("commandeSecurity") permet de l'appeler depuis une règle :
//   @PreAuthorize("... @commandeSecurity.estProprietaire(#id, authentication)")
@Component("commandeSecurity")
public class CommandeSecurity {

    private final CommandeRepository commandeRepository;

    public CommandeSecurity(CommandeRepository commandeRepository) {
        this.commandeRepository = commandeRepository;
    }

    // Compare le propriétaire enregistré en base (client_id = le sub du créateur) avec authentication.getName(),
    // c'est-à-dire le X_USER_ID posé par Kong. Les deux sont des sub : ils sont égaux seulement pour le bon client.
    // Commande inexistante : on renvoie true pour laisser le service répondre 404 plutôt qu'un 403 trompeur.
    public boolean estProprietaire(Long commandeId, Authentication authentication) {
        return commandeRepository.findClientIdById(commandeId)
                .map(proprietaire -> proprietaire.equals(authentication.getName()))
                .orElse(true);
    }
}
