package com.cdms.emulator.infrastructure.in.api.fault;

import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.cdms.emulator.infrastructure.in.api.dto.ErrorDto;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

@Component
public class FaultInjectionFilter extends OncePerRequestFilter {

  private final FaultSwitch faultSwitch;
  private final JsonMapper jsonMapper;

  public FaultInjectionFilter(FaultSwitch faultSwitch, JsonMapper jsonMapper) {
    this.faultSwitch = faultSwitch;
    this.jsonMapper = jsonMapper;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !request.getRequestURI().startsWith("/api/v1/");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    FaultSettings fault = faultSwitch.get();
    if (fault.delayMs() > 0) {
      sleep(fault.delayMs());
    }

    if (ThreadLocalRandom.current().nextDouble() < fault.errorRate()) {
      response.setStatus(fault.statusCode());
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      jsonMapper.writeValue(
          response.getOutputStream(),
          new ErrorDto("EMULATED_FAULT", "Injected by /emulator/fault"));
      return;
    }

    chain.doFilter(request, response);
  }

  private static void sleep(long millis) throws ServletException {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new ServletException(e);
    }
  }
}
