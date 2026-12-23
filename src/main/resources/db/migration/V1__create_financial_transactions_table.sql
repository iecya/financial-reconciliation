CREATE TABLE IF NOT EXISTS financial_transactions (
    financial_transaction_id UUID PRIMARY KEY,
    transaction_reference TEXT NOT NULL UNIQUE CHECK (transaction_reference ~ '[^[:space:]]')
);