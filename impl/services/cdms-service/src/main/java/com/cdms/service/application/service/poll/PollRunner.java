package com.cdms.service.application.service.poll;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.cdms.service.application.port.out.InboxPort;
import com.cdms.service.application.port.out.IntakeJobPort;
import com.cdms.service.application.port.out.VietfulProductPort;
import com.cdms.service.application.service.snapshot.SnapshotService;
import com.cdms.service.domain.exception.InvalidProductException;
import com.cdms.service.domain.model.IntakeJob;
import com.cdms.service.domain.model.NewChangeEvent;
import com.cdms.service.domain.model.Snapshot;
import com.cdms.service.infrastructure.config.PollProperties;

import tools.jackson.databind.JsonNode;

@Component
class PollRunner {

  private static final Logger log = LoggerFactory.getLogger(PollRunner.class);

  private final VietfulProductPort vietful;
  private final InboxPort inbox;
  private final IntakeJobPort jobs;
  private final SnapshotService snapshots;
  private final TransactionTemplate transaction;
  private final PollProperties properties;

  PollRunner(
      VietfulProductPort vietful,
      InboxPort inbox,
      IntakeJobPort jobs,
      SnapshotService snapshots,
      TransactionTemplate transaction,
      PollProperties properties) {
    this.vietful = vietful;
    this.inbox = inbox;
    this.jobs = jobs;
    this.snapshots = snapshots;
    this.transaction = transaction;
    this.properties = properties;
  }

  record PollResult(IntakeJob.Status status, int pages, List<String> errors) {}

  PollResult run(long jobId) {
    int pageIndex = 0;

    try {
      // only an empty page ends the run, the server may cap the page size
      while (true) {
        if (pageIndex >= properties.maxPages()) {
          throw new IllegalStateException("page limit reached maxPages=" + properties.maxPages());
        }

        List<JsonNode> page = vietful.fetchPage(pageIndex, properties.pageSize());

        if (page.isEmpty()) {
          break;
        }

        // publish the page to the inbox
        storePage(jobId, page);

        pageIndex++;
      }
    } catch (RuntimeException failure) {
      log.warn("Poll failed job={} page={}", jobId, pageIndex, failure);
      String error = "page %d: %s".formatted(pageIndex, failure);

      return new PollResult(IntakeJob.Status.FAILED, pageIndex, List.of(error));
    }

    return new PollResult(IntakeJob.Status.SUCCEEDED, pageIndex, List.of());
  }

  // published the page to the inbox
  private void storePage(long jobId, List<JsonNode> page) {
    Instant readAt = Instant.now();
    List<NewChangeEvent> events = new ArrayList<>();

    for (JsonNode item : page) {
      Snapshot snapshot;

      try {
        snapshot = snapshots.of(item);
      } catch (InvalidProductException invalid) {
        log.warn("Poll skipped invalid product job={}: {}", jobId, invalid.getMessage());
        continue;
      }

      // the hash keeps a changed copy of a product seen twice in one run, paging can shift
      events.add(
          NewChangeEvent.builder()
              .source(IntakeJob.Source.POLL)
              .sourceEventId(
                  "%d:%d:%s".formatted(jobId, snapshot.productId(), snapshot.contentHash()))
              .sourceTs(readAt)
              .snapshot(snapshot)
              .jobId(jobId)
              .build());
    }

    int invalid = page.size() - events.size();

    transaction.executeWithoutResult(
        status -> {
          int enqueued = inbox.enqueue(events);
          jobs.addCounts(jobId, page.size(), enqueued, invalid);
        });
  }
}
