package com.cdms.emulator.infrastructure.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "emulator")
public record EmulatorProperties(long seed, int catalogSize, AutoMutation autoMutation) {

  public record AutoMutation(boolean enabled, Duration interval, int batchSize) {}
}
