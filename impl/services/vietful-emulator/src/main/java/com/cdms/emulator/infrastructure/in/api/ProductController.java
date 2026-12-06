package com.cdms.emulator.infrastructure.in.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cdms.emulator.application.model.ProductQuery;
import com.cdms.emulator.application.port.in.ProductQueryUseCase;
import com.cdms.emulator.infrastructure.in.api.dto.ProductDto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/Products")
public class ProductController {

  private final ProductQueryUseCase products;

  public ProductController(ProductQueryUseCase products) {
    this.products = products;
  }

  @GetMapping
  public List<ProductDto> search(
      @RequestParam(name = "PageIndex", defaultValue = "0") @Min(0) int pageIndex,
      @RequestParam(name = "PageSize", defaultValue = "10") @Min(1) @Max(1000) int pageSize) {
    return products.search(new ProductQuery(pageIndex, pageSize)).stream()
        .map(ProductDtoMapper::toDto)
        .toList();
  }
}
