package com.cdms.service.infrastructure.in.api.dto;

import com.cdms.service.domain.model.IntakeJob;

public record StartJobResponse(Long jobId, IntakeJob.Status status) {}
