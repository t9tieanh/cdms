package com.cdms.service.application.port.in;

public interface StartPollUseCase {

  // Starts one poll run in the background unless one is already running.
  PollStartResult startPoll();

  sealed interface PollStartResult {}

  record PollJobStarted(long jobId) implements PollStartResult {}

  // jobId is null while another instance has the lock but has not opened its job yet
  record PollJobAlreadyRunning(Long jobId) implements PollStartResult {}

  record PollingDisabled() implements PollStartResult {}
}
