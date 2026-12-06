package com.cdms.service.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cdms.job-api")
public record JobApiProperties(String username, String password) {}
