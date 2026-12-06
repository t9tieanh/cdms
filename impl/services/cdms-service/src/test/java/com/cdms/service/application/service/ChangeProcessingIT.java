package com.cdms.service.application.service;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.cdms.service.application.port.in.ProcessInboxUseCase;
import com.cdms.service.application.port.out.InboxPort;
import com.cdms.service.application.port.out.IntakeJobPort;
import com.cdms.service.application.port.out.ProductStorePort;
import com.cdms.service.application.service.snapshot.SnapshotService;
import com.cdms.service.domain.model.IntakeJob;
import com.cdms.service.domain.model.NewChangeEvent;
import com.cdms.service.support.PostgresContainerConfig;
import com.cdms.service.support.TestProducts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;

@SpringBootTest(properties = {"cdms.core.worker-enabled=false", "cdms.core.retry-backoff=0s"})
@Import(PostgresContainerConfig.class)
class ChangeProcessingIT {

  @Autowired private ProcessInboxUseCase processInbox;
  @Autowired private InboxPort inbox;
  @Autowired private IntakeJobPort jobs;
  @Autowired private SnapshotService snapshots;
  @Autowired private JdbcClient jdbc;
  @MockitoSpyBean private ProductStorePort store;

  private long jobId;

  @BeforeEach
  void cleanDatabase() {
    jdbc.sql(
            "TRUNCATE cdms.product_version, cdms.product_latest, cdms.change_event, cdms.intake_job"
                + " RESTART IDENTITY CASCADE")
        .update();
    jobId = jobs.open(IntakeJob.Source.WEBHOOK, "evt-1", IntakeJob.Status.SUCCEEDED);
  }

  @Test
  void reDeliveredEventIsInsertedOnce() {
    List<NewChangeEvent> batch = List.of(event("evt-1:7", 7, "Son", 129000));

    assertThat(inbox.enqueue(batch)).isEqualTo(1);
    assertThat(inbox.enqueue(batch)).isEqualTo(0);
    assertThat(count("SELECT count(*) FROM cdms.change_event")).isEqualTo(1);
    assertThat(jobs.open(IntakeJob.Source.WEBHOOK, "evt-1", IntakeJob.Status.SUCCEEDED))
        .isEqualTo(jobId);
    assertThat(count("SELECT delivery_count FROM cdms.intake_job")).isEqualTo(2);
  }

  @Test
  void storesNewThenChangedAndSkipsDuplicateAndStale() {
    inbox.enqueue(
        List.of(
            event("a", 7, "Son", 129000),
            event("b", 7, "Son", 135000),
            event("c", 7, "Son", 135000)));

    processUntilInboxEmpty();

    assertThat(decisions()).containsExactly("STORED", "STORED", "SKIPPED_DUPLICATE");
    assertThat(
            jdbc.sql("SELECT changed_fields[1] FROM cdms.product_version WHERE version = 2")
                .query(String.class)
                .single())
        .isEqualTo("units");
    assertThat(count("SELECT last_event_id FROM cdms.product_latest")).isEqualTo(3);
  }

  @Test
  void olderEventProcessedLateIsStale() {
    inbox.enqueue(List.of(event("a", 7, "Son", 1000), event("b", 7, "Son", 2000)));

    delay("a");
    processUntilInboxEmpty();
    release("a");
    processUntilInboxEmpty();

    assertThat(decisions()).containsExactly("SKIPPED_STALE", "STORED");
    assertThat(count("SELECT version FROM cdms.product_latest")).isEqualTo(1);
  }

  @Test
  void laterDuplicateMakesAnOlderChangeStale() {
    inbox.enqueue(
        List.of(
            event("a", 7, "Son", 1000), event("b", 7, "Son", 2000), event("c", 7, "Son", 1000)));

    delay("b");
    processUntilInboxEmpty();
    release("b");
    processUntilInboxEmpty();

    assertThat(decisions()).containsExactly("STORED", "SKIPPED_STALE", "SKIPPED_DUPLICATE");
    assertThat(count("SELECT version FROM cdms.product_latest")).isEqualTo(1);
  }

  @Test
  void failureInsideTheTransactionLeavesNoVersionAndIsRetried() {
    doThrow(new IllegalStateException("simulated crash after the version insert"))
        .doCallRealMethod()
        .when(store)
        .upsertLatest(any(), anyInt());

    inbox.enqueue(List.of(event("a", 7, "Son", 129000)));

    assertThat(processInbox.processNext()).isTrue();
    assertThat(count("SELECT count(*) FROM cdms.product_version")).isZero();
    assertThat(count("SELECT attempts FROM cdms.change_event")).isEqualTo(1);
    assertThat(jdbc.sql("SELECT status FROM cdms.change_event").query(String.class).single())
        .isEqualTo("PENDING");

    processUntilInboxEmpty();

    assertThat(decisions()).containsExactly("STORED");
    assertThat(count("SELECT count(*) FROM cdms.product_version")).isEqualTo(1);
  }

  private NewChangeEvent event(String sourceEventId, int productId, String name, long price) {
    return new NewChangeEvent(
        IntakeJob.Source.WEBHOOK,
        sourceEventId,
        Instant.now(),
        snapshots.of(TestProducts.product(productId, name, price)),
        jobId);
  }

  private void delay(String sourceEventId) {
    jdbc.sql(
            "UPDATE cdms.change_event SET next_attempt_at = now() + interval '1 hour'"
                + " WHERE source_event_id = ?")
        .param(sourceEventId)
        .update();
  }

  private void release(String sourceEventId) {
    jdbc.sql("UPDATE cdms.change_event SET next_attempt_at = now() WHERE source_event_id = ?")
        .param(sourceEventId)
        .update();
  }

  private void processUntilInboxEmpty() {
    while (processInbox.processNext()) {
      // keep going until the inbox is empty
    }
  }

  private List<String> decisions() {
    return jdbc.sql("SELECT decision FROM cdms.change_event ORDER BY id")
        .query(String.class)
        .list();
  }

  private long count(String sql) {
    return jdbc.sql(sql).query(Long.class).single();
  }
}
