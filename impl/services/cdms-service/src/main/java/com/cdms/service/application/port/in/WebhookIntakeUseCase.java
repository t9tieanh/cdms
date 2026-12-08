package com.cdms.service.application.port.in;

import java.time.Instant;
import java.util.List;

import tools.jackson.databind.JsonNode;

public interface WebhookIntakeUseCase {

  IntakeSummary intake(WebhookEvent event);

  record WebhookEvent(String id, Instant timestamp, String event, List<JsonNode> products) {}

  record IntakeSummary(
      long jobId,
      int deliveryCount,
      int received,
      int enqueued,
      int duplicates,
      int invalid,
      List<InvalidItem> invalidItems) {}

  record InvalidItem(int index, String error) {}
}
