package com.cdms.service.application.service.snapshot;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

import org.springframework.stereotype.Service;

import com.cdms.service.domain.exception.InvalidProductException;
import com.cdms.service.domain.model.ProductData;
import com.cdms.service.domain.model.ProductData.Category;
import com.cdms.service.domain.model.ProductData.Unit;
import com.cdms.service.domain.model.Snapshot;
import com.fasterxml.jackson.annotation.JsonInclude;

import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

// Same content from any source gives the same JSON and hash: keys sorted, empty values dropped.
@Service
public class SnapshotService {

  private final JsonMapper jsonMapper =
      JsonMapper.builder()
          .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
          .disable(MapperFeature.SORT_CREATOR_PROPERTIES_FIRST)
          .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN)
          .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
          .changeDefaultPropertyInclusion(
              inclusion -> inclusion.withValueInclusion(JsonInclude.Include.NON_EMPTY))
          .build();

  public Snapshot of(JsonNode input) {
    ProductData product;
    try {
      product = jsonMapper.treeToValue(input, ProductData.class);
    } catch (JacksonException parseError) {
      throw new InvalidProductException(
          "product does not match ProductDto: " + parseError.getOriginalMessage());
    }

    if (product == null || product.productId() == null || product.productId() <= 0) {
      throw new InvalidProductException("productId is missing or not positive");
    }

    String json = jsonMapper.writeValueAsString(normalize(product));
    return new Snapshot(product.productId(), json, sha256(json));
  }

  public List<String> changedFields(String previousJson, String currentJson) {
    JsonNode before = jsonMapper.readTree(previousJson);
    JsonNode after = jsonMapper.readTree(currentJson);

    TreeSet<String> names = new TreeSet<>(before.propertyNames());
    names.addAll(after.propertyNames());

    return names.stream()
        .filter(name -> !Objects.equals(before.get(name), after.get(name)))
        .toList();
  }

  // Trims text, drops trailing zeros (129000.0 = 129000) and sorts units / categories by code.
  private ProductData normalize(ProductData product) {
    List<Unit> units =
        Objects.requireNonNullElse(product.units(), List.<Unit>of()).stream()
            .filter(Objects::nonNull)
            .map(
                unit ->
                    new Unit(
                        trim(unit.unitCode()),
                        trim(unit.unitName()),
                        number(unit.length()),
                        number(unit.width()),
                        number(unit.height()),
                        number(unit.weight()),
                        unit.isStockConversionEnabled(),
                        number(unit.costPrice()),
                        number(unit.sellingPrice())))
            .sorted(
                Comparator.comparing(
                    Unit::unitCode, Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();

    List<Category> categories =
        Objects.requireNonNullElse(product.categories(), List.<Category>of()).stream()
            .filter(Objects::nonNull)
            .map(
                category ->
                    new Category(trim(category.categoryCode()), trim(category.categoryName())))
            .sorted(
                Comparator.comparing(
                    Category::categoryCode, Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();

    return new ProductData(
        product.productId(),
        trim(product.sku()),
        trim(product.partnerSKU()),
        trim(product.productName()),
        trim(product.assetType()),
        product.hasSerial(),
        product.hasExpiration(),
        trim(product.color()),
        trim(product.size()),
        trim(product.description()),
        product.isActive(),
        units,
        categories);
  }

  private String trim(String value) {
    return value == null ? null : value.trim();
  }

  private BigDecimal number(BigDecimal value) {
    return value == null ? null : value.stripTrailingZeros();
  }

  private String sha256(String json) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException missingAlgorithm) {
      throw new IllegalStateException("SHA-256 is not available", missingAlgorithm);
    }
  }
}
