package com.cdms.service.domain.model;

public record ChangeOutcome(Decision decision, int version, String reason) {

  public enum Decision {
    STORED,
    SKIPPED_DUPLICATE,
    SKIPPED_STALE
  }
}
