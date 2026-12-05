
-- Optimistic locking version
ALTER TABLE wallets
ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- Store completed idempotent requests and their original responses
CREATE TABLE idempotency_records (
    wallet_id VARCHAR(36) NOT NULL,
    idempotency_key VARCHAR(255) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    response_owner_id VARCHAR(255) NOT NULL,
    response_balance NUMERIC(12,2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    PRIMARY KEY (wallet_id, idempotency_key),

    CONSTRAINT fk_idempotency_wallet
        FOREIGN KEY (wallet_id) REFERENCES wallets(id)
);

-- Record Kafka event IDs already processed by this consumer
CREATE TABLE processed_events (
    event_id VARCHAR(36) PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_processed_events_time
ON processed_events(processed_at);
