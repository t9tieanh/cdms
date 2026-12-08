package com.cdms.service.infrastructure.in.api;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.cdms.service.infrastructure.config.WebhookProperties;

@Component
public class WebhookSignatureVerifier {

  public static final String HEADER = "X-CDMS-Signature";

  private static final String PREFIX = "sha256=";
  private static final String ALGORITHM = "HmacSHA256";

  private final WebhookProperties properties;

  public WebhookSignatureVerifier(WebhookProperties properties) {
    this.properties = properties;
  }

  // an empty secret turns the check off
  public boolean isValid(byte[] body, String signature) {
    if (!StringUtils.hasText(properties.secret())) {
      return true;
    }

    if (signature == null || !signature.startsWith(PREFIX)) {
      return false;
    }

    byte[] expected = HexFormat.of().formatHex(hmac(body)).getBytes(StandardCharsets.US_ASCII);
    byte[] actual = signature.substring(PREFIX.length()).getBytes(StandardCharsets.US_ASCII);

    return MessageDigest.isEqual(expected, actual);
  }

  private byte[] hmac(byte[] body) {
    try {
      Mac mac = Mac.getInstance(ALGORITHM);
      mac.init(new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), ALGORITHM));

      return mac.doFinal(body);
    } catch (NoSuchAlgorithmException | InvalidKeyException failure) {
      throw new IllegalStateException("HMAC-SHA256 is not available", failure);
    }
  }
}
