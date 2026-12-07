CREATE TABLE IF NOT EXISTS gateway.records (
 id UUID PRIMARY KEY,
 correlation_id UUID NOT NULL,
 status VARCHAR(40) NOT NULL,
 payload JSONB NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS records_correlation_idx ON gateway.records(correlation_id);
