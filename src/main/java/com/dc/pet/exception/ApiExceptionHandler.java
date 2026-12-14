package com.dc.pet.exception;

import com.dc.pet.messaging.MessagePublishException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import tools.jackson.databind.exc.MismatchedInputException;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Traduce las excepciones de la API a respuestas Problem Details (RFC 9457).
 * <p>
 * Al extender {@link ResponseEntityExceptionHandler}, los errores propios de
 * Spring MVC (JSON mal formado, método no permitido, ruta inexistente...)
 * también salen como ProblemDetail.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    /** Un campo inválido dentro de la propiedad {@code errors}. */
    public record FieldError(String field, String message) {
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(InvalidReferenceException.class)
    ProblemDetail handleInvalidReference(InvalidReferenceException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    /**
     * El broker de mensajería no está disponible o no ha confirmado el mensaje.
     * La causa va al log; al cliente solo se le dice que reintente, sin detalles del broker.
     */
    @ExceptionHandler(MessagePublishException.class)
    ProblemDetail handleMessagePublish(MessagePublishException ex) {
        // La causa ya está en el WARN del publicador y en la primera línea de la traza
        logger.warn("No se ha podido publicar un mensaje", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "No se ha podido enviar el mensaje; inténtelo más tarde");
    }

    /**
     * La base de datos no está disponible: no se ha podido abrir la conexión o la
     * transacción, o se ha perdido a mitad de la operación. La causa va al log;
     * al cliente solo se le dice que reintente, sin detalles de la base de datos.
     */
    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    ProblemDetail handleDatabaseUnavailable(Exception ex) {
        logger.warn("La base de datos no está disponible", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "El servicio no está disponible temporalmente; inténtelo más tarde");
    }

    /** Red de seguridad: una restricción de MySQL que el servicio no anticipó (p. ej. una carrera). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        logger.warn("Violación de integridad no anticipada", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "La operación entra en conflicto con datos existentes");
    }

    /** {@code ?sort=campo} con un campo que no existe en la entidad. */
    @ExceptionHandler(PropertyReferenceException.class)
    ProblemDetail handleInvalidSort(PropertyReferenceException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "No se puede ordenar por '%s': el campo no existe".formatted(ex.getPropertyName()));
    }

    /** Cualquier error no previsto: 500 en formato ProblemDetail, sin exponer detalles internos. */
    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex) {
        logger.error("Error no controlado", ex);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Se ha producido un error interno");
    }

    /** Errores de las anotaciones de validación de los DTO: añade {@code errors} con un elemento por campo. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

        List<FieldError> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> new FieldError(e.getField(), e.getDefaultMessage()))
                .toList();

        ProblemDetail problem = ex.getBody();
        problem.setDetail("La petición contiene datos inválidos");
        problem.setProperty("errors", errors);
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /**
     * Cuerpo ilegible. Si es JSON válido pero un valor no encaja con su tipo
     * (p. ej. {@code "size":"HUGE"} o texto en un campo numérico), se indica
     * el campo en {@code errors}; si el JSON está mal formado, solo el detalle.
     */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "El cuerpo de la petición no es válido");
        if (ex.getCause() instanceof MismatchedInputException mismatch && !mismatch.getPath().isEmpty()) {
            String field = mismatch.getPath().stream()
                    .map(ref -> ref.getPropertyName() != null ? ref.getPropertyName() : "[" + ref.getIndex() + "]")
                    .collect(Collectors.joining("."));
            problem.setDetail("La petición contiene datos inválidos");
            problem.setProperty("errors", List.of(new FieldError(field, invalidValueMessage(mismatch))));
        }
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    private static String invalidValueMessage(MismatchedInputException ex) {
        Class<?> target = ex.getTargetType();
        if (target != null && target.isEnum()) {
            return "valor no válido; valores permitidos: " + Arrays.toString(target.getEnumConstants());
        }
        return "valor no válido para este campo";
    }
}
