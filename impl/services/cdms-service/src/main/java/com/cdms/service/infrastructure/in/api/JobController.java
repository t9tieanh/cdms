package com.cdms.service.infrastructure.in.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.cdms.service.application.port.in.StartPollUseCase;
import com.cdms.service.domain.model.IntakeJob;
import com.cdms.service.infrastructure.config.SecurityConfig;
import com.cdms.service.infrastructure.in.api.dto.StartJobRequest;
import com.cdms.service.infrastructure.in.api.dto.StartJobResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/jobs")
@SecurityRequirement(name = SecurityConfig.BASIC_AUTH)
public class JobController {

  private final StartPollUseCase startPollUseCase;

  public JobController(StartPollUseCase startPollUseCase) {
    this.startPollUseCase = startPollUseCase;
  }

  @Operation(
      summary = "Start a poll run",
      description =
          "202 with the new job, 200 with the running job when a poll is already in progress,"
              + " 503 when polling is disabled. Only source POLL can be started on demand.")
  @PostMapping
  public ResponseEntity<?> startPoll(@Valid @RequestBody StartJobRequest request) {
    if (request.source() != IntakeJob.Source.POLL) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Only source POLL can be started on demand");
    }

    return switch (startPollUseCase.startPoll()) {
      case StartPollUseCase.PollJobStarted started ->
          ResponseEntity.accepted()
              .body(new StartJobResponse(started.jobId(), IntakeJob.Status.RUNNING));
      case StartPollUseCase.PollJobAlreadyRunning running ->
          ResponseEntity.ok(new StartJobResponse(running.jobId(), IntakeJob.Status.RUNNING));
      case StartPollUseCase.PollingDisabled disabled -> pollDisabled();
    };
  }

  private ResponseEntity<ProblemDetail> pollDisabled() {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Polling is disabled");
    problem.setProperty("error", "POLL_DISABLED");

    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
  }
}
