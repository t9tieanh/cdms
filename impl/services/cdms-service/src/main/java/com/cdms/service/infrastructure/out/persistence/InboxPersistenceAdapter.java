package com.cdms.service.infrastructure.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.cdms.service.application.port.out.InboxPort;
import com.cdms.service.domain.model.ChangeEvent;
import com.cdms.service.domain.model.ChangeOutcome;
import com.cdms.service.domain.model.IntakeJob;
import com.cdms.service.domain.model.NewChangeEvent;

@Component
public class InboxPersistenceAdapter implements InboxPort {

  private final JdbcClient jdbc;
  private final JdbcTemplate jdbcTemplate;

  public InboxPersistenceAdapter(JdbcClient jdbc, JdbcTemplate jdbcTemplate) {
    this.jdbc = jdbc;
    this.jdbcTemplate = jdbcTemplate;
  }

  // ON CONFLICT makes a re-delivered (source, source_event_id) a no-op; the result counts new rows
  // only.
  @Override
  public int enqueue(List<NewChangeEvent> events) {
    int[][] counts =
        jdbcTemplate.batchUpdate(
            """
            INSERT INTO cdms.change_event
              (source, source_event_id, product_id, source_ts, snapshot, content_hash, job_id)
            VALUES (?, ?, ?, ?, ?::jsonb, ?, ?)
            ON CONFLICT (source, source_event_id) DO NOTHING
            """,
            events,
            500,
            (ps, event) -> {
              ps.setString(1, event.source().name());
              ps.setString(2, event.sourceEventId());
              ps.setInt(3, event.snapshot().productId());
              ps.setObject(4, OffsetDateTime.ofInstant(event.sourceTs(), ZoneOffset.UTC));
              ps.setString(5, event.snapshot().json());
              ps.setString(6, event.snapshot().contentHash());
              ps.setLong(7, event.jobId());
            });
    return Arrays.stream(counts).flatMapToInt(Arrays::stream).sum();
  }

  @Override
  public Optional<ChangeEvent> claimNext() {
    return jdbc.sql(
            """
            SELECT id, source, source_event_id, product_id, source_ts, snapshot::text AS snapshot,
                   content_hash, attempts, job_id
            FROM cdms.change_event
            WHERE status = 'PENDING' AND next_attempt_at <= now()
            ORDER BY id
            LIMIT 1
            FOR UPDATE SKIP LOCKED
            """)
        .query(this::toEvent)
        .optional();
  }

  @Override
  public void markProcessed(long eventId, ChangeOutcome.Decision decision) {
    jdbc.sql(
            """
            UPDATE cdms.change_event
            SET status = 'PROCESSED', decision = ?, processed_at = now()
            WHERE id = ?
            """)
        .params(decision.name(), eventId)
        .update();
  }

  @Override
  public void markFailedAttempt(
      long eventId, int attempts, ChangeEvent.Status status, Instant nextAttemptAt, String error) {
    jdbc.sql(
            """
            UPDATE cdms.change_event
            SET attempts = ?, status = ?, next_attempt_at = ?, last_error = ?
            WHERE id = ?
            """)
        .params(
            attempts,
            status.name(),
            OffsetDateTime.ofInstant(nextAttemptAt, ZoneOffset.UTC),
            error,
            eventId)
        .update();
  }

  private ChangeEvent toEvent(ResultSet row, int rowNumber) throws SQLException {
    return new ChangeEvent(
        row.getLong("id"),
        IntakeJob.Source.valueOf(row.getString("source")),
        row.getString("source_event_id"),
        row.getInt("product_id"),
        row.getObject("source_ts", OffsetDateTime.class).toInstant(),
        row.getString("snapshot"),
        row.getString("content_hash"),
        row.getInt("attempts"),
        row.getLong("job_id"));
  }
}
