package com.cdms.emulator.infrastructure.in.api;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"emulator.catalog-size=25", "emulator.auto-mutation.enabled=false"})
@AutoConfigureMockMvc
class EmulatorApiTest {

  @Autowired private MockMvc mvc;

  @AfterEach
  void clearFault() throws Exception {
    mvc.perform(delete("/emulator/fault"));
  }

  @Test
  void pagesThroughCatalogAndReturnsEmptyPastTheEnd() throws Exception {
    mvc.perform(get("/api/v1/Products").param("PageIndex", "0").param("PageSize", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(10)))
        .andExpect(jsonPath("$[0].partnerSKU").isString())
        .andExpect(jsonPath("$[0].isActive").isBoolean())
        .andExpect(jsonPath("$[0].units[0].sellingPrice").isNumber());

    mvc.perform(get("/api/v1/Products").param("PageIndex", "100").param("PageSize", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(0)));
  }

  @Test
  void invalidPageSizeIs400() throws Exception {
    mvc.perform(get("/api/v1/Products").param("PageSize", "0"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
  }

  @Test
  void mutateReturnsGeneratedChanges() throws Exception {
    mvc.perform(post("/emulator/mutate").param("count", "3"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(3)))
        .andExpect(jsonPath("$[0].type").isString())
        .andExpect(jsonPath("$[0].partnerSKU").isString());
  }

  @Test
  void faultSwitchFailsProductsApiOnly() throws Exception {
    mvc.perform(
            put("/emulator/fault")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"errorRate\":1.0,\"delayMs\":0,\"statusCode\":503}"))
        .andExpect(status().isOk());

    mvc.perform(get("/api/v1/Products"))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("EMULATED_FAULT"));
    mvc.perform(post("/emulator/mutate")).andExpect(status().isOk());
  }
}
