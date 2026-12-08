package com.cdms.service.application.service.webhook;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.cdms.service.application.port.in.WebhookIntakeUseCase;
import com.cdms.service.application.port.out.InboxPort;
import com.cdms.service.application.port.out.IntakeJobPort;
import com.cdms.service.application.port.out.IntakeJobPort.OpenedJob;
import com.cdms.service.application.service.snapshot.SnapshotService;
import com.cdms.service.domain.exception.InvalidProductException;
import com.cdms.service.domain.model.IntakeJob;
import com.cdms.service.domain.model.NewChangeEvent;
import com.cdms.service.domain.model.Snapshot;

@Service
public class WebhookIntakeService implements WebhookIntakeUseCase {

  private static final Logger log = LoggerFactory.getLogger(WebhookIntakeService.class);

  private final SnapshotService snapshots;
  private final InboxPort inbox;
  private final IntakeJobPort jobs;
  private final TransactionTemplate transaction;

  public WebhookIntakeService(
      SnapshotService snapshots,
      InboxPort inbox,
      IntakeJobPort jobs,
      TransactionTemplate transaction) {
    this.snapshots = snapshots;
    this.inbox = inbox;
    this.jobs = jobs;
    this.transaction = transaction;
  }

  @Override
  public IntakeSummary intake(WebhookEvent event) {
    Map<Integer, Snapshot> lastByProduct = new LinkedHashMap<>();
    List<InvalidItem> invalidItems = new ArrayList<>();

    for (int index = 0; index < event.products().size(); index++) {
      try {
        Snapshot snapshot = snapshots.of(event.products().get(index));

        // a later copy of the same product in one event wins, so it moves to the end
        lastByProduct.remove(snapshot.productId());
        lastByProduct.put(snapshot.productId(), snapshot);
      } catch (InvalidProductException invalid) {
        log.warn(
            "Webhook skipped invalid product event={} index={}: {}",
            event.id(),
            index,
            invalid.getMessage());
        invalidItems.add(new InvalidItem(index, invalid.getMessage()));
      }
    }

    int received = event.products().size();
    int duplicates = received - invalidItems.size() - lastByProduct.size();
    Map<String, Object> metadata =
        Map.of("event", event.event(), "timestamp", event.timestamp().toString());

    IntakeSummary summary =
        transaction.execute(
            status -> {
              OpenedJob job =
                  jobs.open(
                      IntakeJob.Source.WEBHOOK, event.id(), IntakeJob.Status.SUCCEEDED, metadata);
              int enqueued = inbox.enqueue(toEvents(event, job.id(), lastByProduct.values()));
              jobs.addCounts(job.id(), received, enqueued, invalidItems.size());

              return new IntakeSummary(
                  job.id(),
                  job.deliveryCount(),
                  received,
                  enqueued,
                  duplicates,
                  invalidItems.size(),
                  invalidItems);
            });

    log.info(
        "Webhook received event={} job={} delivery={} received={} enqueued={} duplicates={}"
            + " invalid={}",
        event.id(),
        summary.jobId(),
        summary.deliveryCount(),
        summary.received(),
        summary.enqueued(),
        summary.duplicates(),
        summary.invalid());

    return summary;
  }

  private List<NewChangeEvent> toEvents(
      WebhookEvent event, long jobId, Iterable<Snapshot> snapshots) {
    List<NewChangeEvent> events = new ArrayList<>();

    for (Snapshot snapshot : snapshots) {
      events.add(
          NewChangeEvent.builder()
              .source(IntakeJob.Source.WEBHOOK)
              .sourceEventId("%s:%d".formatted(event.id(), snapshot.productId()))
              .sourceTs(event.timestamp())
              .snapshot(snapshot)
              .jobId(jobId)
              .build());
    }

    return events;
  }
}
