package com.cdms.service.application.service.change;

import java.util.Optional;

import com.cdms.service.domain.model.ChangeEvent;
import com.cdms.service.domain.model.ProductLatest;

// One event and the latest version read under the product lock; steps only read it.
public record ChangeContext(ChangeEvent event, Optional<ProductLatest> latest) {}
