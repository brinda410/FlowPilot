-- ============================================
-- FLOWPILOT: TRANSACTIONAL OUTBOX
-- Migration: V2
-- ============================================

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,

    aggregate_type VARCHAR(100) NOT NULL,

    aggregate_id VARCHAR(100) NOT NULL,

    event_type VARCHAR(150) NOT NULL,

    payload TEXT NOT NULL,

    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    attempt_count INTEGER NOT NULL DEFAULT 0,

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    next_attempt_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    published_at TIMESTAMP,

    locked_until TIMESTAMP,

    last_error VARCHAR(2000),

    CONSTRAINT chk_outbox_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'PUBLISHED', 'FAILED')),

    CONSTRAINT chk_outbox_attempt_count
        CHECK (attempt_count >= 0)
);

-- Efficiently find pending events.
CREATE INDEX idx_outbox_pending
    ON outbox_events(status, next_attempt_at, created_at);

-- Efficiently find events belonging to an aggregate.
CREATE INDEX idx_outbox_aggregate
    ON outbox_events(aggregate_type, aggregate_id);

-- Efficiently recover abandoned processing events.
CREATE INDEX idx_outbox_locked
    ON outbox_events(status, locked_until);