package com.cdms.service.application.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import com.cdms.service.application.port.in.ProcessInboxUseCase;
import com.cdms.service.application.port.out.InboxPort;
import com.cdms.service.application.port.out.ProductStorePort;
import com.cdms.service.application.service.change.ChangeContext;
import com.cdms.service.application.service.change.ChangePipeline;
import com.cdms.service.application.service.snapshot.SnapshotService;
import com.cdms.service.domain.model.ChangeEvent;
import com.cdms.service.domain.model.ChangeOutcome;
import com.cdms.service.domain.model.ProductLatest;
import com.cdms.service.infrastructure.config.CoreProperties;

@Service
public class ChangeProcessingService implements ProcessInboxUseCase {

  private static final Logger log = LoggerFactory.getLogger(ChangeProcessingService.class);

  private final InboxPort inbox;
  private final ProductStorePort store;
  private final ChangePipeline pipeline;
  private final SnapshotService snapshots;
  private final TransactionTemplate changeTransaction;
  private final CoreProperties properties;

  public ChangeProcessingService(
      InboxPort inbox,
      ProductStorePort store,
      ChangePipeline pipeline,
      SnapshotService snapshots,
      TransactionTemplate changeTransaction,
      CoreProperties properties) {
    this.inbox = inbox;
    this.store = store;
    this.pipeline = pipeline;
    this.snapshots = snapshots;
    this.changeTransaction = changeTransaction;
    this.properties = properties;
  }

  @Override
  public boolean processNext() {
    return Boolean.TRUE.equals(changeTransaction.execute(this::processOne));
  }

  // A failed event rolls back to the savepoint, keeping the claim to record the failure.
  private boolean processOne(TransactionStatus transaction) {
    // Claim the next event, or return false if none is ready.
    Optional<ChangeEvent> claimed = inbox.claimNext();
    if (claimed.isEmpty()) {
      return false;
    }

    ChangeEvent event = claimed.get();
    Object savepoint = transaction.createSavepoint();

    try {
      process(event);
    } catch (RuntimeException failure) {
      transaction.rollbackToSavepoint(savepoint);
      recordFailure(event, failure);
    }

    return true;
  }

  private void process(ChangeEvent event) {
    store.lockProduct(event.productId());
    Optional<ProductLatest> latest = store.findLatest(event.productId());

    // The pipeline returns a decision and a version number, which is used to update the product
    // store.
    ChangeOutcome outcome = pipeline.run(new ChangeContext(event, latest));

    if (outcome.decision() == ChangeOutcome.Decision.STORED) {
      List<String> changedFields =
          latest
              .map(previous -> snapshots.changedFields(previous.snapshot(), event.snapshot()))
              .orElse(List.of());

      // Store the new version and update the latest version pointer.
      store.insertVersion(event, outcome.version(), changedFields);
      store.upsertLatest(event, outcome.version());
    } else if (outcome.decision() == ChangeOutcome.Decision.SKIPPED_DUPLICATE) {
      store.advanceLastEvent(event.productId(), event.id());
    }

    inbox.markProcessed(event.id(), outcome.decision());

    log.info(
        "decision={} productId={} event={} source={} version={} job={} reason=\"{}\"",
        outcome.decision(),
        event.productId(),
        event.id(),
        event.source(),
        outcome.version(),
        event.jobId(),
        outcome.reason());
  }

  private void recordFailure(ChangeEvent event, RuntimeException failure) {
    int attempts = event.attempts() + 1;
    ChangeEvent.Status status =
        attempts >= properties.maxAttempts()
            ? ChangeEvent.Status.FAILED
            : ChangeEvent.Status.PENDING;
    Instant nextAttemptAt = Instant.now().plus(properties.retryBackoff());

    inbox.markFailedAttempt(event.id(), attempts, status, nextAttemptAt, String.valueOf(failure));

    log.warn(
        "Event processing failed event={} productId={} attempts={} status={}",
        event.id(),
        event.productId(),
        attempts,
        status,
        failure);
  }
}
