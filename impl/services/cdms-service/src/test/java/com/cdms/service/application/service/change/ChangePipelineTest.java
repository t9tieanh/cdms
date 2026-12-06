package com.cdms.service.application.service.change;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.cdms.service.domain.model.ChangeEvent;
import com.cdms.service.domain.model.ChangeOutcome;
import com.cdms.service.domain.model.IntakeJob;
import com.cdms.service.domain.model.ProductLatest;

import static org.assertj.core.api.Assertions.assertThat;

class ChangePipelineTest {

  private final ChangePipeline pipeline = new ChangePipeline();

  @Test
  void newProductIsStoredAsVersionOne() {
    ChangeOutcome outcome = pipeline.run(new ChangeContext(event(10, "A"), Optional.empty()));

    assertThat(outcome.decision()).isEqualTo(ChangeOutcome.Decision.STORED);
    assertThat(outcome.version()).isEqualTo(1);
  }

  @Test
  void sameContentIsDuplicateEvenWhenOlder() {
    Optional<ProductLatest> latest = latest(3, "A", 20);

    assertThat(pipeline.run(new ChangeContext(event(30, "A"), latest)).decision())
        .isEqualTo(ChangeOutcome.Decision.SKIPPED_DUPLICATE);
    assertThat(pipeline.run(new ChangeContext(event(5, "A"), latest)).decision())
        .isEqualTo(ChangeOutcome.Decision.SKIPPED_DUPLICATE);
  }

  @Test
  void differentContentArrivedBeforeTheLastEventIsStale() {
    ChangeOutcome outcome = pipeline.run(new ChangeContext(event(15, "B"), latest(3, "A", 20)));

    assertThat(outcome.decision()).isEqualTo(ChangeOutcome.Decision.SKIPPED_STALE);
    assertThat(outcome.version()).isEqualTo(3);
  }

  @Test
  void differentContentArrivedAfterTheLastEventIsANewVersion() {
    ChangeOutcome outcome = pipeline.run(new ChangeContext(event(25, "B"), latest(3, "A", 20)));

    assertThat(outcome.decision()).isEqualTo(ChangeOutcome.Decision.STORED);
    assertThat(outcome.version()).isEqualTo(4);
  }

  private static ChangeEvent event(long id, String hash) {
    return new ChangeEvent(
        id, IntakeJob.Source.WEBHOOK, "e-" + id, 7, Instant.EPOCH, "{}", hash, 0, 1);
  }

  private static Optional<ProductLatest> latest(int version, String hash, long lastEventId) {
    return Optional.of(
        new ProductLatest(
            7,
            version,
            hash,
            lastEventId,
            lastEventId,
            IntakeJob.Source.POLL,
            Instant.EPOCH,
            "{}"));
  }
}
