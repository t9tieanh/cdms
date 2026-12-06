package com.cdms.service.application.port.out;

import java.util.List;
import java.util.Optional;

import com.cdms.service.domain.model.IntakeJob;

public interface IntakeJobPort {

  long open(IntakeJob.Source source, String externalRef, IntakeJob.Status status);

  void addCounts(long jobId, int total, int enqueued, int invalid);

  void finish(long jobId, IntakeJob.Status status, List<String> errors);

  Optional<Long> findRunning(IntakeJob.Source source);

  int failRunning(IntakeJob.Source source, String error);
}
