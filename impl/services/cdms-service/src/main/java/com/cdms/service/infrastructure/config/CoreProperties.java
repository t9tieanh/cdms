package com.cdms.service.infrastructure.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cdms.core")
public record CoreProperties(
    boolean workerEnabled,
    int workerThreads,
    Duration idleSleep,
    int maxAttempts,
    Duration retryBackoff) {}
