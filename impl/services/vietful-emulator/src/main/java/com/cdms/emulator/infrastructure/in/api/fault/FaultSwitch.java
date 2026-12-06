package com.cdms.emulator.infrastructure.in.api.fault;

import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Component;

@Component
public class FaultSwitch {

  private final AtomicReference<FaultSettings> current = new AtomicReference<>(FaultSettings.NONE);

  public FaultSettings get() {
    return current.get();
  }

  public void set(FaultSettings settings) {
    current.set(settings);
  }
}
