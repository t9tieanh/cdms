package com.cdms.service.application.service.change.step;

import java.util.Optional;

import com.cdms.service.application.service.change.ChangeContext;
import com.cdms.service.application.service.change.ChangeStep;
import com.cdms.service.domain.model.ChangeOutcome;
import com.cdms.service.domain.model.ProductLatest;

public class StaleEventStep extends ChangeStep {

  @Override
  public Optional<ChangeOutcome> run(ChangeContext context) {
    if (context.latest().isEmpty()) {
      return next();
    }

    ProductLatest latest = context.latest().get();
    if (context.event().id() > latest.lastEventId()) {
      return next();
    }

    return stop(
        ChangeOutcome.Decision.SKIPPED_STALE,
        latest.version(),
        "event %d arrived before event %d".formatted(context.event().id(), latest.lastEventId()));
  }
}
