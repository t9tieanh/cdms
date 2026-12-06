package com.cdms.service.domain.model;

import java.time.Instant;

public record ChangeEvent(
    long id,
    IntakeJob.Source source,
    String sourceEventId,
    int productId,
    Instant sourceTs,
    String snapshot,
    String contentHash,
    int attempts,
    long jobId) {

  public enum Status {
    PENDING,
    PROCESSED,
    FAILED
  }
}
