package com.cdms.service.domain.model;

import java.math.BigDecimal;
import java.util.List;

// Product content as Vietful's ProductDto; the only fields that take part in change detection.
public record ProductData(
    Integer productId,
    String sku,
    String partnerSKU,
    String productName,
    String assetType,
    Boolean hasSerial,
    Boolean hasExpiration,
    String color,
    String size,
    String description,
    Boolean isActive,
    List<Unit> units,
    List<Category> categories) {

  public record Unit(
      String unitCode,
      String unitName,
      BigDecimal length,
      BigDecimal width,
      BigDecimal height,
      BigDecimal weight,
      Boolean isStockConversionEnabled,
      BigDecimal costPrice,
      BigDecimal sellingPrice) {}

  public record Category(String categoryCode, String categoryName) {}
}
