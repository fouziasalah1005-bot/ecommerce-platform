package com.ecommerce.paiement.mapper;

import com.ecommerce.paiement.dto.response.PaiementResponse;
import com.ecommerce.paiement.entity.Paiement;
import org.springframework.stereotype.Component;

@Component
public class PaiementMapper {

    public PaiementResponse toResponse(Paiement paiement) {
        return new PaiementResponse(
                paiement.getId(),
                paiement.getCommandeId(),
                paiement.getClientUsername(),
                paiement.getMontant(),
                paiement.getMoyen(),
                paiement.getStatut(),
                paiement.getCarteMasquee(),
                paiement.getReferenceTransaction(),
                paiement.getMotifRefus(),
                paiement.getDatePaiement());
    }
}
