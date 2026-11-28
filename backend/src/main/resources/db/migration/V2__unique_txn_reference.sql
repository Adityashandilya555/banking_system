-- One ledger row per (reference, type): a transfer's two legs share a reference but differ in type, and each monthly
-- interest credit has its own INT-yyyyMM-<account> reference, so the database refuses a second credit for the same month.
CREATE UNIQUE INDEX uq_txn_reference_type ON transactions(reference, txn_type);
DROP INDEX idx_txn_reference;
