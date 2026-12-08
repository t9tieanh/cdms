package com.cdms.service.infrastructure.in.api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// a client that gets 503 retries later; nothing was committed
@RestControllerAdvice
public class ApiExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler(DataAccessResourceFailureException.class)
  ProblemDetail databaseUnavailable(DataAccessResourceFailureException failure) {
    log.warn("Request rejected, database unavailable: {}", failure.getMessage());

    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Database unavailable");
    problem.setProperty("error", "DATABASE_UNAVAILABLE");

    return problem;
  }
}
