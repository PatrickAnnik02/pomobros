package dev.pomobros.room.infrastructure.web;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 *
 * <p>Every error carries a code, also the ones Spring MVC produces: an unsupported method or media type, or a route
 * that does not exist, is {@link ErrorCode#BAD_REQUEST} with its own status; an unexpected failure is
 * {@link ErrorCode#INTERNAL_ERROR} without details.
 */
@RestControllerAdvice
public class ProblemDetailsAdvice extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemDetailsAdvice.class);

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
                    FORBIDDEN_DESTINATION,
                    BAD_REQUEST,
                    INTERNAL_ERROR -> {
                log.error("Domain error {} is not an error of the HTTP API", e.code(), e);
                yield internalError();
            }
        };
    }

    /** Anything else is a bug: the client gets a bare 500, the log gets the details. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e) {
        log.error("Unexpected error in the HTTP API", e);
        return internalError();
    }

    /**
     * The errors Spring MVC answers itself (405, 406, 415, 404 for an unknown route...) get a code too. Spring builds
     * their body inside {@code super}, so the code is added to the response it returns.
     */
    @Override
    protected @Nullable ResponseEntity<Object> handleExceptionInternal(
            Exception e, @Nullable Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(e, body, headers, status, request);
        if (response != null
                && response.getBody() instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey("code"))) {
            ErrorCode code = status.is4xxClientError() ? ErrorCode.BAD_REQUEST : ErrorCode.INTERNAL_ERROR;
            problem.setType(typeOf(code));
            problem.setProperty("code", code.name());
            if (code == ErrorCode.INTERNAL_ERROR) {
                log.error("Spring MVC failed to handle a request", e);
                problem.setDetail(null);
            }
        }
        return response;
    }

    private static ResponseEntity<ProblemDetail> internalError() {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, "Internal Server Error", null);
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
        problem.setType(typeOf(code));
        problem.setTitle(title);
        problem.setDetail(detail);
        problem.setProperty("code", code.name());
        return ResponseEntity.status(status).body(problem);
    }

    private static URI typeOf(ErrorCode code) {
        return URI.create(TYPE_BASE + code.name().toLowerCase(Locale.ROOT).replace('_', '-'));
    }

    private static Map<String, String> fieldError(String field, ErrorCode code, String detail) {
        return Map.of("field", field, "code", code.name(), "detail", detail);
    }

    private static String requestPath(String domainField) {
        return SETTINGS_FIELDS.contains(domainField) ? "settings." + domainField : domainField;
    }
}
