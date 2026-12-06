package com.cdms.service.application.port.out;

import java.util.List;
import java.util.Optional;

import com.cdms.service.domain.model.ChangeEvent;
import com.cdms.service.domain.model.ProductLatest;

public interface ProductStorePort {

  void lockProduct(int productId);

  Optional<ProductLatest> findLatest(int productId);

  void insertVersion(ChangeEvent event, int version, List<String> changedFields);

  void upsertLatest(ChangeEvent event, int version);

  void advanceLastEvent(int productId, long eventId);
}
