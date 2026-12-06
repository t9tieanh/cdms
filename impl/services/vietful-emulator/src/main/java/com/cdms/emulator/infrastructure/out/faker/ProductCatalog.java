package com.cdms.emulator.infrastructure.out.faker;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.Resource;

import tools.jackson.databind.json.JsonMapper;

// The sample data the generator picks from, read from a JSON file once at startup.
public record ProductCatalog(
    Map<String, String> categories,
    Map<String, String> units,
    List<String> colors,
    List<String> origins,
    List<String> highlights,
    List<String> packingNotes,
    List<ProductKind> kinds) {

  public ProductCatalog {
    if (kinds.isEmpty()) {
      throw new IllegalArgumentException("Product catalog has no kinds");
    }

    for (ProductKind kind : kinds) {
      if (!categories.containsKey(kind.categoryCode()) || !units.containsKey(kind.unitCode())) {
        throw new IllegalArgumentException(
            "Product kind %s refers to unknown category %s or unit %s"
                .formatted(kind.skuPrefix(), kind.categoryCode(), kind.unitCode()));
      }
    }
  }

  public static ProductCatalog load(Resource file, JsonMapper jsonMapper) {
    try (InputStream content = file.getInputStream()) {
      return jsonMapper.readValue(content, ProductCatalog.class);
    } catch (IOException failure) {
      throw new IllegalStateException("Cannot read product catalog " + file, failure);
    }
  }
}
