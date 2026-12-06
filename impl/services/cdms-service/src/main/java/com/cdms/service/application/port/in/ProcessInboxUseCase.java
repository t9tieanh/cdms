package com.cdms.service.application.port.in;

public interface ProcessInboxUseCase {

  // Returns false when no event is ready, so the caller can wait.
  boolean processNext();
}
