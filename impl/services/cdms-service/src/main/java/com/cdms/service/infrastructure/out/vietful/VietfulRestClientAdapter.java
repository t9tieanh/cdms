package com.cdms.service.infrastructure.out.vietful;

import java.util.List;
import java.util.function.Supplier;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.cdms.service.application.port.out.VietfulProductPort;
import com.cdms.service.infrastructure.config.PollProperties;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import tools.jackson.databind.JsonNode;

// Retry wraps the circuit breaker: transient errors are retried, an open circuit fails at once.
@Component
public class VietfulRestClientAdapter implements VietfulProductPort {

  private final RestClient vietfulRestClient;
  private final Retry retry;
  private final CircuitBreaker circuitBreaker;

  public VietfulRestClientAdapter(RestClient vietfulRestClient, PollProperties properties) {
    this.vietfulRestClient = vietfulRestClient;
    this.retry = Retry.of("vietful", retryConfig(properties.retry()));
    this.circuitBreaker =
        CircuitBreaker.of("vietful", circuitBreakerConfig(properties.circuitBreaker()));
  }

  @Override
  public List<JsonNode> fetchPage(int pageIndex, int pageSize) {
    Supplier<JsonNode> call = () -> requestPage(pageIndex, pageSize);
    Supplier<JsonNode> guarded =
        Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(circuitBreaker, call));

    JsonNode page = guarded.get();

    if (page == null || !page.isArray()) {
      throw new IllegalStateException("Vietful page %d is not a JSON array".formatted(pageIndex));
    }

    return page.valueStream().toList();
  }

  private JsonNode requestPage(int pageIndex, int pageSize) {
    return vietfulRestClient
        .get()
        .uri(
            uri ->
                uri.path("/api/v1/Products")
                    .queryParam("PageIndex", pageIndex)
                    .queryParam("PageSize", pageSize)
                    .build())
        .retrieve()
        .body(JsonNode.class);
  }

  private RetryConfig retryConfig(PollProperties.Retry settings) {
    return RetryConfig.custom()
        .maxAttempts(settings.maxAttempts())
        .intervalFunction(
            IntervalFunction.ofExponentialBackoff(
                settings.initialBackoff(), settings.multiplier(), settings.maxBackoff()))
        .retryOnException(this::isTransient)
        .build();
  }

  private CircuitBreakerConfig circuitBreakerConfig(PollProperties.CircuitBreaker settings) {
    return CircuitBreakerConfig.custom()
        .failureRateThreshold(settings.failureRateThreshold())
        .slidingWindowSize(settings.slidingWindowSize())
        .minimumNumberOfCalls(settings.slidingWindowSize())
        .waitDurationInOpenState(settings.openDuration())
        .recordException(this::isTransient)
        .build();
  }

  // Timeouts, connection errors, 5xx and 429 may pass on a later call; any other 4xx will not.
  private boolean isTransient(Throwable failure) {
    if (failure instanceof ResourceAccessException || failure instanceof HttpServerErrorException) {
      return true;
    }

    return failure instanceof HttpStatusCodeException statusFailure
        && statusFailure.getStatusCode().isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS);
  }
}
