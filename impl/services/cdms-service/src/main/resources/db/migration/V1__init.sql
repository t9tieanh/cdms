CREATE SCHEMA IF NOT EXISTS cdms;

CREATE TABLE cdms.intake_job (
  id                bigserial    PRIMARY KEY,
  source            varchar(16)  NOT NULL,
  external_ref      varchar(200) NOT NULL,
  status            varchar(16)  NOT NULL CHECK (status IN ('RECEIVED','RUNNING','SUCCEEDED','FAILED')),
  delivery_count    int          NOT NULL DEFAULT 1,
  items_total       int          NOT NULL DEFAULT 0,
  items_enqueued    int          NOT NULL DEFAULT 0,
  items_invalid     int          NOT NULL DEFAULT 0,
  errors            jsonb        NOT NULL DEFAULT '[]',
  metadata          jsonb        NOT NULL DEFAULT '{}',
  payload           bytea,
  received_at       timestamptz  NOT NULL DEFAULT now(),
  last_received_at  timestamptz  NOT NULL DEFAULT now(),
  finished_at       timestamptz,
  UNIQUE (source, external_ref)
);

CREATE INDEX intake_job_recent_idx ON cdms.intake_job (source, received_at DESC);
CREATE INDEX intake_job_active_idx ON cdms.intake_job (id) WHERE status IN ('RECEIVED','RUNNING');

CREATE TABLE cdms.change_event (
  id               bigserial PRIMARY KEY,
  source           varchar(16)  NOT NULL,
  source_event_id  varchar(200) NOT NULL,
  product_id       integer      NOT NULL,
  source_ts        timestamptz  NOT NULL,
  snapshot         jsonb        NOT NULL,
  content_hash     char(64)     NOT NULL,
  status           varchar(16)  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','PROCESSED','FAILED')),
  decision         varchar(24)  CHECK (decision IN ('STORED','SKIPPED_DUPLICATE','SKIPPED_STALE')),
  attempts         int          NOT NULL DEFAULT 0,
  next_attempt_at  timestamptz  NOT NULL DEFAULT now(),
  last_error       text,
  job_id           bigint       NOT NULL REFERENCES cdms.intake_job(id),
  received_at      timestamptz  NOT NULL DEFAULT now(),
  processed_at     timestamptz,
  UNIQUE (source, source_event_id)
);

CREATE INDEX change_event_pending_idx ON cdms.change_event (next_attempt_at, id) WHERE status = 'PENDING';
CREATE INDEX change_event_product_idx ON cdms.change_event (product_id);
CREATE INDEX change_event_job_idx     ON cdms.change_event (job_id);

CREATE TABLE cdms.product_latest (
  product_id       integer      PRIMARY KEY,
  version          int          NOT NULL,
  content_hash     char(64)     NOT NULL,
  change_event_id  bigint       NOT NULL REFERENCES cdms.change_event(id),
  last_event_id    bigint       NOT NULL,
  source           varchar(16)  NOT NULL,
  source_ts        timestamptz  NOT NULL,
  snapshot         jsonb        NOT NULL,
  updated_at       timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE cdms.product_version (
  id               bigserial PRIMARY KEY,
  product_id       integer      NOT NULL,
  version          int          NOT NULL,
  change_type      varchar(8)   NOT NULL CHECK (change_type IN ('CREATED','UPDATED')),
  changed_fields   text[]       NOT NULL DEFAULT '{}',
  content_hash     char(64)     NOT NULL,
  snapshot         jsonb        NOT NULL,
  source           varchar(16)  NOT NULL,
  source_event_id  varchar(200) NOT NULL,
  source_ts        timestamptz  NOT NULL,
  change_event_id  bigint       NOT NULL UNIQUE REFERENCES cdms.change_event(id),
  stored_at        timestamptz  NOT NULL DEFAULT now(),
  UNIQUE (product_id, version)
);

CREATE INDEX product_version_stored_idx ON cdms.product_version (stored_at);
