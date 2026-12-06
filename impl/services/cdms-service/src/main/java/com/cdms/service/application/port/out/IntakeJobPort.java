package com.cdms.service.application.port.out;

import com.cdms.service.domain.model.IntakeJob;

public interface IntakeJobPort {

  long open(IntakeJob.Source source, String externalRef, IntakeJob.Status status);

  void addCounts(long jobId, int total, int enqueued, int invalid);

  void finish(long jobId, IntakeJob.Status status);
}
