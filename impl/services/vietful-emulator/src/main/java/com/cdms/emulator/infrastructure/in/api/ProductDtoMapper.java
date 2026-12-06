package com.cdms.emulator.infrastructure.in.api;

import java.util.List;

import com.cdms.emulator.domain.model.Product;
import com.cdms.emulator.domain.model.ProductCategory;
import com.cdms.emulator.domain.model.ProductChange;
import com.cdms.emulator.domain.model.ProductUnit;
import com.cdms.emulator.infrastructure.in.api.dto.CategoryDto;
import com.cdms.emulator.infrastructure.in.api.dto.ProductChangeDto;
import com.cdms.emulator.infrastructure.in.api.dto.ProductDto;
import com.cdms.emulator.infrastructure.in.api.dto.UnitDto;

final class ProductDtoMapper {

  private ProductDtoMapper() {}

  static ProductDto toDto(Product p) {
    return new ProductDto(
        p.productId(),
        p.sku(),
        p.partnerSku(),
        p.productName(),
        p.assetType(),
        p.hasSerial(),
        p.hasExpiration(),
        p.color(),
        p.size(),
        p.description(),
        p.active(),
        units(p.units()),
        categories(p.categories()));
  }

  static ProductChangeDto toDto(ProductChange c) {
    return new ProductChangeDto(c.type().name(), c.productId(), c.partnerSku(), c.at());
  }

  private static List<UnitDto> units(List<ProductUnit> units) {
    return units.stream()
        .map(
            u ->
                new UnitDto(
                    u.unitCode(),
                    u.unitName(),
                    u.length(),
                    u.width(),
                    u.height(),
                    u.weight(),
                    false,
                    u.costPrice(),
                    u.sellingPrice()))
        .toList();
  }

  private static List<CategoryDto> categories(List<ProductCategory> categories) {
    return categories.stream()
        .map(c -> new CategoryDto(c.categoryCode(), c.categoryName()))
        .toList();
  }
}
