package com.dc.pet.logging;

import org.slf4j.MDC;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Identificador de la petición HTTP en curso (requestId).
 * <p>
 * Es el único sitio que conoce la clave del MDC: el filtro la rellena y el
 * resto (errores, mensajería) la leen con {@link #current()}.
 */
public final class RequestIds {

    /** Cabecera con la que el cliente puede enviar su identificador y con la que se devuelve. */
    public static final String HEADER = "X-Request-Id";

    /** Clave del MDC; el patrón de log la muestra con {@code %X{requestId}}. */
    public static final String MDC_KEY = "requestId";

    /**
     * Valores aceptados de la cabecera: cortos y sin espacios ni saltos de línea,
     * para que nadie pueda falsificar líneas del log ni enviar valores enormes.
     */
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._:-]{1,64}");

    private RequestIds() {
    }

    /** El valor de la cabecera si es válido; si no, un UUID nuevo. */
    public static String resolve(String headerValue) {
        return isValid(headerValue) ? headerValue : UUID.randomUUID().toString();
    }

    static boolean isValid(String value) {
        return value != null && VALID.matcher(value).matches();
    }

    /** El requestId de la petición que atiende este hilo, o vacío fuera de una petición. */
    public static Optional<String> current() {
        return Optional.ofNullable(MDC.get(MDC_KEY));
    }
}
