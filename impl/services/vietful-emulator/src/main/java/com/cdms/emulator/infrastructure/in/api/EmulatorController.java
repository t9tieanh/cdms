package com.cdms.emulator.infrastructure.in.api;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cdms.emulator.application.port.in.CatalogMutationUseCase;
import com.cdms.emulator.infrastructure.in.api.dto.ProductChangeDto;
import com.cdms.emulator.infrastructure.in.api.fault.FaultSettings;
import com.cdms.emulator.infrastructure.in.api.fault.FaultSwitch;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/emulator")
public class EmulatorController {

  private final CatalogMutationUseCase catalog;
  private final FaultSwitch faultSwitch;

  public EmulatorController(CatalogMutationUseCase catalog, FaultSwitch faultSwitch) {
    this.catalog = catalog;
    this.faultSwitch = faultSwitch;
  }

  @PostMapping("/mutate")
  public List<ProductChangeDto> mutate(
      @RequestParam(defaultValue = "1") @Min(1) @Max(10_000) int count) {
    return catalog.mutate(count).stream().map(ProductDtoMapper::toDto).toList();
  }

  @PutMapping("/fault")
  public FaultSettings setFault(@Valid @RequestBody FaultSettings settings) {
    faultSwitch.set(settings);
    return settings;
  }

  @DeleteMapping("/fault")
  public FaultSettings clearFault() {
    faultSwitch.set(FaultSettings.NONE);
    return FaultSettings.NONE;
  }
}
