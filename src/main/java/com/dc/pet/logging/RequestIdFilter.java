package com.dc.pet.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/**
 * Asigna a cada petición un requestId y escribe una línea de log al terminarla.
 * <p>
 * El requestId se toma de la cabecera {@code X-Request-Id} si es válida o se
 * genera; va al MDC (y por tanto a cada línea de log de la petición) y a la
 * misma cabecera de la respuesta. Va entre los primeros filtros
 * ({@code HIGHEST_PRECEDENCE}) para que todo lo demás ya lo tenga.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = RequestIds.resolve(request.getHeader(RequestIds.HEADER));
        MDC.put(RequestIds.MDC_KEY, requestId);
        // Antes de la cadena: al volver, la respuesta puede estar ya enviada
        response.setHeader(RequestIds.HEADER, requestId);
        long start = System.nanoTime();
        boolean completed = false;
        try {
            chain.doFilter(request, response);
            completed = true;
        } finally {
            try {
                if (!isActuator(request)) {
                    // Una excepción que escapa de la cadena acabará en un 500 del contenedor
                    int status = completed ? response.getStatus() : HttpStatus.INTERNAL_SERVER_ERROR.value();
                    log.info("{} {} -> {} ({} ms)", request.getMethod(), request.getRequestURI(), status,
                            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
                }
            } finally {
                MDC.remove(RequestIds.MDC_KEY);
            }
        }
    }

    /**
     * Las comprobaciones de salud llegan cada pocos segundos: no se registran.
     * Se decide con la ruta ya normalizada por el contenedor (servlet path + path info),
     * no con la URI recibida: {@code /actuator/../api/v1/species} es una petición a la API
     * y debe quedar en el log.
     */
    private static boolean isActuator(HttpServletRequest request) {
        String pathInfo = request.getPathInfo();
        String path = request.getServletPath() + (pathInfo == null ? "" : pathInfo);
        return path.equals("/actuator") || path.startsWith("/actuator/");
    }
}
