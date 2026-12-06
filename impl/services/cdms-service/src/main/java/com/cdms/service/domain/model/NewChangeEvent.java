package com.cdms.service.domain.model;

import java.time.Instant;

public record NewChangeEvent(
    IntakeJob.Source source,
    String sourceEventId,
    Instant sourceTs,
    Snapshot snapshot,
    long jobId) {

  public static Builder builder() {
    return new Builder();
  }

  public static final class Builder {

    private IntakeJob.Source source;
    private String sourceEventId;
    private Instant sourceTs;
    private Snapshot snapshot;
    private long jobId;

    private Builder() {}

    public Builder source(IntakeJob.Source source) {
      this.source = source;
      return this;
    }

    public Builder sourceEventId(String sourceEventId) {
      this.sourceEventId = sourceEventId;
      return this;
    }

    public Builder sourceTs(Instant sourceTs) {
      this.sourceTs = sourceTs;
      return this;
    }

    public Builder snapshot(Snapshot snapshot) {
      this.snapshot = snapshot;
      return this;
    }

    public Builder jobId(long jobId) {
      this.jobId = jobId;
      return this;
    }

    public NewChangeEvent build() {
      return new NewChangeEvent(source, sourceEventId, sourceTs, snapshot, jobId);
    }
  }
}
