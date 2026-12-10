package com.dc.pet.messaging;

/**
 * El mensaje no se ha podido publicar. El mensaje de la excepción es para el
 * log; no debe mostrarse al cliente porque puede incluir detalles del broker.
 */
public class MessagePublishException extends RuntimeException {

    public MessagePublishException(String message) {
        super(message);
    }

    public MessagePublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
