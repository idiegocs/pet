package com.dc.pet.exception;

import com.dc.pet.logging.RequestIds;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Añade a todo error Problem Details la propiedad {@code requestId}, el mismo
 * valor que la cabecera {@code X-Request-Id}, para que el cliente pueda citarlo.
 * <p>
 * Actúa sobre el cuerpo ya construido, así que cubre tanto los handlers de
 * {@link ApiExceptionHandler} como los errores propios de Spring MVC (405,
 * ruta inexistente, JSON mal formado...) sin tocar cada uno.
 */
@RestControllerAdvice
public class ProblemDetailRequestIdAdvice implements ResponseBodyAdvice<Object> {

    static final String PROPERTY = "requestId";

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body instanceof ProblemDetail problem) {
            RequestIds.current().ifPresent(requestId -> problem.setProperty(PROPERTY, requestId));
        }
        return body;
    }
}
