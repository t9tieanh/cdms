package com.cdms.emulator.infrastructure.in.api.fault;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record FaultSettings(
    @DecimalMin("0.0") @DecimalMax("1.0") double errorRate,
    @Min(0) @Max(60_000) long delayMs,
    @Min(400) @Max(599) int statusCode) {

  public static final FaultSettings NONE = new FaultSettings(0, 0, 500);
}
