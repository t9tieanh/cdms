package com.cdms.emulator.application.port.in;

import java.util.List;

import com.cdms.emulator.application.model.ProductQuery;
import com.cdms.emulator.domain.model.Product;

public interface ProductQueryUseCase {

  List<Product> search(ProductQuery query);
}
