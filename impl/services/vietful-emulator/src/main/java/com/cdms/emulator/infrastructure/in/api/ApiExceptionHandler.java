package com.cdms.emulator.infrastructure.in.api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.cdms.emulator.infrastructure.in.api.dto.ErrorDto;

@RestControllerAdvice
public class ApiExceptionHandler {

  @ExceptionHandler({
    HandlerMethodValidationException.class,
    MethodArgumentNotValidException.class,
    MethodArgumentTypeMismatchException.class
  })
  public ResponseEntity<ErrorDto> badRequest(Exception e) {
    return ResponseEntity.badRequest().body(new ErrorDto("INVALID_PARAMETER", e.getMessage()));
  }
}
