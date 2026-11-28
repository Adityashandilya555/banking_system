package com.bank.service;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Analytical SQL. Also available standalone in /sql/reports.sql. */
@Service
public class ReportService {
    private final NamedParameterJdbcTemplate jdbc;
    public ReportService(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Running balance recomputed from the ledger with a window function (cross-checks balance_after). */
    public List<Map<String, Object>> runningBalance(Long accountId) {
        String sql = """
            SELECT t.id, t.created_at, t.txn_type, t.amount, t.reference,
                   SUM(CASE WHEN t.txn_type IN ('WITHDRAWAL','TRANSFER_OUT') THEN -t.amount ELSE t.amount END)
                       OVER (PARTITION BY t.account_id ORDER BY t.created_at, t.id
                             ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS running_balance,
                   t.balance_after
            FROM transactions t
            WHERE t.account_id = :accountId
            ORDER BY t.created_at, t.id
            """;
        return jdbc.queryForList(sql, new MapSqlParameterSource("accountId", accountId));
    }

    /** Interest credited per month, per account, with a monthly grand total. */
    public List<Map<String, Object>> monthlyInterest(int year) {
        String sql = """
            SELECT EXTRACT(MONTH FROM t.created_at) AS txn_month,
                   a.account_number, c.full_name,
                   SUM(t.amount) AS interest,
                   SUM(SUM(t.amount)) OVER (PARTITION BY EXTRACT(MONTH FROM t.created_at)) AS month_total
            FROM transactions t
            JOIN accounts a ON a.id = t.account_id
            JOIN customers c ON c.id = a.customer_id
            WHERE t.txn_type = 'INTEREST' AND EXTRACT(YEAR FROM t.created_at) = :year
            GROUP BY EXTRACT(MONTH FROM t.created_at), a.account_number, c.full_name
            ORDER BY txn_month, interest DESC
            """;
        return jdbc.queryForList(sql, new MapSqlParameterSource("year", year));
    }

    /**
     * Admin dashboard KPIs for the last {@code days} days. A transfer is two ledger rows (out and in), so period
     * activity counts only the TRANSFER_OUT leg: one transfer = one transaction. Interest is reported separately.
     */
    public Map<String, Object> overview(int days) {
        var p = new MapSqlParameterSource()
                .addValue("since", LocalDateTime.now().minusDays(days))
                .addValue("yearStart", LocalDate.now().withDayOfYear(1).atStartOfDay());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", days);
        out.put("moneyHeld", jdbc.queryForObject("SELECT COALESCE(SUM(balance), 0) FROM accounts WHERE status <> 'CLOSED'", p, BigDecimal.class));
        out.put("customers", jdbc.queryForObject("SELECT COUNT(*) FROM customers", p, Long.class));
        out.put("newCustomers", jdbc.queryForObject("SELECT COUNT(*) FROM customers WHERE created_at >= :since", p, Long.class));
        out.put("accountsByStatus", counts("SELECT status AS k, COUNT(*) AS n FROM accounts GROUP BY status", "ACTIVE", "FROZEN", "CLOSED"));
        out.put("accountsByType", counts("SELECT account_type AS k, COUNT(*) AS n FROM accounts GROUP BY account_type", "SAVINGS", "CURRENT"));

        Map<String, Object> period = jdbc.queryForMap("""
            SELECT COUNT(*) AS txn_count,
                   COALESCE(SUM(amount), 0) AS txn_volume,
                   COALESCE(SUM(CASE WHEN txn_type = 'DEPOSIT' THEN amount END), 0) AS money_in,
                   COALESCE(SUM(CASE WHEN txn_type = 'WITHDRAWAL' THEN amount END), 0) AS money_out,
                   COALESCE(SUM(CASE WHEN txn_type = 'TRANSFER_OUT' THEN amount END), 0) AS transfers
            FROM transactions
            WHERE txn_type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER_OUT') AND created_at >= :since
            """, p);
        out.put("txnCount", ((Number) period.get("txn_count")).longValue());
        out.put("txnVolume", period.get("txn_volume"));
        out.put("moneyIn", period.get("money_in"));
        out.put("moneyOut", period.get("money_out"));
        out.put("transfers", period.get("transfers"));
        out.put("interestThisYear", jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE txn_type = 'INTEREST' AND created_at >= :yearStart", p, BigDecimal.class));

        out.put("daily", jdbc.queryForList("""
            SELECT CAST(created_at AS DATE) AS txn_day, txn_type, COUNT(*) AS n, SUM(amount) AS total
            FROM transactions
            WHERE txn_type <> 'TRANSFER_IN' AND created_at >= :since
            GROUP BY CAST(created_at AS DATE), txn_type
            ORDER BY txn_day, txn_type
            """, p).stream().map(r -> Map.of(
                "day", String.valueOf(r.get("txn_day")),   // yyyy-MM-dd from java.sql.Date or LocalDate
                "txnType", r.get("txn_type"),
                "count", ((Number) r.get("n")).longValue(),
                "amount", r.get("total"))).toList());
        return out;
    }

    /** Label -> count, with every expected label present (zero when absent). */
    private Map<String, Long> counts(String sql, String... labels) {
        Map<String, Long> out = new LinkedHashMap<>();
        for (String label : labels) out.put(label, 0L);
        jdbc.queryForList(sql, Map.of()).forEach(r -> out.put(String.valueOf(r.get("k")), ((Number) r.get("n")).longValue()));
        return out;
    }

    /** Top-N accounts by transaction volume (sum of absolute amounts), ranked with DENSE_RANK. */
    public List<Map<String, Object>> topAccounts(int n, int days) {
        String sql = """
            SELECT * FROM (
                SELECT a.account_number, c.full_name, a.account_type,
                       COUNT(t.id) AS txn_count,
                       SUM(t.amount) AS volume,
                       DENSE_RANK() OVER (ORDER BY SUM(t.amount) DESC) AS rnk
                FROM transactions t
                JOIN accounts a ON a.id = t.account_id
                JOIN customers c ON c.id = a.customer_id
                WHERE t.txn_type <> 'INTEREST' AND t.created_at >= :since
                GROUP BY a.account_number, c.full_name, a.account_type
            ) ranked
            WHERE rnk <= :n
            ORDER BY rnk, account_number
            """;
        return jdbc.queryForList(sql, new MapSqlParameterSource()
                .addValue("n", n)
                .addValue("since", java.time.LocalDateTime.now().minusDays(days)));
    }
}
