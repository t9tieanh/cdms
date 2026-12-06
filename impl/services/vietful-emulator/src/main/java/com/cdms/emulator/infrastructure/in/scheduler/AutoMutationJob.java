package com.cdms.emulator.infrastructure.in.scheduler;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.cdms.emulator.application.port.in.CatalogMutationUseCase;
import com.cdms.emulator.infrastructure.config.EmulatorProperties;

@Component
@ConditionalOnBooleanProperty("emulator.auto-mutation.enabled")
public class AutoMutationJob {

  private final CatalogMutationUseCase catalog;
  private final EmulatorProperties properties;

  public AutoMutationJob(CatalogMutationUseCase catalog, EmulatorProperties properties) {
    this.catalog = catalog;
    this.properties = properties;
  }

  @Scheduled(
      initialDelayString = "${emulator.auto-mutation.interval}",
      fixedDelayString = "${emulator.auto-mutation.interval}")
  public void run() {
    catalog.mutate(properties.autoMutation().batchSize());
  }
}
