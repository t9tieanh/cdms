package com.cdms.service.domain.model;

import java.time.Instant;

public record NewChangeEvent(
    IntakeJob.Source source,
    String sourceEventId,
    Instant sourceTs,
    Snapshot snapshot,
    long jobId) {}
