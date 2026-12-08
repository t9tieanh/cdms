package com.cdms.service.infrastructure.in.api;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.cdms.service.application.port.in.WebhookIntakeUseCase;
import com.cdms.service.application.port.in.WebhookIntakeUseCase.IntakeSummary;
import com.cdms.service.infrastructure.config.SecurityConfig;
import com.cdms.service.infrastructure.config.WebhookProperties;
import com.cdms.service.support.WebhookSignatures;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WebhookController.class)
@Import({
  SecurityConfig.class,
  WebhookSignatureVerifier.class,
  WebhookControllerTest.WebhookTestConfig.class
})
@TestPropertySource(
    properties = {
      "cdms.job-api.username=cron",
      "cdms.job-api.password=secret",
      "cdms.webhook.secret=" + WebhookControllerTest.SECRET,
      "cdms.webhook.max-products=2",
      "cdms.webhook.max-body=1KB"
    })
class WebhookControllerTest {

  static final String SECRET = "test-secret";

  private static final String PRODUCT = "{\"productId\": 1, \"sku\": \"SP1\"}";

  @Autowired private MockMvc mvc;
  @MockitoBean private WebhookIntakeUseCase webhookIntake;

  @EnableConfigurationProperties(WebhookProperties.class)
  @TestConfiguration
  static class WebhookTestConfig {}

  @Test
  void signedEventIsAcceptedWithoutBasicAuth() throws Exception {
    when(webhookIntake.intake(any())).thenReturn(new IntakeSummary(9, 1, 1, 1, 0, 0, List.of()));

    send(event("evt-1", "PRODUCT_CHANGED", "[" + PRODUCT + "]"))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.jobId").value(9))
        .andExpect(jsonPath("$.enqueued").value(1));
  }

  @Test
  void missingOrWrongSignatureIsUnauthorized() throws Exception {
    String body = event("evt-1", "PRODUCT_CHANGED", "[" + PRODUCT + "]");

    mvc.perform(
            post("/api/v1/webhooks/products").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/v1/webhooks/products")
                .header(
                    WebhookSignatureVerifier.HEADER, WebhookSignatures.sign("other", bytes(body)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isUnauthorized());

    verifyNoInteractions(webhookIntake);
  }

  @Test
  void brokenOrIncompleteEventIsBadRequest() throws Exception {
    send("{not json").andExpect(status().isBadRequest());
    send(event("", "PRODUCT_CHANGED", "[" + PRODUCT + "]")).andExpect(status().isBadRequest());
    send(event("x".repeat(181), "PRODUCT_CHANGED", "[" + PRODUCT + "]"))
        .andExpect(status().isBadRequest());
    send(event("evt-1", "ORDER_CHANGED", "[" + PRODUCT + "]")).andExpect(status().isBadRequest());
    send(event("evt-1", "PRODUCT_CHANGED", "[]")).andExpect(status().isBadRequest());
    send("{\"id\": \"evt-1\", \"event\": \"PRODUCT_CHANGED\", \"products\": [" + PRODUCT + "]}")
        .andExpect(status().isBadRequest());

    verifyNoInteractions(webhookIntake);
  }

  @Test
  void tooManyProductsOrTooLargeBodyIsRejected() throws Exception {
    send(event("evt-1", "PRODUCT_CHANGED", "[" + PRODUCT + "," + PRODUCT + "," + PRODUCT + "]"))
        .andExpect(status().isContentTooLarge());
    send(event("x".repeat(2000), "PRODUCT_CHANGED", "[" + PRODUCT + "]"))
        .andExpect(status().isContentTooLarge());

    verifyNoInteractions(webhookIntake);
  }

  @Test
  void databaseDownIsServiceUnavailable() throws Exception {
    when(webhookIntake.intake(any()))
        .thenThrow(new CannotGetJdbcConnectionException("connection refused"));

    send(event("evt-1", "PRODUCT_CHANGED", "[" + PRODUCT + "]"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.error").value("DATABASE_UNAVAILABLE"));
  }

  private ResultActions send(String body) throws Exception {
    return mvc.perform(
        post("/api/v1/webhooks/products")
            .header(WebhookSignatureVerifier.HEADER, WebhookSignatures.sign(SECRET, bytes(body)))
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private static String event(String id, String event, String products) {
    return """
        {"id": "%s", "timestamp": "2026-12-07T10:00:00+07:00", "event": "%s", "products": %s}
        """
        .formatted(id, event, products);
  }

  private static byte[] bytes(String body) {
    return body.getBytes(StandardCharsets.UTF_8);
  }
}
