package com.cdms.service.infrastructure.in.api.dto;

import com.cdms.service.domain.model.IntakeJob;

import jakarta.validation.constraints.NotNull;

public record StartJobRequest(@NotNull IntakeJob.Source source) {}
