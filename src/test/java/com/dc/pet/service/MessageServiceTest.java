package com.dc.pet.service;

import com.dc.pet.dto.MessageAcceptedResponse;
import com.dc.pet.dto.MessageRequest;
import com.dc.pet.messaging.MessagePublishException;
import com.dc.pet.messaging.MessagePublisher;
import com.dc.pet.messaging.OutboundMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MessageServiceTest {

    private static final JsonNode DETAIL = JsonMapper.builder().build().readTree("{\"mascota\":\"Toby\"}");

    @Mock
    private MessagePublisher messagePublisher;

    @InjectMocks
    private MessageService messageService;

    @Test
    void publicaElMensajeConUnIdNuevoYDevuelveEseId() {
        MessageAcceptedResponse response = messageService.send(new MessageRequest("Vacuna pendiente", DETAIL));

        ArgumentCaptor<OutboundMessage> published = ArgumentCaptor.forClass(OutboundMessage.class);
        verify(messagePublisher).publish(published.capture());
        OutboundMessage message = published.getValue();
        assertThat(message.id()).isEqualTo(response.id());
        assertThat(UUID.fromString(message.id())).hasToString(message.id());
        assertThat(message.description()).isEqualTo("Vacuna pendiente");
        assertThat(message.detail()).isEqualTo(DETAIL);
    }

    @Test
    void cadaEnvioTieneUnIdDistinto() {
        MessageRequest request = new MessageRequest("hola", DETAIL);

        String first = messageService.send(request).id();
        String second = messageService.send(request).id();

        assertThat(first).isNotEqualTo(second);
        verify(messagePublisher, times(2)).publish(any());
    }

    @Test
    void siNoSePuedePublicarPropagaLaExcepcion() {
        willThrow(new MessagePublishException("broker caído")).given(messagePublisher).publish(any());

        assertThatThrownBy(() -> messageService.send(new MessageRequest("hola", DETAIL)))
                .isInstanceOf(MessagePublishException.class);
    }
}
