package com.ecommerce.paiement.exception;

/** Violation d'une règle métier (ex. transition de statut interdite). */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
