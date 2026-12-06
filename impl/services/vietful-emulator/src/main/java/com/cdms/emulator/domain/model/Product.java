package com.cdms.emulator.domain.model;

import java.util.List;

public record Product(
    int productId,
    String sku,
    String partnerSku,
    String productName,
    String assetType,
    boolean hasSerial,
    boolean hasExpiration,
    String color,
    String size,
    String description,
    boolean active,
    List<ProductUnit> units,
    List<ProductCategory> categories,
    String packingNote,
    String countryOfOrigin,
    String hsCode) {

  public Product {
    units = List.copyOf(units);
    categories = List.copyOf(categories);
  }

  public Product withActive(boolean value) {
    return new Product(
        productId,
        sku,
        partnerSku,
        productName,
        assetType,
        hasSerial,
        hasExpiration,
        color,
        size,
        description,
        value,
        units,
        categories,
        packingNote,
        countryOfOrigin,
        hsCode);
  }
}
