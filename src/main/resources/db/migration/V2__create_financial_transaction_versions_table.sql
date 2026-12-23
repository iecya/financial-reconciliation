CREATE TYPE financial_transaction_status AS ENUM ('MATCHED', 'UNMATCHED', 'MISSING', 'PENDING', 'MISMATCHED');
CREATE TYPE record_transaction_status AS ENUM ('PENDING', 'COMPLETED');


CREATE TABLE IF NOT EXISTS financial_transaction_versions (
    financial_transaction_id UUID NOT NULL,
    version INTEGER NOT NULL,
    transaction_status financial_transaction_status NOT NULL,
    shop_record_status record_transaction_status,
    shop_record_amount BIGINT,
    shop_record_transaction_date DATE,
    pp_record_status record_transaction_status,
    pp_record_amount BIGINT,
    pp_record_transaction_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT financial_transaction_version_pk PRIMARY KEY (financial_transaction_id, version),
    CONSTRAINT financial_transaction_id_fk FOREIGN KEY (financial_transaction_id) REFERENCES financial_transactions (financial_transaction_id),
    CONSTRAINT chk_financial_transaction_version CHECK (version >= 1),
    CONSTRAINT chk_shop_record CHECK (
        num_nonnulls(shop_record_status, shop_record_amount, shop_record_transaction_date) IN (0, 3)
    ),
    CONSTRAINT chk_pp_record CHECK (
        num_nonnulls(pp_record_status, pp_record_amount, pp_record_transaction_date) IN (0, 3)
    ),
    CONSTRAINT chk_at_least_one_source_record CHECK (
        num_nonnulls(
            shop_record_status,
            shop_record_amount,
            shop_record_transaction_date,
            pp_record_status,
            pp_record_amount,
            pp_record_transaction_date
        ) > 0
    )
);
