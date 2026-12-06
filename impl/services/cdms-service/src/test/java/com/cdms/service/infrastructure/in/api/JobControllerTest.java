package com.cdms.service.infrastructure.in.api;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.cdms.service.application.port.in.StartPollUseCase;
import com.cdms.service.infrastructure.config.SecurityConfig;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(JobController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {"cdms.job-api.username=cron", "cdms.job-api.password=secret"})
class JobControllerTest {

  private static final String POLL_BODY = "{\"source\": \"POLL\"}";

  @Autowired private MockMvc mvc;
  @MockitoBean private StartPollUseCase startPoll;

  @Test
  void newPollIsAccepted() throws Exception {
    when(startPoll.startPoll()).thenReturn(new StartPollUseCase.PollJobStarted(7));

    startJob("{\"source\": \"POLL\"}")
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.jobId").value(7))
        .andExpect(jsonPath("$.status").value("RUNNING"));
  }

  @Test
  void runningPollIsReturnedWithOk() throws Exception {
    when(startPoll.startPoll()).thenReturn(new StartPollUseCase.PollJobAlreadyRunning(5L));

    startJob("{\"source\": \"POLL\"}")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.jobId").value(5))
        .andExpect(jsonPath("$.status").value("RUNNING"));
  }

  @Test
  void disabledPollIsServiceUnavailable() throws Exception {
    when(startPoll.startPoll()).thenReturn(new StartPollUseCase.PollingDisabled());

    startJob("{\"source\": \"POLL\"}")
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.error").value("POLL_DISABLED"));
  }

  @Test
  void pushSourcesAndMissingSourceAreBadRequests() throws Exception {
    startJob("{\"source\": \"WEBHOOK\"}").andExpect(status().isBadRequest());
    startJob("{\"source\": \"EXCEL\"}").andExpect(status().isBadRequest());
    startJob("{}").andExpect(status().isBadRequest());
    startJob("{\"source\": \"FTP\"}").andExpect(status().isBadRequest());

    verifyNoInteractions(startPoll);
  }

  @Test
  void missingOrWrongCredentialsAreUnauthorized() throws Exception {
    mvc.perform(post("/api/v1/jobs").contentType(MediaType.APPLICATION_JSON).content(POLL_BODY))
        .andExpect(status().isUnauthorized());
    startJob(POLL_BODY, basicAuth("cron", "wrong")).andExpect(status().isUnauthorized());

    verifyNoInteractions(startPoll);
  }

  private ResultActions startJob(String body) throws Exception {
    return startJob(body, basicAuth("cron", "secret"));
  }

  private ResultActions startJob(String body, String authorization) throws Exception {
    return mvc.perform(
        post("/api/v1/jobs")
            .header(HttpHeaders.AUTHORIZATION, authorization)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private static String basicAuth(String username, String password) {
    String credentials = username + ":" + password;

    return "Basic "
        + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
  }
}
