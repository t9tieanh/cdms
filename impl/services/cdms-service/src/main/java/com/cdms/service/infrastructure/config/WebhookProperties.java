package com.cdms.service.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties(prefix = "cdms.webhook")
public record WebhookProperties(String secret, int maxProducts, DataSize maxBody) {}
