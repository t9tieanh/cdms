package com.cdms.service.application.port.out;

import java.util.Optional;

public interface PollLockPort {

  // empty when a poll run on this or another CDMS instance holds the lock
  Optional<PollLock> tryLock();

  interface PollLock extends AutoCloseable {

    @Override
    void close();
  }
}
