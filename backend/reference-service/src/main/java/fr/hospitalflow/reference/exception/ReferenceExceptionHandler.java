package fr.hospitalflow.reference.exception;

import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ReferenceExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReferenceExceptionHandler.class);

    @ExceptionHandler(ReferenceResourceNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(ReferenceResourceNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "reference_not_found", exception.getMessage());
    }

    @ExceptionHandler({
            ReferenceVersionConflictException.class,
            ActiveDataSourceConflictException.class,
            OptimisticLockingFailureException.class
    })
    public ResponseEntity<ProblemDetail> handleConflict(RuntimeException exception) {
        String code = exception instanceof ActiveDataSourceConflictException
                ? "active_source_conflict"
                : "version_conflict";
        return problem(HttpStatus.CONFLICT, code, exception.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(DataIntegrityViolationException exception) {
        LOGGER.warn("Reference change rejected by a database constraint", exception);
        return problem(
                HttpStatus.CONFLICT,
                "reference_constraint_violation",
                "The requested change conflicts with a reference data constraint.");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleInvalidRequest(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        ProblemDetail problem = baseProblem(
                HttpStatus.BAD_REQUEST,
                "invalid_request",
                "One or more request fields are invalid.");
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException exception) {
        return problem(HttpStatus.BAD_REQUEST, "invalid_request", "The request contains invalid values.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadableRequest(HttpMessageNotReadableException exception) {
        return problem(HttpStatus.BAD_REQUEST, "invalid_request", "The request body is malformed.");
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String detail) {
        return ResponseEntity.status(status).body(baseProblem(status, code, detail));
    }

    private ProblemDetail baseProblem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        problem.setProperty("code", code);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
