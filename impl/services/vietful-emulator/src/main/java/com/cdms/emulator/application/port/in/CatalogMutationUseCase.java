package com.cdms.emulator.application.port.in;

import java.util.List;

import com.cdms.emulator.domain.model.ProductChange;

public interface CatalogMutationUseCase {

  void seed(int catalogSize);

  List<ProductChange> mutate(int count);
}
