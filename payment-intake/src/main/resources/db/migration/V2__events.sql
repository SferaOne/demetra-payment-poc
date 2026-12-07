CREATE TABLE IF NOT EXISTS intake.outbox (
 id UUID PRIMARY KEY, event_type TEXT NOT NULL, aggregate_id UUID NOT NULL,
 payload JSONB NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now(), delivered_at TIMESTAMPTZ
);
