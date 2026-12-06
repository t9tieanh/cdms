package com.cdms.service.application.service.change.step;

import java.util.Optional;

import com.cdms.service.application.service.change.ChangeContext;
import com.cdms.service.application.service.change.ChangeStep;
import com.cdms.service.domain.model.ChangeOutcome;
import com.cdms.service.domain.model.ProductLatest;

public class DuplicateContentStep extends ChangeStep {

  @Override
  public Optional<ChangeOutcome> run(ChangeContext context) {
    if (context.latest().isEmpty()) {
      return next();
    }

    ProductLatest latest = context.latest().get();
    if (!latest.contentHash().equals(context.event().contentHash())) {
      return next();
    }

    return stop(
        ChangeOutcome.Decision.SKIPPED_DUPLICATE,
        latest.version(),
        "same content as version %d".formatted(latest.version()));
  }
}
