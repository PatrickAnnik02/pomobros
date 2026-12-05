package dev.pomobros.room.infrastructure.web;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.databind.DatabindException;

/**
 * Errors of the HTTP API as RFC 9457 Problem Details with a stable {@code code} (SPEC §4.2). Validation errors list the
 * invalid field with its path in the request: the domain names fields as in SPEC §3.2, and this class adds the prefix
 * ({@code focusMs} → {@code settings.focusMs}).
 */
@RestControllerAdvice
public class ProblemDetailsAdvice extends ResponseEntityExceptionHandler {

    static final String TYPE_BASE = "https://pomobros.app/problems/";

    /** Fields of the room settings, which travel inside {@code settings} in the requests. */
    private static final Set<String> SETTINGS_FIELDS = Set.of(
            "planningMs",
            "focusMs",
            "shortBreakMs",
            "longBreakMs",
            "longBreakEvery",
            "targetCycles",
            "strict",
            "externalLink");

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ProblemDetail> domain(DomainException e) {
        return switch (e.code()) {
            case VALIDATION_FAILED, INVALID_EXTERNAL_LINK -> {
                List<Map<String, String>> errors = e.field()
                        .map(field -> List.of(fieldError(requestPath(field), e.code(), e.getMessage())))
                        .orElse(List.of());
                yield validationFailed(errors);
            }
            case NICKNAME_TAKEN -> problem(HttpStatus.CONFLICT, e.code(), "Nickname already in use in this room", null);
            case ROOM_FULL -> problem(HttpStatus.CONFLICT, e.code(), "Room is full", e.getMessage());
            case ROOM_NOT_FOUND -> problem(HttpStatus.NOT_FOUND, e.code(), "Room not found", null);
            case NOT_HOST,
                    INVALID_TRANSITION,
                    NOT_ALLOWED_IN_STRICT_FOCUS,
                    STALE_PHASE,
                    TIMER_MUST_BE_IDLE,
                    INVALID_TOKEN,
                    UNSUPPORTED_PROTOCOL_VERSION,
                    FORBIDDEN_DESTINATION ->
                throw new IllegalStateException("not an error of the HTTP API: " + e.code(), e);
        };
    }

    /** Malformed JSON, a value of the wrong type or an unknown property. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = List.of();
        if (e.getCause() instanceof DatabindException databind
                && !databind.getPath().isEmpty()) {
            String path = databind.getPath().stream()
                    .map(reference -> reference.getPropertyName() != null
                            ? reference.getPropertyName()
                            : String.valueOf(reference.getIndex()))
                    .collect(Collectors.joining("."));
            errors = List.of(fieldError(path, ErrorCode.VALIDATION_FAILED, "invalid or unknown field"));
        }
        return ResponseEntity.badRequest().body(validationFailed(errors).getBody());
    }

    private static ResponseEntity<ProblemDetail> validationFailed(List<Map<String, String>> errors) {
        ResponseEntity<ProblemDetail> response =
                problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Validation failed", null);
        if (!errors.isEmpty()) {
            response.getBody().setProperty("errors", errors);
        }
        return response;
    }

    private static ResponseEntity<ProblemDetail> problem(
            HttpStatus status, ErrorCode code, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setType(
                URI.create(TYPE_BASE + code.name().toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setTitle(title);
        problem.setDetail(detail);
        problem.setProperty("code", code.name());
        return ResponseEntity.status(status).body(problem);
    }

    private static Map<String, String> fieldError(String field, ErrorCode code, String detail) {
        return Map.of("field", field, "code", code.name(), "detail", detail);
    }

    private static String requestPath(String domainField) {
        return SETTINGS_FIELDS.contains(domainField) ? "settings." + domainField : domainField;
    }
}
