CREATE TABLE wallets (
    id VARCHAR(36) PRIMARY KEY,
    owner_id VARCHAR(255) NOT NULL,
    balance NUMERIC(12,2) NOT NULL
        CHECK (balance >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);


CREATE TABLE wallet_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    wallet_id VARCHAR(36) NOT NULL,
    amount NUMERIC(12,2) NOT NULL
        CHECK (amount > 0),
    type VARCHAR(10) NOT NULL
        CHECK (type IN ('CREDIT', 'DEBIT')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT fk_wallet_transactions_wallet
        FOREIGN KEY (wallet_id)
        REFERENCES wallets(id)
);