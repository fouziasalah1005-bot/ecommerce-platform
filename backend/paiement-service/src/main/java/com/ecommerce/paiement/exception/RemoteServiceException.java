package com.ecommerce.paiement.exception;

/** Un micro-service appelé n'a pas répondu correctement. */
public class RemoteServiceException extends RuntimeException {

    public RemoteServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
