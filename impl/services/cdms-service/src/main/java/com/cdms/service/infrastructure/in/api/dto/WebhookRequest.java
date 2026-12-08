package com.cdms.service.infrastructure.in.api.dto;

import java.time.OffsetDateTime;
import java.util.List;

import tools.jackson.databind.JsonNode;

public record WebhookRequest(
    String id, OffsetDateTime timestamp, String event, List<JsonNode> products) {}
