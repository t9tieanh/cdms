package com.cdms.emulator.infrastructure.out.faker;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import org.springframework.stereotype.Component;

import com.cdms.emulator.application.port.out.ProductGeneratorPort;
import com.cdms.emulator.domain.model.Product;
import com.cdms.emulator.domain.model.ProductCategory;
import com.cdms.emulator.domain.model.ProductUnit;
import com.cdms.emulator.infrastructure.config.EmulatorProperties;

import net.datafaker.Faker;

@Component
public class DatafakerProductGenerator implements ProductGeneratorPort {

  private final ProductCatalog catalog;
  private final Faker faker;

  public DatafakerProductGenerator(EmulatorProperties properties, ProductCatalog catalog) {
    this.catalog = catalog;
    this.faker = new Faker(Locale.forLanguageTag("vi"), new Random(properties.seed()));
  }

  @Override
  public Product create(int productId) {
    ProductKind kind = any(catalog.kinds());
    String distributor = faker.company().name();
    String size = kind.sizes().isEmpty() ? null : any(kind.sizes());
    String color = kind.hasColor() ? any(catalog.colors()) : null;
    String name = String.join(" ", nonNull(kind.baseName(), any(catalog.highlights()), size));

    return new Product(
        productId,
        "SP%07d".formatted(productId),
        "%s-%d".formatted(kind.skuPrefix(), productId),
        name,
        "Single",
        kind.hasSerial(),
        kind.hasExpiration(),
        color,
        size,
        "%s, phân phối bởi %s.".formatted(kind.baseName(), distributor),
        true,
        List.of(unit(kind)),
        List.of(
            new ProductCategory(
                kind.categoryCode(), catalog.categories().get(kind.categoryCode()))),
        any(catalog.packingNotes()),
        any(catalog.origins()),
        kind.hsCode());
  }

  @Override
  public Product modify(Product current) {
    return switch (faker.number().numberBetween(0, 4)) {
      case 0 -> withPrice(current);
      case 1 -> withName(current, current.productName() + " " + nextHighlight(current));
      case 2 -> withDescription(current);
      default -> current.color() == null ? withPrice(current) : withColor(current);
    };
  }

  @Override
  public int pick(int bound) {
    return faker.number().numberBetween(0, bound);
  }

  private ProductUnit unit(ProductKind kind) {
    BigDecimal sellingPrice = roundThousand(kind.basePrice() * percent(80, 125));

    return new ProductUnit(
        kind.unitCode(),
        catalog.units().get(kind.unitCode()),
        BigDecimal.valueOf(faker.number().numberBetween(4, 40)),
        BigDecimal.valueOf(faker.number().numberBetween(4, 30)),
        BigDecimal.valueOf(faker.number().numberBetween(2, 20)),
        BigDecimal.valueOf(faker.number().numberBetween(50, 2000)),
        roundThousand(sellingPrice.doubleValue() * 0.6),
        sellingPrice);
  }

  private String nextHighlight(Product current) {
    String highlight = any(catalog.highlights());

    return current.productName().endsWith(highlight) ? highlight + " 2" : highlight;
  }

  private Product withPrice(Product product) {
    double factor = percent(85, 120);
    List<ProductUnit> units = new ArrayList<>();

    for (ProductUnit unit : product.units()) {
      BigDecimal sellingPrice = roundThousand(unit.sellingPrice().doubleValue() * factor);

      if (sellingPrice.compareTo(unit.sellingPrice()) == 0) {
        sellingPrice = sellingPrice.add(BigDecimal.valueOf(1000));
      }

      units.add(unit.withPrices(roundThousand(sellingPrice.doubleValue() * 0.6), sellingPrice));
    }

    return copy(product, product.productName(), product.description(), product.color(), units);
  }

  private Product withName(Product product, String name) {
    return copy(product, name, product.description(), product.color(), product.units());
  }

  private Product withDescription(Product product) {
    String description = product.description() + " " + any(catalog.packingNotes()) + ".";

    return copy(product, product.productName(), description, product.color(), product.units());
  }

  private Product withColor(Product product) {
    String color = any(catalog.colors());

    if (color.equals(product.color())) {
      return withPrice(product);
    }

    return copy(product, product.productName(), product.description(), color, product.units());
  }

  private static Product copy(
      Product product, String name, String description, String color, List<ProductUnit> units) {
    return new Product(
        product.productId(),
        product.sku(),
        product.partnerSku(),
        name,
        product.assetType(),
        product.hasSerial(),
        product.hasExpiration(),
        color,
        product.size(),
        description,
        product.active(),
        units,
        product.categories(),
        product.packingNote(),
        product.countryOfOrigin(),
        product.hsCode());
  }

  private <T> T any(List<T> items) {
    return items.get(faker.number().numberBetween(0, items.size()));
  }

  private double percent(int min, int max) {
    return faker.number().numberBetween(min, max + 1) / 100.0;
  }

  private static BigDecimal roundThousand(double value) {
    return BigDecimal.valueOf(value)
        .divide(BigDecimal.valueOf(1000), 0, RoundingMode.HALF_UP)
        .multiply(BigDecimal.valueOf(1000));
  }

  private static List<String> nonNull(String... parts) {
    List<String> presentParts = new ArrayList<>();

    for (String part : parts) {
      if (part != null) {
        presentParts.add(part);
      }
    }

    return presentParts;
  }
}
