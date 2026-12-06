package com.cdms.service.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.cdms.service.domain.model.ChangeEvent;
import com.cdms.service.domain.model.ChangeOutcome;
import com.cdms.service.domain.model.NewChangeEvent;

public interface InboxPort {

  int enqueue(List<NewChangeEvent> events);

  Optional<ChangeEvent> claimNext();

  void markProcessed(long eventId, ChangeOutcome.Decision decision);

  void markFailedAttempt(
      long eventId, int attempts, ChangeEvent.Status status, Instant nextAttemptAt, String error);
}
