package com.cdms.service.infrastructure.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.cdms.service.application.port.out.IntakeJobPort;
import com.cdms.service.domain.model.IntakeJob;

import tools.jackson.databind.json.JsonMapper;

@Component
public class IntakeJobPersistenceAdapter implements IntakeJobPort {

  private final JdbcClient jdbc;
  private final JsonMapper jsonMapper;

  public IntakeJobPersistenceAdapter(JdbcClient jdbc, JsonMapper jsonMapper) {
    this.jdbc = jdbc;
    this.jsonMapper = jsonMapper;
  }

  @Override
  public OpenedJob open(
      IntakeJob.Source source,
      String externalRef,
      IntakeJob.Status status,
      Map<String, Object> metadata) {
    return jdbc.sql(
            """
            INSERT INTO cdms.intake_job (source, external_ref, status, metadata)
            VALUES (?, ?, ?, ?::jsonb)
            ON CONFLICT (source, external_ref) DO UPDATE SET
              delivery_count = cdms.intake_job.delivery_count + 1,
              last_received_at = now()
            RETURNING id, delivery_count
            """)
        .params(source.name(), externalRef, status.name(), jsonMapper.writeValueAsString(metadata))
        .query((row, rowNumber) -> new OpenedJob(row.getLong("id"), row.getInt("delivery_count")))
        .single();
  }

  @Override
  public void addCounts(long jobId, int total, int enqueued, int invalid) {
    jdbc.sql(
            """
            UPDATE cdms.intake_job
            SET items_total = items_total + ?, items_enqueued = items_enqueued + ?,
                items_invalid = items_invalid + ?
            WHERE id = ?
            """)
        .params(total, enqueued, invalid, jobId)
        .update();
  }

  @Override
  public void finish(long jobId, IntakeJob.Status status, List<String> errors) {
    jdbc.sql(
            """
            UPDATE cdms.intake_job
            SET status = ?, finished_at = now(), errors = errors || to_jsonb(?::text[])
            WHERE id = ?
            """)
        .params(status.name(), errors.toArray(String[]::new), jobId)
        .update();
  }

  @Override
  public Optional<Long> findRunning(IntakeJob.Source source) {
    return jdbc.sql(
            """
            SELECT id FROM cdms.intake_job
            WHERE source = ? AND status = 'RUNNING'
            ORDER BY id DESC
            LIMIT 1
            """)
        .param(source.name())
        .query(Long.class)
        .optional();
  }

  @Override
  public int failRunning(IntakeJob.Source source, String error) {
    return jdbc.sql(
            """
            UPDATE cdms.intake_job
            SET status = 'FAILED', finished_at = now(), errors = errors || jsonb_build_array(?::text)
            WHERE source = ? AND status = 'RUNNING'
            """)
        .params(error, source.name())
        .update();
  }
}
