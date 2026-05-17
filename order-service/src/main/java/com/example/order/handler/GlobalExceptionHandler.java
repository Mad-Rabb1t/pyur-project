package com.example.order.handler;

import com.example.order.exception.BadRequestException;
import com.example.order.exception.CatalogUnavailableException;
import com.example.order.exception.IdempotencyConflictException;
import com.example.order.exception.InvalidStateTransitionException;
import com.example.order.exception.OrderNotEditableException;
import com.example.order.exception.OrderNotFoundException;
import com.example.order.exception.ProductOfferingNotFoundException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

import static org.springframework.core.Ordered.HIGHEST_PRECEDENCE;

@Order(HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(OrderNotFoundException.class)
    public ProblemDetail handle(OrderNotFoundException ex) {
        log.warn("Order request failed: {}", ex.getMessage());
        return problem(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(ProductOfferingNotFoundException.class)
    public ProblemDetail handle(ProductOfferingNotFoundException ex) {
        log.warn("Order request failed: {}", ex.getMessage());
        return problem(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler({
            InvalidStateTransitionException.class,
            OrderNotEditableException.class,
            IdempotencyConflictException.class
    })
    public ProblemDetail handleConflict(RuntimeException ex) {
        log.warn("Order request conflict: {}", ex.getMessage());
        return problem(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(CatalogUnavailableException.class)
    public ProblemDetail handle(CatalogUnavailableException ex) {
        log.error("Order request failed because catalog is unavailable", ex);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }

    @ExceptionHandler(BadRequestException.class)
    public ProblemDetail handle(BadRequestException ex) {
        log.warn("Bad order request: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handle(HttpMessageNotReadableException ex) {
        log.warn("Malformed order request body: {}", ex.getMessage());
        return problem(HttpStatus.BAD_REQUEST, "Malformed request body");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handle(MethodArgumentNotValidException ex) {
        log.warn("Order request validation failed violationCount={}", ex.getBindingResult().getFieldErrorCount());
        ProblemDetail detail = problem(HttpStatus.BAD_REQUEST, "Request validation failed");
        List<Violation> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new Violation(error.getField(), error.getDefaultMessage()))
                .toList();
        detail.setProperty("violations", violations);
        return detail;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handle(ConstraintViolationException ex) {
        log.warn("Order request parameter validation failed violationCount={}", ex.getConstraintViolations().size());
        ProblemDetail detail = problem(HttpStatus.BAD_REQUEST, "Request validation failed");
        List<Violation> violations = ex.getConstraintViolations().stream()
                .map(violation -> new Violation(fieldName(violation.getPropertyPath().toString()), violation.getMessage()))
                .toList();
        detail.setProperty("violations", violations);
        return detail;
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unexpected order service error", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error");
    }

    private ProblemDetail problem(HttpStatus status, String message) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setTitle(status.getReasonPhrase());
        return detail;
    }

    public record Violation(String field, String message) {
    }

    private String fieldName(String propertyPath) {
        int dot = propertyPath.lastIndexOf('.');
        return dot >= 0 ? propertyPath.substring(dot + 1) : propertyPath;
    }
}
