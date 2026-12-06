package com.cdms.service.infrastructure.out.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import com.cdms.service.application.port.out.ProductStorePort;
import com.cdms.service.domain.model.ChangeEvent;
import com.cdms.service.domain.model.IntakeJob;
import com.cdms.service.domain.model.ProductLatest;

@Component
public class ProductPersistenceAdapter implements ProductStorePort {

  // First key of the two-key advisory lock; other namespaces belong to intake jobs.
  private static final int PRODUCT_LOCK_NAMESPACE = 1;

  private final JdbcClient jdbc;

  public ProductPersistenceAdapter(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void lockProduct(int productId) {
    jdbc.sql("SELECT pg_advisory_xact_lock(?, ?)")
        .params(PRODUCT_LOCK_NAMESPACE, productId)
        .query()
        .listOfRows();
  }

  @Override
  public Optional<ProductLatest> findLatest(int productId) {
    return jdbc.sql(
            """
            SELECT product_id, version, content_hash, change_event_id, last_event_id, source, source_ts,
                   snapshot::text AS snapshot
            FROM cdms.product_latest
            WHERE product_id = ?
            """)
        .param(productId)
        .query(this::toLatest)
        .optional();
  }

  @Override
  public void insertVersion(ChangeEvent event, int version, List<String> changedFields) {
    jdbc.sql(
            """
            INSERT INTO cdms.product_version
              (product_id, version, change_type, changed_fields, content_hash, snapshot, source,
               source_event_id, source_ts, change_event_id)
            VALUES (?, ?, CASE WHEN ? = 1 THEN 'CREATED' ELSE 'UPDATED' END, ?, ?, ?::jsonb, ?, ?, ?, ?)
            """)
        .params(
            event.productId(),
            version,
            version,
            changedFields.toArray(String[]::new),
            event.contentHash(),
            event.snapshot(),
            event.source().name(),
            event.sourceEventId(),
            OffsetDateTime.ofInstant(event.sourceTs(), ZoneOffset.UTC),
            event.id())
        .update();
  }

  @Override
  public void upsertLatest(ChangeEvent event, int version) {
    jdbc.sql(
            """
            INSERT INTO cdms.product_latest
              (product_id, version, content_hash, change_event_id, last_event_id, source, source_ts, snapshot)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb)
            ON CONFLICT (product_id) DO UPDATE SET
              version = EXCLUDED.version,
              content_hash = EXCLUDED.content_hash,
              change_event_id = EXCLUDED.change_event_id,
              last_event_id = EXCLUDED.last_event_id,
              source = EXCLUDED.source,
              source_ts = EXCLUDED.source_ts,
              snapshot = EXCLUDED.snapshot,
              updated_at = now()
            """)
        .params(
            event.productId(),
            version,
            event.contentHash(),
            event.id(),
            event.id(),
            event.source().name(),
            OffsetDateTime.ofInstant(event.sourceTs(), ZoneOffset.UTC),
            event.snapshot())
        .update();
  }

  @Override
  public void advanceLastEvent(int productId, long eventId) {
    jdbc.sql(
            """
            UPDATE cdms.product_latest
            SET last_event_id = GREATEST(last_event_id, ?), updated_at = now()
            WHERE product_id = ?
            """)
        .params(eventId, productId)
        .update();
  }

  private ProductLatest toLatest(ResultSet row, int rowNumber) throws SQLException {
    return new ProductLatest(
        row.getInt("product_id"),
        row.getInt("version"),
        row.getString("content_hash"),
        row.getLong("change_event_id"),
        row.getLong("last_event_id"),
        IntakeJob.Source.valueOf(row.getString("source")),
        row.getObject("source_ts", OffsetDateTime.class).toInstant(),
        row.getString("snapshot"));
  }
}
