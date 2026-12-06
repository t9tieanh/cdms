package com.cdms.emulator.infrastructure.out.faker;

import java.util.List;

public record ProductKind(
    String categoryCode,
    String skuPrefix,
    String baseName,
    List<String> sizes,
    String unitCode,
    int basePrice,
    boolean hasSerial,
    boolean hasExpiration,
    boolean hasColor,
    String hsCode) {}
