package com.whistlestop.exception;

import java.util.stream.Collectors;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.whistlestop.dto.ApiErrorResponse;
import com.whistlestop.dto.PutErrorResponse;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<?> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String message = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .collect(Collectors.joining("; "));

        if (message == null || message.isBlank()) {
            message = "Invalid request payload";
        }

        if ("PUT".equalsIgnoreCase(request.getMethod())) {
            return ResponseEntity.badRequest().body(new PutErrorResponse(400, message));
        }

        return ResponseEntity.badRequest().body(new ApiErrorResponse(400, "Bad Request", message));
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<?> handleBindException(BindException ex, HttpServletRequest request) {
        String message = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .collect(Collectors.joining("; "));

        if (message == null || message.isBlank()) {
            message = "Invalid request parameters";
        }

        if ("PUT".equalsIgnoreCase(request.getMethod())) {
            return ResponseEntity.badRequest().body(new PutErrorResponse(400, message));
        }

        return ResponseEntity.badRequest().body(new ApiErrorResponse(400, "Bad Request", message));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<?> handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String message = "Invalid value for field: " + ex.getName();
        if ("PUT".equalsIgnoreCase(request.getMethod())) {
            return ResponseEntity.badRequest().body(new PutErrorResponse(400, message));
        }

        return ResponseEntity.badRequest().body(new ApiErrorResponse(400, "Bad Request", message));
    }

    @ExceptionHandler(MenuItemNotFoundException.class)
    public ResponseEntity<?> handleMenuItemNotFound(MenuItemNotFoundException ex, HttpServletRequest request) {
        if ("PUT".equalsIgnoreCase(request.getMethod())) {
            return ResponseEntity.status(404).body(PutErrorResponse.notFound(ex.getMessage()));
        }
        return ResponseEntity.status(404).body(new ApiErrorResponse(404, "Not Found", ex.getMessage()));
    }

    @ExceptionHandler(MenuItemSizePriceNotFoundException.class)
    public ResponseEntity<?> handleMenuItemSizePriceNotFound(MenuItemSizePriceNotFoundException ex, HttpServletRequest request) {
        if ("PUT".equalsIgnoreCase(request.getMethod())) {
            return ResponseEntity.status(404).body(PutErrorResponse.notFound(ex.getMessage()));
        }
        return ResponseEntity.status(404).body(new ApiErrorResponse(404, "Not Found", ex.getMessage()));
    }

    @ExceptionHandler(MenuItemsNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleMenuItemsNotFound(MenuItemsNotFoundException ex) {
        return ResponseEntity.status(404).body(new ApiErrorResponse(404, "Not Found", ex.getMessage()));
    }

    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleOrderNotFound(OrderNotFoundException ex) {
        return ResponseEntity.status(404).body(new ApiErrorResponse(404, "Not Found", ex.getMessage()));
    }

    @ExceptionHandler(InvalidOrderStatusException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidOrderStatus(InvalidOrderStatusException ex) {
        // 409: the request is well formed but conflicts with the order's current status.
        return ResponseEntity.status(409).body(new ApiErrorResponse(409, "Conflict", ex.getMessage()));
    }

    @ExceptionHandler(MenuItemUnavailableException.class)
    public ResponseEntity<ApiErrorResponse> handleMenuItemUnavailable(MenuItemUnavailableException ex) {
        return ResponseEntity.status(409).body(new ApiErrorResponse(409, "Conflict", ex.getMessage()));
    }

    @ExceptionHandler(InvalidOrderRequestException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidOrderRequest(InvalidOrderRequestException ex) {
        return ResponseEntity.badRequest().body(new ApiErrorResponse(400, "Bad Request", ex.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex) {
        // Malformed JSON, or a value of the wrong type such as an unknown status or a time like "25:00".
        return ResponseEntity.badRequest().body(new ApiErrorResponse(400, "Bad Request",
                "The request body could not be read. Check the JSON and the value types."));
    }

    @ExceptionHandler(NoFieldsProvidedException.class)
    public ResponseEntity<?> handleNoFieldsProvided(NoFieldsProvidedException ex, HttpServletRequest request) {
        if ("PUT".equalsIgnoreCase(request.getMethod())) {
            return ResponseEntity.badRequest().body(new PutErrorResponse(400, ex.getMessage()));
        }
        return ResponseEntity.badRequest().body(new ApiErrorResponse(400, "Bad Request", ex.getMessage()));
    }
}

