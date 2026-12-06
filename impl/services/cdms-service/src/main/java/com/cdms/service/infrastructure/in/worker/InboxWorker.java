package com.cdms.service.infrastructure.in.worker;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import com.cdms.service.application.port.in.ProcessInboxUseCase;
import com.cdms.service.infrastructure.config.CoreProperties;

// N virtual threads take events from the inbox one by one and sleep when it is empty or failing.
@Component
@ConditionalOnBooleanProperty("cdms.core.worker-enabled")
public class InboxWorker implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(InboxWorker.class);

  private final ProcessInboxUseCase processInbox;
  private final CoreProperties properties;
  private ExecutorService threads;

  public InboxWorker(ProcessInboxUseCase processInbox, CoreProperties properties) {
    this.processInbox = processInbox;
    this.properties = properties;
  }

  @Override
  public synchronized void start() {
    threads = Executors.newVirtualThreadPerTaskExecutor();

    for (int index = 0; index < properties.workerThreads(); index++) {
      threads.submit(this::processInboxUntilStopped);
    }

    log.info("Inbox worker started threads={}", properties.workerThreads());
  }

  @Override
  public synchronized void stop() {
    threads.shutdownNow();
    threads.close();
    threads = null;

    log.info("Inbox worker stopped");
  }

  @Override
  public synchronized boolean isRunning() {
    return threads != null;
  }

  private void processInboxUntilStopped() {
    while (!Thread.currentThread().isInterrupted()) {
      try {
        if (!processInbox.processNext()) {
          sleep(properties.idleSleep());
        }
      } catch (RuntimeException failure) {
        log.warn("Inbox processing failed, retrying in {}", properties.idleSleep(), failure);
        sleep(properties.idleSleep());
      }
    }
  }

  private void sleep(Duration duration) {
    try {
      Thread.sleep(duration);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }
}
