package com.cdms.service.infrastructure.in.api;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import com.cdms.service.infrastructure.config.WebhookProperties;
import com.cdms.service.support.WebhookSignatures;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookSignatureVerifierTest {

  private static final byte[] BODY = "{\"id\":\"evt-1\"}".getBytes(StandardCharsets.UTF_8);

  @Test
  void emptySecretAcceptsEverything() {
    WebhookSignatureVerifier verifier = verifier("");

    assertThat(verifier.isValid(BODY, null)).isTrue();
  }

  @Test
  void signatureOfTheRawBodyIsAccepted() {
    WebhookSignatureVerifier verifier = verifier("s3cret");

    assertThat(verifier.isValid(BODY, WebhookSignatures.sign("s3cret", BODY))).isTrue();
  }

  @Test
  void missingWrongOrForeignSignatureIsRejected() {
    WebhookSignatureVerifier verifier = verifier("s3cret");

    assertThat(verifier.isValid(BODY, null)).isFalse();
    assertThat(verifier.isValid(BODY, "sha256=00")).isFalse();
    assertThat(verifier.isValid(BODY, WebhookSignatures.sign("other", BODY))).isFalse();
    assertThat(verifier.isValid(BODY, WebhookSignatures.sign("s3cret", BODY).substring(7)))
        .isFalse();
  }

  private static WebhookSignatureVerifier verifier(String secret) {
    return new WebhookSignatureVerifier(
        new WebhookProperties(secret, 100, DataSize.ofMegabytes(1)));
  }
}
