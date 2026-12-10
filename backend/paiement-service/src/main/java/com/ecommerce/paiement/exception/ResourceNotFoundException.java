package com.ecommerce.paiement.exception;

public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String ressource, Object id) {
        super("%s %s introuvable".formatted(ressource, id));
    }
}
