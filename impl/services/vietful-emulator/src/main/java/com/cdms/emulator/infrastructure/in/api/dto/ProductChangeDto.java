package com.cdms.emulator.infrastructure.in.api.dto;

import java.time.Instant;

public record ProductChangeDto(String type, int productId, String partnerSKU, Instant at) {}
