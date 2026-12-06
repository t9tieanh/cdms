package com.cdms.service.application.service.poll;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.cdms.service.application.port.in.ProcessInboxUseCase;
import com.cdms.service.application.port.in.StartPollUseCase;
import com.cdms.service.application.port.out.IntakeJobPort;
import com.cdms.service.application.port.out.PollLockPort;
import com.cdms.service.application.port.out.PollLockPort.PollLock;
import com.cdms.service.application.port.out.VietfulProductPort;
import com.cdms.service.domain.model.IntakeJob;
import com.cdms.service.support.PostgresContainerConfig;
import com.cdms.service.support.TestProducts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {"cdms.core.worker-enabled=false", "cdms.poll.page-size=2"})
@Import(PostgresContainerConfig.class)
class PollServiceIT {

  @Autowired private PollService pollService;
  @Autowired private ProcessInboxUseCase processInbox;
  @Autowired private IntakeJobPort jobs;
  @Autowired private PollLockPort pollLock;
  @Autowired private JdbcClient jdbc;
  @MockitoBean private VietfulProductPort vietful;

  @BeforeEach
  void cleanDatabase() {
    jdbc.sql(
            "TRUNCATE cdms.product_version, cdms.product_latest, cdms.change_event, cdms.intake_job"
                + " RESTART IDENTITY CASCADE")
        .update();
  }

  @Test
  void readsEveryPageIntoTheInboxAndTheCoreStoresThem() {
    when(vietful.fetchPage(0, 2))
        .thenReturn(
            List.of(TestProducts.product(1, "A", 1000), TestProducts.product(2, "B", 2000)));
    when(vietful.fetchPage(1, 2))
        .thenReturn(
            List.of(TestProducts.product(3, "C", 3000), TestProducts.product(4, "D", 4000)));
    when(vietful.fetchPage(2, 2)).thenReturn(List.of(TestProducts.product(5, "E", 5000)));

    long jobId = startPoll();
    awaitFinished(jobId);

    assertThat(jobStatus(jobId)).isEqualTo("SUCCEEDED");
    assertThat(count("SELECT items_total FROM cdms.intake_job WHERE id = " + jobId)).isEqualTo(5);
    assertThat(count("SELECT items_enqueued FROM cdms.intake_job WHERE id = " + jobId))
        .isEqualTo(5);
    assertThat(
            jdbc.sql("SELECT source_event_id FROM cdms.change_event ORDER BY id")
                .query(String.class)
                .list())
        .extracting(sourceEventId -> sourceEventId.substring(0, sourceEventId.lastIndexOf(':')))
        .containsExactly(jobId + ":1", jobId + ":2", jobId + ":3", jobId + ":4", jobId + ":5");

    processUntilInboxEmpty();

    assertThat(count("SELECT count(*) FROM cdms.product_latest")).isEqualTo(5);
  }

  @Test
  void shortPageDoesNotEndTheRunUntilAnEmptyPage() {
    when(vietful.fetchPage(0, 2)).thenReturn(List.of(TestProducts.product(1, "A", 1000)));
    when(vietful.fetchPage(1, 2)).thenReturn(List.of(TestProducts.product(2, "B", 2000)));
    when(vietful.fetchPage(2, 2)).thenReturn(List.of());

    long jobId = startPoll();
    awaitFinished(jobId);

    assertThat(jobStatus(jobId)).isEqualTo("SUCCEEDED");
    assertThat(count("SELECT items_enqueued FROM cdms.intake_job WHERE id = " + jobId))
        .isEqualTo(2);
  }

  @Test
  void productSeenOnTwoPagesIsEnqueuedOnce() {
    when(vietful.fetchPage(0, 2))
        .thenReturn(
            List.of(TestProducts.product(1, "A", 1000), TestProducts.product(2, "B", 2000)));
    when(vietful.fetchPage(1, 2)).thenReturn(List.of(TestProducts.product(2, "B", 2000)));

    long jobId = startPoll();
    awaitFinished(jobId);

    assertThat(count("SELECT items_total FROM cdms.intake_job WHERE id = " + jobId)).isEqualTo(3);
    assertThat(count("SELECT items_enqueued FROM cdms.intake_job WHERE id = " + jobId))
        .isEqualTo(2);
    assertThat(count("SELECT count(*) FROM cdms.change_event")).isEqualTo(2);
  }

  @Test
  void changedCopyOfAProductInTheSameRunIsEnqueued() {
    when(vietful.fetchPage(0, 2))
        .thenReturn(
            List.of(TestProducts.product(1, "A", 1000), TestProducts.product(2, "B", 2000)));
    when(vietful.fetchPage(1, 2)).thenReturn(List.of(TestProducts.product(2, "B", 2500)));

    long jobId = startPoll();
    awaitFinished(jobId);

    assertThat(count("SELECT items_enqueued FROM cdms.intake_job WHERE id = " + jobId))
        .isEqualTo(3);
  }

  @Test
  void invalidItemIsSkippedAndCounted() {
    when(vietful.fetchPage(0, 2))
        .thenReturn(
            List.of(TestProducts.product(1, "A", 1000), TestProducts.json("{\"sku\": \"NO-ID\"}")));
    when(vietful.fetchPage(1, 2)).thenReturn(List.of(TestProducts.product(2, "B", 2000)));

    long jobId = startPoll();
    awaitFinished(jobId);

    assertThat(jobStatus(jobId)).isEqualTo("SUCCEEDED");
    assertThat(count("SELECT items_invalid FROM cdms.intake_job WHERE id = " + jobId)).isEqualTo(1);
    assertThat(count("SELECT count(*) FROM cdms.change_event")).isEqualTo(2);
  }

  @Test
  void secondStartWhileRunningReturnsTheRunningJob() throws InterruptedException {
    CountDownLatch release = new CountDownLatch(1);
    when(vietful.fetchPage(anyInt(), anyInt()))
        .thenAnswer(
            invocation -> {
              release.await(10, TimeUnit.SECONDS);
              return List.of();
            });

    long jobId = startPoll();
    StartPollUseCase.PollStartResult second = pollService.startPoll();

    assertThat(second).isEqualTo(new StartPollUseCase.PollJobAlreadyRunning(jobId));
    assertThat(count("SELECT count(*) FROM cdms.intake_job")).isEqualTo(1);

    release.countDown();
    awaitFinished(jobId);

    assertThat(startPoll()).isNotEqualTo(jobId);
  }

  @Test
  void lockHeldByAnotherInstanceBlocksTheStart() {
    try (PollLock otherInstance = awaitLock()) {
      assertThat(pollService.startPoll())
          .isInstanceOf(StartPollUseCase.PollJobAlreadyRunning.class);
    }

    assertThat(count("SELECT count(*) FROM cdms.intake_job")).isEqualTo(0);
  }

  @Test
  void failedFetchFailsTheJob() {
    when(vietful.fetchPage(anyInt(), anyInt()))
        .thenThrow(new IllegalStateException("emulator down"));

    long jobId = startPoll();
    awaitFinished(jobId);

    assertThat(jobStatus(jobId)).isEqualTo("FAILED");
    assertThat(jobErrors(jobId)).contains("emulator down");
  }

  @Test
  void jobLeftRunningIsMarkedAbandoned() {
    long abandonedJobId = jobs.open(IntakeJob.Source.POLL, "crashed-run", IntakeJob.Status.RUNNING);

    long jobId = startPoll();
    awaitFinished(jobId);

    assertThat(jobStatus(abandonedJobId)).isEqualTo("FAILED");
    assertThat(jobErrors(abandonedJobId)).contains("abandoned");
  }

  // the previous run closes its lock a moment after its job leaves RUNNING
  private long startPoll() {
    Instant deadline = Instant.now().plus(Duration.ofSeconds(10));

    while (true) {
      StartPollUseCase.PollStartResult start = pollService.startPoll();

      if (start instanceof StartPollUseCase.PollJobStarted started) {
        return started.jobId();
      }

      assertThat(Instant.now()).as("poll started before timeout").isBefore(deadline);
      sleep();
    }
  }

  private PollLock awaitLock() {
    Instant deadline = Instant.now().plus(Duration.ofSeconds(10));

    while (true) {
      Optional<PollLock> lock = pollLock.tryLock();

      if (lock.isPresent()) {
        return lock.get();
      }

      assertThat(Instant.now()).as("poll lock free before timeout").isBefore(deadline);
      sleep();
    }
  }

  private void awaitFinished(long jobId) {
    Instant deadline = Instant.now().plus(Duration.ofSeconds(10));

    while ("RUNNING".equals(jobStatus(jobId))) {
      assertThat(Instant.now()).as("poll job finished before timeout").isBefore(deadline);
      sleep();
    }
  }

  private String jobStatus(long jobId) {
    return jdbc.sql("SELECT status FROM cdms.intake_job WHERE id = ?")
        .param(jobId)
        .query(String.class)
        .single();
  }

  private String jobErrors(long jobId) {
    return jdbc.sql("SELECT errors::text FROM cdms.intake_job WHERE id = ?")
        .param(jobId)
        .query(String.class)
        .single();
  }

  private long count(String sql) {
    return jdbc.sql(sql).query(Long.class).single();
  }

  private void processUntilInboxEmpty() {
    while (processInbox.processNext()) {
      // keep going until the inbox is empty
    }
  }

  private static void sleep() {
    try {
      Thread.sleep(20);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }
}
