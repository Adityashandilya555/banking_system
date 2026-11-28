CREATE TABLE customers (
    id          BIGSERIAL PRIMARY KEY,
    full_name   VARCHAR(120) NOT NULL,
    email       VARCHAR(160) NOT NULL UNIQUE,
    phone       VARCHAR(20),
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE app_users (
    id            BIGSERIAL PRIMARY KEY,
    username      VARCHAR(60) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20) NOT NULL CHECK (role IN ('CUSTOMER','ADMIN')),
    customer_id   BIGINT REFERENCES customers(id),
    CONSTRAINT chk_customer_link CHECK (role = 'ADMIN' OR customer_id IS NOT NULL)
);

CREATE TABLE accounts (
    id             BIGSERIAL PRIMARY KEY,
    account_number VARCHAR(20) NOT NULL UNIQUE,
    customer_id    BIGINT NOT NULL REFERENCES customers(id),
    account_type   VARCHAR(10) NOT NULL CHECK (account_type IN ('SAVINGS','CURRENT')),
    balance        NUMERIC(19,2) NOT NULL DEFAULT 0,
    interest_rate  NUMERIC(5,2) NOT NULL DEFAULT 0,
    status         VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','FROZEN','CLOSED')),
    opened_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version        BIGINT NOT NULL DEFAULT 0,
    -- core rule: no overdraft, ever
    CONSTRAINT chk_balance_non_negative CHECK (balance >= 0),
    CONSTRAINT chk_rate_range CHECK (interest_rate >= 0 AND interest_rate <= 25)
);
CREATE INDEX idx_accounts_customer ON accounts(customer_id);

CREATE TABLE transactions (
    id               BIGSERIAL PRIMARY KEY,
    account_id       BIGINT NOT NULL REFERENCES accounts(id),
    txn_type         VARCHAR(15) NOT NULL CHECK (txn_type IN ('DEPOSIT','WITHDRAWAL','TRANSFER_IN','TRANSFER_OUT','INTEREST')),
    amount           NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    balance_after    NUMERIC(19,2) NOT NULL CHECK (balance_after >= 0),
    reference        VARCHAR(40) NOT NULL,
    counterparty_acc VARCHAR(20),
    description      VARCHAR(200),
    created_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_txn_account_time ON transactions(account_id, created_at);
CREATE INDEX idx_txn_reference ON transactions(reference);
