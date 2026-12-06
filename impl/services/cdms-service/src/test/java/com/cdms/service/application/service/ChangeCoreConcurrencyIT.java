package com.cdms.service.application.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.cdms.service.application.port.out.InboxPort;
import com.cdms.service.application.port.out.IntakeJobPort;
import com.cdms.service.application.service.snapshot.SnapshotService;
import com.cdms.service.domain.model.IntakeJob;
import com.cdms.service.domain.model.NewChangeEvent;
import com.cdms.service.support.PostgresContainerConfig;
import com.cdms.service.support.TestProducts;

import static org.assertj.core.api.Assertions.assertThat;

// Three sources enqueue overlapping changes for the same products while 8 workers drain the inbox.
@SpringBootTest(
    properties = {
      "cdms.core.worker-enabled=true",
      "cdms.core.worker-threads=8",
      "cdms.core.idle-sleep=20ms"
    })
@Import(PostgresContainerConfig.class)
class ChangeCoreConcurrencyIT {

  private static final int PRODUCTS = 50;
  private static final int EVENTS_PER_PRODUCT_PER_SOURCE = 20;
  private static final int CONTENT_VARIANTS = 4;

  @Autowired private InboxPort inbox;
  @Autowired private IntakeJobPort jobs;
  @Autowired private SnapshotService snapshots;
  @Autowired private JdbcClient jdbc;

  @Test
  void exactlyOnceHoldsUnderConcurrentSources() throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    List<CompletableFuture<Void>> producers = new ArrayList<>();

    for (IntakeJob.Source source : IntakeJob.Source.values()) {
      long jobId = jobs.open(source, "concurrency-" + source, IntakeJob.Status.RUNNING);
      List<NewChangeEvent> events = events(source, jobId);
      producers.add(CompletableFuture.runAsync(() -> enqueueInBatches(start, events)));
    }

    start.countDown();
    CompletableFuture.allOf(producers.toArray(CompletableFuture[]::new)).join();

    waitUntilInboxIsDrained(Duration.ofSeconds(90));

    assertThat(count("SELECT count(*) FROM cdms.change_event"))
        .isEqualTo(
            (long) PRODUCTS * EVENTS_PER_PRODUCT_PER_SOURCE * IntakeJob.Source.values().length);
    assertThat(count("SELECT count(*) FROM cdms.change_event WHERE status <> 'PROCESSED'"))
        .isZero();
    assertThat(count("SELECT count(*) FROM cdms.product_latest")).isEqualTo(PRODUCTS);
    assertThat(count(CONSECUTIVE_SAME_CONTENT)).as("E3 no duplicate").isZero();
    assertThat(count(VERSION_FROM_OLDER_EVENT)).as("E2 no old").isZero();
    assertThat(count(LATEST_IS_NOT_LAST_ARRIVAL)).as("latest = last arrival").isZero();
  }

  private List<NewChangeEvent> events(IntakeJob.Source source, long jobId) {
    Random random = new Random(source.ordinal());
    List<NewChangeEvent> events = new ArrayList<>();

    for (int round = 0; round < EVENTS_PER_PRODUCT_PER_SOURCE; round++) {
      for (int product = 1; product <= PRODUCTS; product++) {
        int variant = random.nextInt(CONTENT_VARIANTS);
        events.add(
            new NewChangeEvent(
                source,
                source + ":" + product + ":" + round,
                Instant.now(),
                snapshots.of(TestProducts.product(product, "Product " + product, 1000L * variant)),
                jobId));
      }
    }

    return events;
  }

  // Each batch is sent twice, as a client retry would.
  private void enqueueInBatches(CountDownLatch start, List<NewChangeEvent> events) {
    await(start);

    for (int from = 0; from < events.size(); from += 100) {
      List<NewChangeEvent> batch = events.subList(from, Math.min(from + 100, events.size()));
      inbox.enqueue(batch);
      inbox.enqueue(batch);
    }
  }

  private void waitUntilInboxIsDrained(Duration timeout) throws InterruptedException {
    Instant deadline = Instant.now().plus(timeout);

    while (count("SELECT count(*) FROM cdms.change_event WHERE status = 'PENDING'") > 0) {
      assertThat(Instant.now()).as("inbox drained before timeout").isBefore(deadline);
      Thread.sleep(200);
    }
  }

  private void await(CountDownLatch latch) {
    try {
      latch.await();
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  private long count(String sql) {
    return jdbc.sql(sql).query(Long.class).single();
  }

  private static final String CONSECUTIVE_SAME_CONTENT =
      """
      SELECT count(*) FROM (
        SELECT content_hash, LAG(content_hash) OVER (PARTITION BY product_id ORDER BY version) AS prev
        FROM cdms.product_version) versions
      WHERE content_hash = prev
      """;

  private static final String VERSION_FROM_OLDER_EVENT =
      """
      SELECT count(*) FROM (
        SELECT change_event_id, LAG(change_event_id) OVER (PARTITION BY product_id ORDER BY version) AS prev
        FROM cdms.product_version) versions
      WHERE change_event_id < prev
      """;

  private static final String LATEST_IS_NOT_LAST_ARRIVAL =
      """
      SELECT count(*) FROM cdms.product_latest latest
      JOIN LATERAL (
        SELECT content_hash FROM cdms.change_event event
        WHERE event.product_id = latest.product_id ORDER BY event.id DESC LIMIT 1) last ON true
      WHERE last.content_hash <> latest.content_hash
      """;
}
