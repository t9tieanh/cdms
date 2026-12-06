package com.cdms.service.application.service.change;

import java.util.Optional;

import com.cdms.service.domain.model.ChangeOutcome;

public abstract class ChangeStep {

  // An outcome ends the event; empty lets it continue to the next step.
  public abstract Optional<ChangeOutcome> run(ChangeContext context);

  protected Optional<ChangeOutcome> stop(
      ChangeOutcome.Decision decision, int version, String reason) {
    return Optional.of(new ChangeOutcome(decision, version, reason));
  }

  protected Optional<ChangeOutcome> next() {
    return Optional.empty();
  }
}
