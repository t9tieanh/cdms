package com.cdms.service.support;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class TestProducts {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  private TestProducts() {}

  public static JsonNode product(int productId, String name, long sellingPrice) {
    return JSON.readTree(
        """
        {"productId": %d, "sku": "SP%07d", "partnerSKU": "P-%d", "productName": "%s", "isActive": true,
         "units": [{"unitCode": "CAI", "sellingPrice": %d}],
         "categories": [{"categoryCode": "MY_PHAM", "categoryName": "Mỹ phẩm"}]}
        """
            .formatted(productId, productId, productId, name, sellingPrice));
  }

  public static JsonNode json(String text) {
    return JSON.readTree(text);
  }
}
