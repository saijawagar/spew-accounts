package com.spew.dao;

import com.spew.db.Database;
import com.spew.model.CostKind;
import com.spew.model.Direction;
import com.spew.model.Entry;
import com.spew.model.PaidFrom;
import com.spew.model.Workspace;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class EntryDao {

    public record TodayTotals(long inPaise, long outPaise) {}

    private final Database db;

    public EntryDao(Database db) {
        this.db = db;
    }

    public long insert(Entry e) throws SQLException {
        String sql = """
            INSERT INTO entry (
                date, workspace, party_id, category_id, category_name, cost_kind, job_id,
                account_id, paid_from, direction, amount_paise, reason, workers_count,
                faulty_or_replaced, taken_for_home, general_expense
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindEntry(ps, e);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                long id = keys.getLong(1);
                e.setId(id);
                return id;
            }
        }
    }

    public void update(Entry e) throws SQLException {
        String sql = """
            UPDATE entry SET
                date = ?, workspace = ?, party_id = ?, category_id = ?, category_name = ?,
                cost_kind = ?, job_id = ?, account_id = ?, paid_from = ?, direction = ?,
                amount_paise = ?, reason = ?, workers_count = ?, faulty_or_replaced = ?,
                taken_for_home = ?, general_expense = ?
            WHERE id = ?
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindEntry(ps, e);
            ps.setLong(17, e.getId());
            ps.executeUpdate();
        }
    }

    public void delete(long id) throws SQLException {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM entry WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    public List<Entry> findByWorkspace(Workspace ws) throws SQLException {
        return findByWorkspaceAndRange(ws, null, null);
    }

    public List<Entry> findByWorkspaceAndRange(Workspace ws, String startIso, String endIso) throws SQLException {
        StringBuilder sql = new StringBuilder("""
            SELECT e.id, e.date, e.workspace, e.party_id, COALESCE(p.name, ''), e.category_id,
                   e.category_name, e.cost_kind, e.job_id, COALESCE(j.title, ''),
                   e.account_id, a.name, e.paid_from, e.direction, e.amount_paise,
                   e.reason, e.workers_count, e.faulty_or_replaced, e.taken_for_home, e.general_expense
            FROM entry e
            LEFT JOIN party p ON p.id = e.party_id
            LEFT JOIN job j ON j.id = e.job_id
            JOIN account a ON a.id = e.account_id
            WHERE e.workspace = ?
            """);
        if (startIso != null && !startIso.isBlank()) {
            sql.append(" AND e.date >= ?");
        }
        if (endIso != null && !endIso.isBlank()) {
            sql.append(" AND e.date <= ?");
        }
        sql.append(" ORDER BY e.date DESC, e.id DESC");

        List<Entry> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            ps.setString(idx++, ws.name());
            if (startIso != null && !startIso.isBlank()) {
                ps.setString(idx++, startIso);
            }
            if (endIso != null && !endIso.isBlank()) {
                ps.setString(idx++, endIso);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapEntry(rs));
                }
            }
        }
        return list;
    }

    public List<Entry> findByJob(long jobId) throws SQLException {
        String sql = """
            SELECT e.id, e.date, e.workspace, e.party_id, COALESCE(p.name, ''), e.category_id,
                   e.category_name, e.cost_kind, e.job_id, COALESCE(j.title, ''),
                   e.account_id, a.name, e.paid_from, e.direction, e.amount_paise,
                   e.reason, e.workers_count, e.faulty_or_replaced, e.taken_for_home, e.general_expense
            FROM entry e
            LEFT JOIN party p ON p.id = e.party_id
            LEFT JOIN job j ON j.id = e.job_id
            JOIN account a ON a.id = e.account_id
            WHERE e.job_id = ?
            ORDER BY e.date DESC, e.id DESC
            """;
        List<Entry> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, jobId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapEntry(rs));
                }
            }
        }
        return list;
    }

    public List<Entry> findByParty(long partyId) throws SQLException {
        String sql = """
            SELECT e.id, e.date, e.workspace, e.party_id, COALESCE(p.name, ''), e.category_id,
                   e.category_name, e.cost_kind, e.job_id, COALESCE(j.title, ''),
                   e.account_id, a.name, e.paid_from, e.direction, e.amount_paise,
                   e.reason, e.workers_count, e.faulty_or_replaced, e.taken_for_home, e.general_expense
            FROM entry e
            LEFT JOIN party p ON p.id = e.party_id
            LEFT JOIN job j ON j.id = e.job_id
            JOIN account a ON a.id = e.account_id
            WHERE e.party_id = ?
            ORDER BY e.date DESC, e.id DESC
            """;
        List<Entry> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, partyId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapEntry(rs));
                }
            }
        }
        return list;
    }

    public TodayTotals getDayTotals(Workspace ws, String dateIso) throws SQLException {
        String sql = """
            SELECT
                COALESCE(SUM(CASE WHEN direction = 'IN' THEN amount_paise ELSE 0 END), 0),
                COALESCE(SUM(CASE WHEN direction = 'OUT' THEN amount_paise ELSE 0 END), 0)
            FROM entry
            WHERE workspace = ? AND date = ?
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ws.name());
            ps.setString(2, dateIso);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new TodayTotals(rs.getLong(1), rs.getLong(2));
                }
            }
        }
        return new TodayTotals(0, 0);
    }

    /**
     * Running total of what he paid from his own pocket (PaidFrom.OWN_POCKET).
     */
    public long getOwnPocketTotal(Workspace ws) throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount_paise), 0) FROM entry WHERE workspace = ? AND paid_from = 'OWN_POCKET' AND direction = 'OUT'";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ws.name());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    /**
     * Total Office General Expenses in a date range (never includes Taken for home).
     */
    public long getGeneralExpensesTotal(String startIso, String endIso) throws SQLException {
        String sql = """
            SELECT COALESCE(SUM(amount_paise), 0)
            FROM entry
            WHERE workspace = 'OFFICE'
              AND direction = 'OUT'
              AND general_expense = 1
              AND taken_for_home = 0
              AND date >= ? AND date <= ?
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, startIso);
            ps.setString(2, endIso);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    private void bindEntry(PreparedStatement ps, Entry e) throws SQLException {
        ps.setString(1, e.getDate());
        ps.setString(2, e.getWorkspace().name());
        if (e.getPartyId() == null) ps.setNull(3, Types.INTEGER); else ps.setLong(3, e.getPartyId());
        if (e.getCategoryId() == null) ps.setNull(4, Types.INTEGER); else ps.setLong(4, e.getCategoryId());
        ps.setString(5, e.getCategoryName());
        if (e.getCostKind() == null) ps.setNull(6, Types.VARCHAR); else ps.setString(6, e.getCostKind().name());
        if (e.getJobId() == null) ps.setNull(7, Types.INTEGER); else ps.setLong(7, e.getJobId());
        ps.setLong(8, e.getAccountId());
        ps.setString(9, e.getPaidFrom().name());
        ps.setString(10, e.getDirection().name());
        ps.setLong(11, e.getAmountPaise());
        ps.setString(12, e.getReason() == null ? "" : e.getReason().trim());
        if (e.getWorkersCount() == null) ps.setNull(13, Types.INTEGER); else ps.setInt(13, e.getWorkersCount());
        ps.setInt(14, e.isFaultyOrReplaced() ? 1 : 0);
        ps.setInt(15, e.isTakenForHome() ? 1 : 0);
        ps.setInt(16, e.isGeneralExpense() ? 1 : 0);
    }

    private Entry mapEntry(ResultSet rs) throws SQLException {
        Entry e = new Entry();
        e.setId(rs.getLong(1));
        e.setDate(rs.getString(2));
        e.setWorkspace(Workspace.valueOf(rs.getString(3)));
        long pid = rs.getLong(4);
        e.setPartyId(rs.wasNull() ? null : pid);
        e.setPartyName(rs.getString(5));
        long cid = rs.getLong(6);
        e.setCategoryId(rs.wasNull() ? null : cid);
        e.setCategoryName(rs.getString(7));
        String ck = rs.getString(8);
        e.setCostKind(ck == null ? null : CostKind.valueOf(ck));
        long jid = rs.getLong(9);
        e.setJobId(rs.wasNull() ? null : jid);
        e.setJobTitle(rs.getString(10));
        e.setAccountId(rs.getLong(11));
        e.setAccountName(rs.getString(12));
        e.setPaidFrom(PaidFrom.valueOf(rs.getString(13)));
        e.setDirection(Direction.valueOf(rs.getString(14)));
        e.setAmountPaise(rs.getLong(15));
        e.setReason(rs.getString(16));
        int wc = rs.getInt(17);
        e.setWorkersCount(rs.wasNull() ? null : wc);
        e.setFaultyOrReplaced(rs.getInt(18) == 1);
        e.setTakenForHome(rs.getInt(19) == 1);
        e.setGeneralExpense(rs.getInt(20) == 1);
        return e;
    }
}
