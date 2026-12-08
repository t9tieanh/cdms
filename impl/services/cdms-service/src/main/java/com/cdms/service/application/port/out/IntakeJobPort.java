package com.cdms.service.application.port.out;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.cdms.service.domain.model.IntakeJob;

public interface IntakeJobPort {

  // a re-delivery of the same source and externalRef reuses the job and bumps deliveryCount
  OpenedJob open(
      IntakeJob.Source source,
      String externalRef,
      IntakeJob.Status status,
      Map<String, Object> metadata);

  default long open(IntakeJob.Source source, String externalRef, IntakeJob.Status status) {
    return open(source, externalRef, status, Map.of()).id();
  }

  void addCounts(long jobId, int total, int enqueued, int invalid);

  void finish(long jobId, IntakeJob.Status status, List<String> errors);

  Optional<Long> findRunning(IntakeJob.Source source);

  int failRunning(IntakeJob.Source source, String error);

  record OpenedJob(long id, int deliveryCount) {}
}
