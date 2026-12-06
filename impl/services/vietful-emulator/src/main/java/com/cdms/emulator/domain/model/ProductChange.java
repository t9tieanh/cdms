package com.cdms.emulator.domain.model;

import java.time.Instant;

public record ProductChange(ChangeType type, int productId, String partnerSku, Instant at) {}
