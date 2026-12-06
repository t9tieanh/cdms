package com.cdms.service.domain.model;

import java.time.Instant;

// lastEventId is the newest inbox id that stored or confirmed this content; older events are stale.
public record ProductLatest(
    int productId,
    int version,
    String contentHash,
    long changeEventId,
    long lastEventId,
    IntakeJob.Source source,
    Instant sourceTs,
    String snapshot) {}
