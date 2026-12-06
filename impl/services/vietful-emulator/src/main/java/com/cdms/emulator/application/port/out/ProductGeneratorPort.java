package com.cdms.emulator.application.port.out;

import com.cdms.emulator.domain.model.Product;

public interface ProductGeneratorPort {

  Product create(int productId);

  Product modify(Product current);

  int pick(int bound);
}
