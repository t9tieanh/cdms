package com.cdms.emulator.infrastructure.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

@ConfigurationProperties(prefix = "emulator")
public record EmulatorProperties(
    long seed, int catalogSize, Resource catalogFile, AutoMutation autoMutation) {

  public record AutoMutation(boolean enabled, Duration interval, int batchSize) {}
}
