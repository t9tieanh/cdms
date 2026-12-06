package com.cdms.service.infrastructure.config;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cdms.poll")
public record PollProperties(
    boolean enabled,
    URI baseUrl,
    int pageSize,
    int maxPages,
    Duration connectTimeout,
    Duration readTimeout,
    Retry retry,
    CircuitBreaker circuitBreaker) {

  public record Retry(
      int maxAttempts, Duration initialBackoff, double multiplier, Duration maxBackoff) {}

  public record CircuitBreaker(
      int failureRateThreshold, int slidingWindowSize, Duration openDuration) {}
}
