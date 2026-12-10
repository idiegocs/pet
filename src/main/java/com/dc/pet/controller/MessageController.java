package com.dc.pet.controller;

import com.dc.pet.dto.MessageAcceptedResponse;
import com.dc.pet.dto.MessageRequest;
import com.dc.pet.service.MessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * API REST de envío de mensajes a RabbitMQ.
 */
@RestController
@RequestMapping("/api/v1/messages")
@RequiredArgsConstructor
public class MessageController {

    private final MessageService messageService;

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(
            summary = "Enviar un mensaje",
            description = "Publica {id, description, detail} en el exchange configurado y espera la confirmación "
                    + "del broker. El id lo genera la aplicación. Si la confirmación llega tarde se responde 503 "
                    + "aunque el mensaje haya llegado a la cola: un reintento puede duplicarlo, y los consumidores "
                    + "pueden descartar duplicados por el id.")
    @ApiResponse(responseCode = "202", description = "El broker ha confirmado el mensaje",
            content = @Content(mediaType = "application/json",
                    schema = @Schema(implementation = MessageAcceptedResponse.class)))
    @ApiResponse(responseCode = "400", description = "Cuerpo inválido: description o detail incorrectos",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "503", description = "RabbitMQ no está disponible o no ha confirmado el mensaje",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class)))
    public MessageAcceptedResponse send(@Valid @RequestBody MessageRequest request) {
        return messageService.send(request);
    }
}
