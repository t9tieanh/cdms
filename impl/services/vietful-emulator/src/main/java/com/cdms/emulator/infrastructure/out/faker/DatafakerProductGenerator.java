package com.cdms.emulator.infrastructure.out.faker;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

  private static final Map<String, String> CATEGORY_NAMES =
      Map.of(
          "MY_PHAM", "Mỹ phẩm",
          "ME_VA_BE", "Mẹ và bé",
          "THUC_PHAM", "Thực phẩm",
          "THOI_TRANG", "Thời trang",
          "PHU_KIEN_DT", "Phụ kiện điện tử",
          "GIA_DUNG", "Gia dụng");
  private static final Map<String, String> UNIT_NAMES =
      Map.of("CAI", "Cái", "HOP", "Hộp", "TUYP", "Tuýp", "GOI", "Gói");
  private static final List<String> COLORS =
      List.of("Đen", "Trắng", "Xám", "Xanh navy", "Đỏ đô", "Be", "Hồng pastel", "Bạc");
  private static final List<String> ORIGINS =
      List.of("Việt Nam", "Hàn Quốc", "Nhật Bản", "Thái Lan", "Trung Quốc");
  private static final List<String> HIGHLIGHTS =
      List.of(
          "chính hãng",
          "phiên bản mới",
          "dịu nhẹ",
          "cao cấp",
          "tiết kiệm",
          "nhập khẩu",
          "bán chạy");
  private static final List<String> PACKING_NOTES =
      List.of(
          "Bọc màng co, xếp đứng",
          "Hàng dễ vỡ, chèn xốp",
          "Kiểm tra hạn sử dụng trước khi xuất",
          "Gấp gọn, cho vào túi zip",
          "Quét serial khi xuất");

  private final Faker faker;

  public DatafakerProductGenerator(EmulatorProperties properties) {
    this.faker = new Faker(Locale.forLanguageTag("vi"), new Random(properties.seed()));
  }

  @Override
  public Product create(int productId) {
    ProductKind kind = any(ProductKind.ALL);
    String distributor = faker.company().name();
    String size = kind.sizes().isEmpty() ? null : any(kind.sizes());
    String color = kind.hasColor() ? any(COLORS) : null;
    String name = String.join(" ", nonNull(kind.baseName(), any(HIGHLIGHTS), size));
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
        List.of(new ProductCategory(kind.categoryCode(), CATEGORY_NAMES.get(kind.categoryCode()))),
        any(PACKING_NOTES),
        any(ORIGINS),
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
        UNIT_NAMES.get(kind.unitCode()),
        BigDecimal.valueOf(faker.number().numberBetween(4, 40)),
        BigDecimal.valueOf(faker.number().numberBetween(4, 30)),
        BigDecimal.valueOf(faker.number().numberBetween(2, 20)),
        BigDecimal.valueOf(faker.number().numberBetween(50, 2000)),
        roundThousand(sellingPrice.doubleValue() * 0.6),
        sellingPrice);
  }

  private String nextHighlight(Product current) {
    String highlight = any(HIGHLIGHTS);
    return current.productName().endsWith(highlight) ? highlight + " 2" : highlight;
  }

  private Product withPrice(Product p) {
    double factor = percent(85, 120);
    List<ProductUnit> units = new ArrayList<>();
    for (ProductUnit u : p.units()) {
      BigDecimal selling = roundThousand(u.sellingPrice().doubleValue() * factor);
      if (selling.compareTo(u.sellingPrice()) == 0) {
        selling = selling.add(BigDecimal.valueOf(1000));
      }

      units.add(u.withPrices(roundThousand(selling.doubleValue() * 0.6), selling));
    }

    return copy(p, p.productName(), p.description(), p.color(), units);
  }

  private Product withName(Product p, String name) {
    return copy(p, name, p.description(), p.color(), p.units());
  }

  private Product withDescription(Product p) {
    String description = p.description() + " " + any(PACKING_NOTES) + ".";
    return copy(p, p.productName(), description, p.color(), p.units());
  }

  private Product withColor(Product p) {
    String color = any(COLORS);
    if (color.equals(p.color())) {
      return withPrice(p);
    }

    return copy(p, p.productName(), p.description(), color, p.units());
  }

  private static Product copy(
      Product p, String name, String description, String color, List<ProductUnit> units) {
    return new Product(
        p.productId(),
        p.sku(),
        p.partnerSku(),
        name,
        p.assetType(),
        p.hasSerial(),
        p.hasExpiration(),
        color,
        p.size(),
        description,
        p.active(),
        units,
        p.categories(),
        p.packingNote(),
        p.countryOfOrigin(),
        p.hsCode());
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
    List<String> out = new ArrayList<>();
    for (String part : parts) {
      if (part != null) {
        out.add(part);
      }
    }

    return out;
  }
}
