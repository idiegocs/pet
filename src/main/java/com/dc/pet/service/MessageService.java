package com.dc.pet.service;

import com.dc.pet.dto.MessageAcceptedResponse;
import com.dc.pet.dto.MessageRequest;
import com.dc.pet.messaging.MessagePublisher;
import com.dc.pet.messaging.OutboundMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Envío de mensajes. Sin {@code @Transactional}: no toca la base de datos y
 * la publicación no puede formar parte de una transacción.
 */
@Service
@RequiredArgsConstructor
public class MessageService {

    private final MessagePublisher messagePublisher;

    /**
     * Asigna un identificador nuevo al mensaje y lo publica.
     *
     * @throws com.dc.pet.messaging.MessagePublishException si no se ha podido publicar
     */
    public MessageAcceptedResponse send(MessageRequest request) {
        String id = UUID.randomUUID().toString();
        messagePublisher.publish(new OutboundMessage(id, request.description(), request.detail()));
        return new MessageAcceptedResponse(id);
    }
}
