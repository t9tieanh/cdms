package com.cdms.service.infrastructure.in.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.cdms.service.application.port.in.WebhookIntakeUseCase;
import com.cdms.service.application.port.in.WebhookIntakeUseCase.IntakeSummary;
import com.cdms.service.application.port.in.WebhookIntakeUseCase.WebhookEvent;
import com.cdms.service.infrastructure.config.WebhookProperties;
import com.cdms.service.infrastructure.in.api.dto.WebhookRequest;

import io.swagger.v3.oas.annotations.Operation;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/v1/webhooks")
public class WebhookController {

  private static final String PRODUCT_CHANGED = "PRODUCT_CHANGED";
  private static final int MAX_ID_LENGTH = 180;

  private final WebhookIntakeUseCase webhookIntake;
  private final WebhookSignatureVerifier signatureVerifier;
  private final WebhookProperties properties;
  private final JsonMapper jsonMapper;

  public WebhookController(
      WebhookIntakeUseCase webhookIntake,
      WebhookSignatureVerifier signatureVerifier,
      WebhookProperties properties,
      JsonMapper jsonMapper) {
    this.webhookIntake = webhookIntake;
    this.signatureVerifier = signatureVerifier;
    this.properties = properties;
    this.jsonMapper = jsonMapper;
  }

  @Operation(
      summary = "Receive product changes",
      description =
          "202 once the products are durably in the inbox; re-sending the same id creates no new"
              + " event. 400 bad payload, 401 bad signature, 413 too large, 503 database down.")
  @PostMapping(path = "/products", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<IntakeSummary> receiveProducts(
      @RequestBody byte[] body,
      @RequestHeader(name = WebhookSignatureVerifier.HEADER, required = false) String signature) {
    if (body.length > properties.maxBody().toBytes()) {
      throw new ResponseStatusException(
          HttpStatus.CONTENT_TOO_LARGE, "body is larger than " + properties.maxBody());
    }

    if (!signatureVerifier.isValid(body, signature)) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "invalid webhook signature");
    }

    WebhookRequest request = parse(body);

    validate(request);

    WebhookEvent event =
        new WebhookEvent(
            request.id(), request.timestamp().toInstant(), request.event(), request.products());

    return ResponseEntity.accepted().body(webhookIntake.intake(event));
  }

  private WebhookRequest parse(byte[] body) {
    try {
      return jsonMapper.readValue(body, WebhookRequest.class);
    } catch (JacksonException broken) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "body is not a webhook event: " + broken.getOriginalMessage());
    }
  }

  private void validate(WebhookRequest request) {
    if (!StringUtils.hasText(request.id()) || request.id().length() > MAX_ID_LENGTH) {
      throw badRequest("id is required, at most " + MAX_ID_LENGTH + " characters");
    }

    if (request.timestamp() == null) {
      throw badRequest("timestamp is required");
    }

    if (!PRODUCT_CHANGED.equals(request.event())) {
      throw badRequest("event must be " + PRODUCT_CHANGED);
    }

    if (request.products() == null || request.products().isEmpty()) {
      throw badRequest("products must not be empty");
    }

    if (request.products().size() > properties.maxProducts()) {
      throw new ResponseStatusException(
          HttpStatus.CONTENT_TOO_LARGE,
          "at most " + properties.maxProducts() + " products per event");
    }
  }

  private static ResponseStatusException badRequest(String reason) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
  }
}
