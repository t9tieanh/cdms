package com.cdms.emulator.infrastructure.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.cdms.emulator.infrastructure.out.faker.ProductCatalog;

import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableScheduling
public class EmulatorConfig {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  ProductCatalog productCatalog(EmulatorProperties properties, JsonMapper jsonMapper) {
    return ProductCatalog.load(properties.catalogFile(), jsonMapper);
  }
}
