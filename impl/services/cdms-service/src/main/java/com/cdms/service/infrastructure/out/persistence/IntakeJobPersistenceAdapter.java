package com.cdms.service.infrastructure.out.persistence;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.cdms.service.application.port.out.IntakeJobPort;
import com.cdms.service.domain.model.IntakeJob;

@Component
public class IntakeJobPersistenceAdapter implements IntakeJobPort {

  private final JdbcClient jdbc;

  public IntakeJobPersistenceAdapter(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  // A re-delivered batch (same source and external_ref) reuses its job and counts the delivery.
  @Override
  public long open(IntakeJob.Source source, String externalRef, IntakeJob.Status status) {
    return jdbc.sql(
            """
            INSERT INTO cdms.intake_job (source, external_ref, status)
            VALUES (?, ?, ?)
            ON CONFLICT (source, external_ref) DO UPDATE SET
              delivery_count = cdms.intake_job.delivery_count + 1,
              last_received_at = now()
            RETURNING id
            """)
        .params(source.name(), externalRef, status.name())
        .query(Long.class)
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
  public void finish(long jobId, IntakeJob.Status status) {
    jdbc.sql(
            """
            UPDATE cdms.intake_job
            SET status = ?, finished_at = now()
            WHERE id = ?
            """)
        .params(status.name(), jobId)
        .update();
  }
}
