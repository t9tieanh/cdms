package com.cdms.emulator.infrastructure.in.scheduler;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.cdms.emulator.application.port.in.CatalogMutationUseCase;
import com.cdms.emulator.infrastructure.config.EmulatorProperties;

@Component
public class CatalogBootstrap implements ApplicationRunner {

  private final CatalogMutationUseCase catalog;
  private final EmulatorProperties properties;

  public CatalogBootstrap(CatalogMutationUseCase catalog, EmulatorProperties properties) {
    this.catalog = catalog;
    this.properties = properties;
  }

  @Override
  public void run(ApplicationArguments args) {
    catalog.seed(properties.catalogSize());
  }
}
