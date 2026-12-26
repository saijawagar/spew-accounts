package com.spew.dao;

import com.spew.db.Database;
import com.spew.model.Account;
import com.spew.model.AccountType;
import com.spew.model.BalanceCorrection;
import com.spew.model.CashCount;
import com.spew.model.Workspace;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class AccountDao {

    private final Database db;

    public AccountDao(Database db) {
        this.db = db;
    }

    public List<Account> findAll() throws SQLException {
        List<Account> list = new ArrayList<>();
        String sql = "SELECT id, workspace, type, name, opening_balance_paise FROM account ORDER BY id";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapAccount(rs));
            }
        }
        return list;
    }

    public Account findByWorkspaceAndType(Workspace ws, AccountType type) throws SQLException {
        String sql = "SELECT id, workspace, type, name, opening_balance_paise FROM account WHERE workspace = ? AND type = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ws.name());
            ps.setString(2, type.name());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapAccount(rs);
                }
            }
        }
        throw new SQLException("Account not found: " + ws + " / " + type);
    }

    public void setOpeningBalance(long accountId, long openingBalancePaise) throws SQLException {
        String sql = "UPDATE account SET opening_balance_paise = ? WHERE id = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, openingBalancePaise);
            ps.setLong(2, accountId);
            ps.executeUpdate();
        }
    }

    /**
     * Calculates the exact current balance from opening balance, entries (excluding OWN_POCKET),
     * small works, and balance corrections. Never stored as a mutable typed field.
     */
    public long getCalculatedBalance(long accountId) throws SQLException {
        return getCalculatedBalanceUpTo(accountId, null);
    }

    public long getCalculatedBalanceUpTo(long accountId, String endDateIso) throws SQLException {
        try (Connection conn = db.getConnection()) {
            long opening = 0;
            try (PreparedStatement ps = conn.prepareStatement("SELECT opening_balance_paise FROM account WHERE id = ?")) {
                ps.setLong(1, accountId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        opening = rs.getLong(1);
                    }
                }
            }

            String entrySql = """
                SELECT COALESCE(SUM(CASE WHEN direction = 'IN' THEN amount_paise ELSE -amount_paise END), 0)
                FROM entry
                WHERE account_id = ? AND paid_from != 'OWN_POCKET'
                """ + (endDateIso != null ? " AND date <= ?" : "");
            long entryNet = 0;
            try (PreparedStatement ps = conn.prepareStatement(entrySql)) {
                ps.setLong(1, accountId);
                if (endDateIso != null) {
                    ps.setString(2, endDateIso);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        entryNet = rs.getLong(1);
                    }
                }
            }

            String swSql = """
                SELECT COALESCE(SUM(amount_received_paise - product_cost_paise), 0)
                FROM small_work
                WHERE account_id = ?
                """ + (endDateIso != null ? " AND date <= ?" : "");
            long swNet = 0;
            try (PreparedStatement ps = conn.prepareStatement(swSql)) {
                ps.setLong(1, accountId);
                if (endDateIso != null) {
                    ps.setString(2, endDateIso);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        swNet = rs.getLong(1);
                    }
                }
            }

            String corrSql = """
                SELECT COALESCE(SUM(new_amount_paise - old_amount_paise), 0)
                FROM balance_correction
                WHERE account_id = ?
                """ + (endDateIso != null ? " AND substr(date_time, 1, 10) <= ?" : "");
            long corrNet = 0;
            try (PreparedStatement ps = conn.prepareStatement(corrSql)) {
                ps.setLong(1, accountId);
                if (endDateIso != null) {
                    ps.setString(2, endDateIso);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        corrNet = rs.getLong(1);
                    }
                }
            }

            return opening + entryNet + swNet + corrNet;
        }
    }

    /**
     * Adds an immutable balance_correction log entry with date & time, old amount, new amount, and note.
     */
    public void addBalanceCorrection(long accountId, long newAmountPaise, String note) throws SQLException {
        long oldAmountPaise = getCalculatedBalance(accountId);
        String sql = "INSERT INTO balance_correction (date_time, account_id, old_amount_paise, new_amount_paise, note) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, LocalDateTime.now().withNano(0).toString());
            ps.setLong(2, accountId);
            ps.setLong(3, oldAmountPaise);
            ps.setLong(4, newAmountPaise);
            ps.setString(5, note == null ? "" : note.trim());
            ps.executeUpdate();
        }
    }

    public List<BalanceCorrection> getBalanceCorrections(Workspace ws) throws SQLException {
        List<BalanceCorrection> list = new ArrayList<>();
        String sql = """
            SELECT bc.id, bc.date_time, bc.account_id, a.name, bc.old_amount_paise, bc.new_amount_paise, bc.note
            FROM balance_correction bc
            JOIN account a ON a.id = bc.account_id
            WHERE a.workspace = ?
            ORDER BY bc.date_time DESC, bc.id DESC
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ws.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BalanceCorrection bc = new BalanceCorrection();
                    bc.setId(rs.getLong(1));
                    bc.setDateTime(rs.getString(2));
                    bc.setAccountId(rs.getLong(3));
                    bc.setAccountName(rs.getString(4));
                    bc.setOldAmountPaise(rs.getLong(5));
                    bc.setNewAmountPaise(rs.getLong(6));
                    bc.setNote(rs.getString(7));
                    list.add(bc);
                }
            }
        }
        return list;
    }

    public void saveCashCount(String dateIso, long accountId, long expectedPaise, long countedPaise, String note) throws SQLException {
        String sql = "INSERT INTO cash_count (date, account_id, expected_amount_paise, counted_amount_paise, note) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, dateIso);
            ps.setLong(2, accountId);
            ps.setLong(3, expectedPaise);
            ps.setLong(4, countedPaise);
            ps.setString(5, note == null ? "" : note.trim());
            ps.executeUpdate();
        }
    }

    public List<CashCount> getCashCounts(Workspace ws) throws SQLException {
        List<CashCount> list = new ArrayList<>();
        String sql = """
            SELECT cc.id, cc.date, cc.account_id, a.name, cc.expected_amount_paise, cc.counted_amount_paise, cc.note
            FROM cash_count cc
            JOIN account a ON a.id = cc.account_id
            WHERE a.workspace = ?
            ORDER BY cc.date DESC, cc.id DESC
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ws.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    CashCount cc = new CashCount();
                    cc.setId(rs.getLong(1));
                    cc.setDate(rs.getString(2));
                    cc.setAccountId(rs.getLong(3));
                    cc.setAccountName(rs.getString(4));
                    cc.setExpectedAmountPaise(rs.getLong(5));
                    cc.setCountedAmountPaise(rs.getLong(6));
                    cc.setNote(rs.getString(7));
                    list.add(cc);
                }
            }
        }
        return list;
    }

    private Account mapAccount(ResultSet rs) throws SQLException {
        return new Account(
                rs.getLong(1),
                Workspace.valueOf(rs.getString(2)),
                AccountType.valueOf(rs.getString(3)),
                rs.getString(4),
                rs.getLong(5)
        );
    }
}
