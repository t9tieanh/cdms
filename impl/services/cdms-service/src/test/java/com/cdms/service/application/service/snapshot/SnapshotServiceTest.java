package com.cdms.service.application.service.snapshot;

import org.junit.jupiter.api.Test;

import com.cdms.service.domain.exception.InvalidProductException;
import com.cdms.service.domain.model.Snapshot;
import com.cdms.service.support.TestProducts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SnapshotServiceTest {

  private final SnapshotService snapshots = new SnapshotService();

  @Test
  void keyOrderListOrderBlanksAndNumberScaleDoNotChangeTheHash() {
    Snapshot first =
        snapshots.of(
            TestProducts.json(
                """
                {"productId": 7, "productName": " Son ", "color": "",
                 "units": [{"unitCode": "HOP", "sellingPrice": 129000.0}, {"unitCode": "CAI", "sellingPrice": 50000}],
                 "unknownField": "dropped"}
                """));
    Snapshot second =
        snapshots.of(
            TestProducts.json(
                """
                {"units": [{"sellingPrice": 50000, "unitCode": "CAI"}, {"sellingPrice": 129000, "unitCode": "HOP"}],
                 "color": null, "productName": "Son", "productId": 7}
                """));

    assertThat(first).isEqualTo(second);
    assertThat(first.json())
        .isEqualTo(
            "{\"productId\":7,\"productName\":\"Son\",\"units\":[{\"sellingPrice\":50000,\"unitCode\":\"CAI\"},"
                + "{\"sellingPrice\":129000,\"unitCode\":\"HOP\"}]}");
    assertThat(first.contentHash()).hasSize(64);
  }

  @Test
  void differentContentGivesDifferentHash() {
    Snapshot first = snapshots.of(TestProducts.product(7, "Son", 129000));
    Snapshot second = snapshots.of(TestProducts.product(7, "Son", 130000));

    assertThat(first.contentHash()).isNotEqualTo(second.contentHash());
  }

  @Test
  void rejectsMissingOrInvalidProductId() {
    assertThatThrownBy(() -> snapshots.of(TestProducts.json("{\"productName\": \"x\"}")))
        .isInstanceOf(InvalidProductException.class);
    assertThatThrownBy(() -> snapshots.of(TestProducts.json("{\"productId\": \"abc\"}")))
        .isInstanceOf(InvalidProductException.class);
    assertThatThrownBy(() -> snapshots.of(TestProducts.json("{\"productId\": 0}")))
        .isInstanceOf(InvalidProductException.class);
    assertThatThrownBy(() -> snapshots.of(TestProducts.json("[]")))
        .isInstanceOf(InvalidProductException.class);
  }
}
