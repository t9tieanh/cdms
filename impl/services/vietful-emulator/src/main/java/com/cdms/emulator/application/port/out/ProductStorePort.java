package com.cdms.emulator.application.port.out;

import java.util.List;

import com.cdms.emulator.application.model.ProductQuery;
import com.cdms.emulator.domain.model.Product;

public interface ProductStorePort {

  void save(Product product);

  List<Product> search(ProductQuery query);

  List<Product> findAll();

  int nextProductId();
}
