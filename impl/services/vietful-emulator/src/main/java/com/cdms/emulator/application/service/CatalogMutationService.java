package com.cdms.emulator.application.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.cdms.emulator.application.port.in.CatalogMutationUseCase;
import com.cdms.emulator.application.port.out.ProductGeneratorPort;
import com.cdms.emulator.application.port.out.ProductStorePort;
import com.cdms.emulator.domain.model.ChangeType;
import com.cdms.emulator.domain.model.Product;
import com.cdms.emulator.domain.model.ProductChange;

@Service
public class CatalogMutationService implements CatalogMutationUseCase {

  private static final Logger log = LoggerFactory.getLogger(CatalogMutationService.class);
  private static final int CREATE_PERCENT = 15;
  private static final int TOGGLE_ACTIVE_PERCENT = 15;

  private final ProductStorePort store;
  private final ProductGeneratorPort generator;
  private final Clock clock;

  public CatalogMutationService(
      ProductStorePort store, ProductGeneratorPort generator, Clock clock) {
    this.store = store;
    this.generator = generator;
    this.clock = clock;
  }

  // Serial calls on the one seeded random stream keep the catalog reproducible for a given seed.
  @Override
  public synchronized void seed(int catalogSize) {
    for (int i = 0; i < catalogSize; i++) {
      store.save(generator.create(store.nextProductId()));
    }

    log.info("Seeded catalog with {} products", catalogSize);
  }

  @Override
  public synchronized List<ProductChange> mutate(int count) {
    List<ProductChange> changes = new ArrayList<>(count);
    for (int i = 0; i < count; i++) {
      changes.add(mutateOne());
    }

    log.info("Generated {} product changes", changes.size());
    return changes;
  }

  private ProductChange mutateOne() {
    List<Product> products = store.findAll();
    int roll = generator.pick(100);
    if (products.isEmpty() || roll < CREATE_PERCENT) {
      return record(ChangeType.CREATED, generator.create(store.nextProductId()));
    }

    Product current = products.get(generator.pick(products.size()));
    if (roll < CREATE_PERCENT + TOGGLE_ACTIVE_PERCENT) {
      ChangeType type = current.active() ? ChangeType.DEACTIVATED : ChangeType.REACTIVATED;
      return record(type, current.withActive(!current.active()));
    }

    return record(ChangeType.UPDATED, generator.modify(current));
  }

  private ProductChange record(ChangeType type, Product product) {
    store.save(product);
    return new ProductChange(type, product.productId(), product.partnerSku(), clock.instant());
  }
}
