package com.cdms.service.application.service.webhook;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.cdms.service.application.port.in.ProcessInboxUseCase;
import com.cdms.service.application.port.in.WebhookIntakeUseCase;
import com.cdms.service.application.port.in.WebhookIntakeUseCase.IntakeSummary;
import com.cdms.service.application.port.in.WebhookIntakeUseCase.InvalidItem;
import com.cdms.service.application.port.in.WebhookIntakeUseCase.WebhookEvent;
import com.cdms.service.application.service.snapshot.SnapshotService;
import com.cdms.service.support.PostgresContainerConfig;
import com.cdms.service.support.TestProducts;

import tools.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "cdms.core.worker-enabled=false")
@Import(PostgresContainerConfig.class)
class WebhookIntakeIT {

  private static final Instant SENT_AT = Instant.parse("2026-12-07T03:00:00Z");

  @Autowired private WebhookIntakeUseCase webhookIntake;
  @Autowired private ProcessInboxUseCase processInbox;
  @Autowired private SnapshotService snapshots;
  @Autowired private JdbcClient jdbc;

  @BeforeEach
  void cleanDatabase() {
    jdbc.sql(
            "TRUNCATE cdms.product_version, cdms.product_latest, cdms.change_event, cdms.intake_job"
                + " RESTART IDENTITY CASCADE")
        .update();
  }

  @Test
  void firstDeliveryEnqueuesEveryProductAndTheCoreStoresThem() {
    IntakeSummary summary =
        webhookIntake.intake(
            event("evt-1", TestProducts.product(1, "A", 1000), TestProducts.product(2, "B", 2000)));

    assertThat(summary.deliveryCount()).isEqualTo(1);
    assertThat(summary.received()).isEqualTo(2);
    assertThat(summary.enqueued()).isEqualTo(2);
    assertThat(sourceEventIds()).containsExactly("evt-1:1", "evt-1:2");
    assertThat(
            jdbc.sql("SELECT metadata->>'event' FROM cdms.intake_job WHERE id = ?")
                .param(summary.jobId())
                .query(String.class)
                .single())
        .isEqualTo("PRODUCT_CHANGED");

    processUntilInboxEmpty();

    assertThat(count("SELECT count(*) FROM cdms.product_latest")).isEqualTo(2);
  }

  @Test
  void resendOfTheSameIdCreatesNoNewEvent() {
    WebhookEvent event = event("evt-1", TestProducts.product(1, "A", 1000));

    IntakeSummary first = webhookIntake.intake(event);
    IntakeSummary second = webhookIntake.intake(event);

    assertThat(second.jobId()).isEqualTo(first.jobId());
    assertThat(second.deliveryCount()).isEqualTo(2);
    assertThat(second.enqueued()).isZero();
    assertThat(count("SELECT count(*) FROM cdms.change_event")).isEqualTo(1);
    assertThat(count("SELECT items_enqueued FROM cdms.intake_job")).isEqualTo(1);
  }

  @Test
  void resendWithAnExtraProductEnqueuesOnlyTheNewOne() {
    webhookIntake.intake(event("evt-1", TestProducts.product(1, "A", 1000)));

    IntakeSummary second =
        webhookIntake.intake(
            event("evt-1", TestProducts.product(1, "A", 9999), TestProducts.product(2, "B", 2000)));

    assertThat(second.enqueued()).isEqualTo(1);
    assertThat(sourceEventIds()).containsExactly("evt-1:1", "evt-1:2");
  }

  @Test
  void sameProductTwiceInOneEventKeepsTheLastCopy() {
    IntakeSummary summary =
        webhookIntake.intake(
            event("evt-1", TestProducts.product(1, "A", 1000), TestProducts.product(1, "A", 2000)));

    assertThat(summary.enqueued()).isEqualTo(1);
    assertThat(summary.duplicates()).isEqualTo(1);
    assertThat(jdbc.sql("SELECT content_hash FROM cdms.change_event").query(String.class).single())
        .isEqualTo(snapshots.of(TestProducts.product(1, "A", 2000)).contentHash());
  }

  @Test
  void invalidProductIsSkippedAndReported() {
    IntakeSummary summary =
        webhookIntake.intake(
            event(
                "evt-1",
                TestProducts.product(1, "A", 1000),
                TestProducts.json("{\"sku\": \"NO-ID\"}")));

    assertThat(summary.enqueued()).isEqualTo(1);
    assertThat(summary.invalid()).isEqualTo(1);
    assertThat(summary.invalidItems()).extracting(InvalidItem::index).containsExactly(1);
    assertThat(count("SELECT items_invalid FROM cdms.intake_job")).isEqualTo(1);
  }

  @Test
  void concurrentResendsOfOneIdShareOneJob() throws Exception {
    WebhookEvent event =
        event("evt-1", TestProducts.product(1, "A", 1000), TestProducts.product(2, "B", 2000));
    CountDownLatch start = new CountDownLatch(1);
    List<Future<IntakeSummary>> results = new ArrayList<>();

    try (ExecutorService senders = Executors.newFixedThreadPool(20)) {
      for (int sender = 0; sender < 20; sender++) {
        results.add(
            senders.submit(
                () -> {
                  start.await();
                  return webhookIntake.intake(event);
                }));
      }

      start.countDown();

      for (Future<IntakeSummary> result : results) {
        result.get();
      }
    }

    assertThat(count("SELECT count(*) FROM cdms.intake_job")).isEqualTo(1);
    assertThat(count("SELECT delivery_count FROM cdms.intake_job")).isEqualTo(20);
    assertThat(count("SELECT count(*) FROM cdms.change_event")).isEqualTo(2);
  }

  private static WebhookEvent event(String id, JsonNode... products) {
    return new WebhookEvent(id, SENT_AT, "PRODUCT_CHANGED", List.of(products));
  }

  private List<String> sourceEventIds() {
    return jdbc.sql("SELECT source_event_id FROM cdms.change_event ORDER BY id")
        .query(String.class)
        .list();
  }

  private long count(String sql) {
    return jdbc.sql(sql).query(Long.class).single();
  }

  private void processUntilInboxEmpty() {
    while (processInbox.processNext()) {
      // keep going until the inbox is empty
    }
  }
}
