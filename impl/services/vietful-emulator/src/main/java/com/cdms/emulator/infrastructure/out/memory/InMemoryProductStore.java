package com.cdms.emulator.infrastructure.out.memory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;

import com.cdms.emulator.application.model.ProductQuery;
import com.cdms.emulator.application.port.out.ProductStorePort;
import com.cdms.emulator.domain.model.Product;

@Component
public class InMemoryProductStore implements ProductStorePort {

  private static final int FIRST_PRODUCT_ID = 100_001;

  private final Map<Integer, Product> byId = new ConcurrentSkipListMap<>();
  private final AtomicInteger nextId = new AtomicInteger(FIRST_PRODUCT_ID);

  @Override
  public void save(Product product) {
    byId.put(product.productId(), product);
  }

  @Override
  public List<Product> search(ProductQuery query) {
    return byId.values().stream()
        .skip((long) query.pageIndex() * query.pageSize())
        .limit(query.pageSize())
        .toList();
  }

  @Override
  public List<Product> findAll() {
    return new ArrayList<>(byId.values());
  }

  @Override
  public int nextProductId() {
    return nextId.getAndIncrement();
  }
}
