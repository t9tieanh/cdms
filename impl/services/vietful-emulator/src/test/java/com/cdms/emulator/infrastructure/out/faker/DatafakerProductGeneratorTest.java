package com.cdms.emulator.infrastructure.out.faker;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.cdms.emulator.domain.model.Product;
import com.cdms.emulator.infrastructure.config.EmulatorProperties;

import static org.assertj.core.api.Assertions.assertThat;

class DatafakerProductGeneratorTest {

  @Test
  void sameSeedProducesSameCatalog() {
    assertThat(catalog(42)).isEqualTo(catalog(42));
  }

  @Test
  void differentSeedProducesDifferentCatalog() {
    assertThat(catalog(42)).isNotEqualTo(catalog(7));
  }

  @Test
  void modifyAlwaysChangesContentButKeepsIdentity() {
    DatafakerProductGenerator generator = generator(42);
    Product product = generator.create(100_001);

    for (int i = 0; i < 200; i++) {
      Product modified = generator.modify(product);

      assertThat(modified).isNotEqualTo(product);
      assertThat(modified.partnerSku()).isEqualTo(product.partnerSku());
      assertThat(modified.productId()).isEqualTo(product.productId());
      product = modified;
    }
  }

  private static List<Product> catalog(long seed) {
    DatafakerProductGenerator generator = generator(seed);
    return IntStream.range(0, 50).mapToObj(i -> generator.create(100_001 + i)).toList();
  }

  private static DatafakerProductGenerator generator(long seed) {
    EmulatorProperties.AutoMutation off =
        new EmulatorProperties.AutoMutation(false, Duration.ofSeconds(30), 5);
    return new DatafakerProductGenerator(new EmulatorProperties(seed, 50, off));
  }
}
