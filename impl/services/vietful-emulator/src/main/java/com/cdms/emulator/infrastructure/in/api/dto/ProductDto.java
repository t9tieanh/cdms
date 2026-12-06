package com.cdms.emulator.infrastructure.in.api.dto;

import java.util.List;

public record ProductDto(
    int productId,
    String sku,
    String partnerSKU,
    String productName,
    String assetType,
    boolean hasSerial,
    boolean hasExpiration,
    String color,
    String size,
    String description,
    boolean isActive,
    List<UnitDto> units,
    List<CategoryDto> categories) {}
