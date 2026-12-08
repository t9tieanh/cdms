package com.cdms.service.application.service.poll;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Service;

import com.cdms.service.application.port.in.StartPollUseCase;
import com.cdms.service.application.port.out.IntakeJobPort;
import com.cdms.service.application.port.out.PollLockPort;
import com.cdms.service.application.port.out.PollLockPort.PollLock;
import com.cdms.service.application.service.poll.PollRunner.PollResult;
import com.cdms.service.domain.model.IntakeJob;
import com.cdms.service.infrastructure.config.PollProperties;

@Service
public class PollService implements StartPollUseCase, DisposableBean {

  private static final Logger log = LoggerFactory.getLogger(PollService.class);

  private final IntakeJobPort jobs;
  private final PollLockPort pollLock;
  private final PollRunner pollRunner;
  private final PollProperties properties;
  private final ExecutorService runner = Executors.newVirtualThreadPerTaskExecutor();

  public PollService(
      IntakeJobPort jobs, PollLockPort pollLock, PollRunner pollRunner, PollProperties properties) {
    this.jobs = jobs;
    this.pollLock = pollLock;
    this.pollRunner = pollRunner;
    this.properties = properties;
  }

  @Override
  public synchronized PollStartResult startPoll() {
    if (!properties.enabled()) {
      log.info("Poll start skipped: cdms.poll.enabled=false");
      return new PollingDisabled();
    }

    // Try to acquire the poll lock, which is held for the duration of the poll run. If it is
    // already held, then another poll is running and this request is skipped.
    Optional<PollLock> lock = pollLock.tryLock();

    if (lock.isEmpty()) {
      Long runningJobId = jobs.findRunning(IntakeJob.Source.POLL).orElse(null);
      log.info("Poll start skipped: a poll is already running job={}", runningJobId);
      return new PollJobAlreadyRunning(runningJobId);
    }

    long jobId;

    try {
      jobId = openJob();
      runner.submit(() -> run(jobId, lock.get()));
    } catch (RuntimeException failure) {
      log.warn("Poll could not be started", failure);
      lock.get().close();

      throw failure;
    }

    log.info("Poll started job={}", jobId);

    return new PollJobStarted(jobId);
  }

  @Override
  public void destroy() {
    runner.shutdownNow();
  }

  // the lock is held, so any other RUNNING poll job lost its run to a crash
  private long openJob() {
    int abandoned = jobs.failRunning(IntakeJob.Source.POLL, "abandoned");

    if (abandoned > 0) {
      log.warn("Marked {} abandoned poll job(s) FAILED", abandoned);
    }

    return jobs.open(IntakeJob.Source.POLL, UUID.randomUUID().toString(), IntakeJob.Status.RUNNING);
  }

  private void run(long jobId, PollLock lock) {
    Instant startedAt = Instant.now();

    try (lock) {
      PollResult result = readCatalog(jobId);
      finish(jobId, result, startedAt);
    }
  }

  // PollRunner turns a RuntimeException into a FAILED result; this also covers an Error
  private PollResult readCatalog(long jobId) {
    try {
      return pollRunner.run(jobId);
    } catch (Throwable failure) {
      log.error("Poll crashed job={}", jobId, failure);
      return new PollResult(IntakeJob.Status.FAILED, 0, List.of(failure.toString()));
    }
  }

  private void finish(long jobId, PollResult result, Instant startedAt) {
    try {
      jobs.finish(jobId, result.status(), result.errors());
    } catch (RuntimeException failure) {
      log.error("Poll job could not be closed job={} status={}", jobId, result.status(), failure);
      return;
    }

    log.info(
        "Poll finished job={} status={} pages={} errors={} took={}",
        jobId,
        result.status(),
        result.pages(),
        result.errors().size(),
        Duration.between(startedAt, Instant.now()));
  }
}
