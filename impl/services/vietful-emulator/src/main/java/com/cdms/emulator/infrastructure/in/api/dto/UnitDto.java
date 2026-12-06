package com.cdms.emulator.infrastructure.in.api.dto;

import java.math.BigDecimal;

public record UnitDto(
    String unitCode,
    String unitName,
    BigDecimal length,
    BigDecimal width,
    BigDecimal height,
    BigDecimal weight,
    Boolean isStockConversionEnabled,
    BigDecimal costPrice,
    BigDecimal sellingPrice) {}
