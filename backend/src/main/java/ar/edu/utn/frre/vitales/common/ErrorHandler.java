package ar.edu.utn.frre.vitales.common;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Turns exceptions into RFC 9457 problem details whose {@code detail} is a readable message. */
@RestControllerAdvice
public class ErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandler.class);

    /** The names the forms use for each field of a request. */
    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("address", "domicilio"), Map.entry("birthDate", "fecha de nacimiento"),
            Map.entry("bloodType", "grupo sanguíneo"), Map.entry("body", "mensaje"), Map.entry("capacity", "cupo"),
            Map.entry("code", "código"), Map.entry("contact", "contacto"),
            Map.entry("currentPassword", "contraseña actual"), Map.entry("dailyCalories", "calorías diarias"),
            Map.entry("day", "día"), Map.entry("description", "descripción"), Map.entry("details", "detalle"),
            Map.entry("diastolic", "presión mínima"), Map.entry("dietId", "tipo de alimentación"),
            Map.entry("dietObjective", "objetivo de la alimentación"), Map.entry("dishes", "platos"),
            Map.entry("dni", "DNI"), Map.entry("documents", "documentación"), Map.entry("dose", "dosis"),
            Map.entry("email", "email"), Map.entry("emergencyContact", "contacto de emergencia"),
            Map.entry("emergencyPhone", "teléfono de emergencia"), Map.entry("firstName", "nombre"),
            Map.entry("fullName", "nombre y apellido"), Map.entry("heartRate", "pulso"),
            Map.entry("itemId", "artículo"), Map.entry("kind", "tipo"), Map.entry("lastName", "apellido"),
            Map.entry("lines", "artículos"), Map.entry("meal", "comida"), Map.entry("method", "medio de pago"),
            Map.entry("minQuantity", "mínimo"), Map.entry("mobility", "movilidad"),
            Map.entry("monthlyFee", "cuota mensual"), Map.entry("name", "nombre"),
            Map.entry("newPassword", "nueva contraseña"), Map.entry("note", "nota"), Map.entry("notes", "notas"),
            Map.entry("objective", "objetivo"), Map.entry("password", "contraseña"), Map.entry("phone", "teléfono"),
            Map.entry("place", "lugar"), Map.entry("priority", "prioridad"), Map.entry("quantity", "cantidad"),
            Map.entry("reason", "motivo"), Map.entry("residentId", "residente"),
            Map.entry("restrictions", "restricciones"), Map.entry("role", "rol"), Map.entry("roomId", "habitación"),
            Map.entry("schedule", "horario"), Map.entry("specialty", "especialidad"),
            Map.entry("startsAt", "fecha y hora"), Map.entry("status", "estado"),
            Map.entry("supplierId", "proveedor"), Map.entry("systolic", "presión máxima"),
            Map.entry("temperature", "temperatura"), Map.entry("title", "nombre"), Map.entry("unit", "unidad"),
            Map.entry("unitPrice", "precio"), Map.entry("username", "usuario"));

    @ExceptionHandler(ApiException.class)
    ProblemDetail api(ApiException e) {
        return ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream().findFirst()
                .map(f -> "Revisá el campo " + label(f) + ": " + f.getDefaultMessage())
                .orElse("Los datos enviados no son válidos");
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, detail);
    }

    private static String label(FieldError error) {
        String path = error.getField(); // clinical.medications[0].dose
        String name = path.substring(path.lastIndexOf('.') + 1);
        return LABELS.getOrDefault(name, name);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    ProblemDetail unreadable(Exception e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "El pedido tiene datos que no se entienden");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ProblemDetail notFound(NoResourceFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Esa dirección no existe");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail denied(AccessDeniedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Tu rol no tiene permiso para esta acción");
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    ProblemDetail busy(PessimisticLockingFailureException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Otra persona estaba cambiando estos datos al mismo tiempo. Volvé a intentar.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integrity(DataIntegrityViolationException e) {
        if (e instanceof DuplicateKeyException || String.valueOf(e.getMessage()).contains("duplicate key")) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Ya hay un registro con esos datos");
        }
        log.warn("Rejected by the database", e);
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT,
                "Hay un dato demasiado largo o que no corresponde");
    }

    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    ProblemDetail databaseDown(Exception e) {
        log.error("The database does not answer: {}", e.getMessage());
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "La base de datos no responde. Probá de nuevo en un momento.");
    }
}
