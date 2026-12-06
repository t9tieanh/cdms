package com.cdms.emulator.domain.model;

import java.math.BigDecimal;

public record ProductUnit(
    String unitCode,
    String unitName,
    BigDecimal length,
    BigDecimal width,
    BigDecimal height,
    BigDecimal weight,
    BigDecimal costPrice,
    BigDecimal sellingPrice) {

  public ProductUnit withPrices(BigDecimal newCostPrice, BigDecimal newSellingPrice) {
    return new ProductUnit(
        unitCode, unitName, length, width, height, weight, newCostPrice, newSellingPrice);
  }
}
