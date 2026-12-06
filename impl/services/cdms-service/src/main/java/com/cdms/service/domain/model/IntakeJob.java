package com.cdms.service.domain.model;

public record IntakeJob(
    long id,
    Source source,
    String externalRef,
    Status status,
    int deliveryCount,
    int itemsTotal,
    int itemsEnqueued,
    int itemsInvalid) {

  public enum Source {
    POLL,
    WEBHOOK,
    EXCEL
  }

  public enum Status {
    RECEIVED,
    RUNNING,
    SUCCEEDED,
    FAILED
  }
}
