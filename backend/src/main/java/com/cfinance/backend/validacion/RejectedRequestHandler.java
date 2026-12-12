package com.cfinance.backend.validacion;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class RejectedRequestHandler {

    @ExceptionHandler(RequestRejectedException.class)
    ResponseEntity<ApiErrors> handle(RequestRejectedException e) {
        return ResponseEntity.status(e.status()).body(new ApiErrors(e.issues()));
    }
}
