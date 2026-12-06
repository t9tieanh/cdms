package com.cdms.service.application.service.change.step;

import java.util.Optional;

import com.cdms.service.application.service.change.ChangeContext;
import com.cdms.service.application.service.change.ChangeStep;
import com.cdms.service.domain.model.ChangeOutcome;

public class NewVersionStep extends ChangeStep {

  @Override
  public Optional<ChangeOutcome> run(ChangeContext context) {
    if (context.latest().isEmpty()) {
      return stop(ChangeOutcome.Decision.STORED, 1, "new product");
    }

    int version = context.latest().get().version() + 1;
    return stop(ChangeOutcome.Decision.STORED, version, "content changed");
  }
}
