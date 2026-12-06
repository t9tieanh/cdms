package com.cdms.service.infrastructure.out.persistence;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.stereotype.Component;

import com.cdms.service.application.port.out.PollLockPort;

// the lock sits on its own connection outside the pool, so closing it always releases the lock
@Component
public class PollLockPersistenceAdapter implements PollLockPort {

  private static final Logger log = LoggerFactory.getLogger(PollLockPersistenceAdapter.class);

  private static final String TRY_LOCK = "SELECT pg_try_advisory_lock(2, 0)";

  private final JdbcConnectionDetails connectionDetails;

  public PollLockPersistenceAdapter(JdbcConnectionDetails connectionDetails) {
    this.connectionDetails = connectionDetails;
  }

  @Override
  public Optional<PollLock> tryLock() {
    Connection connection = connect();

    try (Statement statement = connection.createStatement();
        ResultSet result = statement.executeQuery(TRY_LOCK)) {
      result.next();

      if (result.getBoolean(1)) {
        return Optional.of(() -> close(connection));
      }
    } catch (SQLException failure) {
      close(connection);
      throw new DataAccessResourceFailureException("poll lock could not be taken", failure);
    }

    close(connection);

    return Optional.empty();
  }

  private Connection connect() {
    try {
      return DriverManager.getConnection(
          connectionDetails.getJdbcUrl(),
          connectionDetails.getUsername(),
          connectionDetails.getPassword());
    } catch (SQLException failure) {
      throw new DataAccessResourceFailureException("poll lock connection failed", failure);
    }
  }

  private static void close(Connection connection) {
    try {
      connection.close();
    } catch (SQLException failure) {
      log.warn("Poll lock connection could not be closed", failure);
    }
  }
}
