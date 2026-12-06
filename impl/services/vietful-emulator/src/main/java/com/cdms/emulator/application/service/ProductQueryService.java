package com.cdms.emulator.application.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.cdms.emulator.application.model.ProductQuery;
import com.cdms.emulator.application.port.in.ProductQueryUseCase;
import com.cdms.emulator.application.port.out.ProductStorePort;
import com.cdms.emulator.domain.model.Product;

@Service
public class ProductQueryService implements ProductQueryUseCase {

  private final ProductStorePort store;

  public ProductQueryService(ProductStorePort store) {
    this.store = store;
  }

  @Override
  public List<Product> search(ProductQuery query) {
    return store.search(query);
  }
}
