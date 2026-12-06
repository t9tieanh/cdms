package com.cdms.service.application.service.change;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.cdms.service.application.service.change.step.DuplicateContentStep;
import com.cdms.service.application.service.change.step.NewVersionStep;
import com.cdms.service.application.service.change.step.StaleEventStep;
import com.cdms.service.domain.model.ChangeOutcome;

@Component
public class ChangePipeline {

  // Duplicate runs before stale so the same content arriving twice is always SKIPPED_DUPLICATE.
  private final List<ChangeStep> steps =
      List.of(new DuplicateContentStep(), new StaleEventStep(), new NewVersionStep());

  public ChangeOutcome run(ChangeContext context) {
    for (ChangeStep step : steps) {
      Optional<ChangeOutcome> outcome = step.run(context);
      if (outcome.isPresent()) {
        return outcome.get();
      }
    }

    throw new IllegalStateException("The last step must end every event");
  }
}
