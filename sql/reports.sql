-- =============================================================
-- CoreBank analytical queries (PostgreSQL). Also exposed via
-- /api/admin/reports/* (see ReportService.java).
-- =============================================================

-- 1) Running balance per account, recomputed from the ledger with a window function.
--    running_balance should always equal the stored balance_after (a built-in audit check).
SELECT t.account_id,
       t.created_at,
       t.txn_type,
       t.amount,
       SUM(CASE WHEN t.txn_type IN ('WITHDRAWAL','TRANSFER_OUT') THEN -t.amount ELSE t.amount END)
           OVER (PARTITION BY t.account_id ORDER BY t.created_at, t.id
                 ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS running_balance,
       t.balance_after
FROM transactions t
WHERE t.account_id = :account_id
ORDER BY t.created_at, t.id;

-- 1b) Audit: any account whose ledger disagrees with its current balance (should return 0 rows).
SELECT a.account_number, a.balance, COALESCE(l.ledger_balance, 0) AS ledger_balance
FROM accounts a
LEFT JOIN (
    SELECT account_id,
           SUM(CASE WHEN txn_type IN ('WITHDRAWAL','TRANSFER_OUT') THEN -amount ELSE amount END) AS ledger_balance
    FROM transactions GROUP BY account_id
) l ON l.account_id = a.id
WHERE a.balance <> COALESCE(l.ledger_balance, 0);

-- 2) Monthly interest report: interest per account per month, with month total via window over the aggregate.
SELECT EXTRACT(MONTH FROM t.created_at) AS txn_month,
       a.account_number,
       c.full_name,
       SUM(t.amount)                                                             AS interest,
       SUM(SUM(t.amount)) OVER (PARTITION BY EXTRACT(MONTH FROM t.created_at))   AS month_total
FROM transactions t
JOIN accounts  a ON a.id = t.account_id
JOIN customers c ON c.id = a.customer_id
WHERE t.txn_type = 'INTEREST'
  AND EXTRACT(YEAR FROM t.created_at) = :year
GROUP BY EXTRACT(MONTH FROM t.created_at), a.account_number, c.full_name
ORDER BY txn_month, interest DESC;

-- 3) Top-N accounts by transaction volume in the last :days days (ties share a rank).
SELECT *
FROM (
    SELECT a.account_number, c.full_name, a.account_type,
           COUNT(t.id)   AS txn_count,
           SUM(t.amount) AS volume,
           DENSE_RANK() OVER (ORDER BY SUM(t.amount) DESC) AS rnk
    FROM transactions t
    JOIN accounts  a ON a.id = t.account_id
    JOIN customers c ON c.id = a.customer_id
    WHERE t.txn_type <> 'INTEREST'
      AND t.created_at >= NOW() - (:days || ' days')::interval
    GROUP BY a.account_number, c.full_name, a.account_type
) ranked
WHERE rnk <= :n
ORDER BY rnk, account_number;
