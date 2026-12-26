package com.spew.dao;

import com.spew.db.Database;
import com.spew.model.Party;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class PartyDao {

    public record ReceivableItem(long jobId, long partyId, String partyName, String jobTitle, long balancePaise, String sinceDateIso) {}

    private final Database db;

    public PartyDao(Database db) {
        this.db = db;
    }

    public List<Party> findAll() throws SQLException {
        List<Party> list = new ArrayList<>();
        String sql = "SELECT id, name, type, phone FROM party ORDER BY name COLLATE NOCASE";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new Party(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)));
            }
        }
        return list;
    }

    public Party findOrCreate(String name, String defaultType) throws SQLException {
        if (name == null || name.isBlank()) {
            return null;
        }
        String trimmed = name.trim();
        try (Connection conn = db.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT id, name, type, phone FROM party WHERE name = ? COLLATE NOCASE")) {
                ps.setString(1, trimmed);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return new Party(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4));
                    }
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO party (name, type, phone) VALUES (?, ?, '')",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, trimmed);
                ps.setString(2, defaultType == null ? "Customer" : defaultType);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return new Party(keys.getLong(1), trimmed, defaultType == null ? "Customer" : defaultType, "");
                }
            }
        }
    }

    public void update(Party party) throws SQLException {
        String sql = "UPDATE party SET name = ?, type = ?, phone = ? WHERE id = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, party.getName().trim());
            ps.setString(2, party.getType());
            ps.setString(3, party.getPhone() == null ? "" : party.getPhone().trim());
            ps.setLong(4, party.getId());
            ps.executeUpdate();
        }
    }

    /**
     * Money to collect: each customer who still owes money, how much, and since when.
     */
    public List<ReceivableItem> getMoneyToCollect() throws SQLException {
        List<ReceivableItem> list = new ArrayList<>();
        String sql = """
            SELECT * FROM (
                SELECT
                    j.id,
                    p.id,
                    p.name,
                    j.title,
                    (j.quoted_amount_paise
                        + COALESCE((SELECT SUM(jc.amount_delta_paise) FROM job_change jc WHERE jc.job_id = j.id), 0)
                        - COALESCE((SELECT SUM(e.amount_paise) FROM entry e WHERE e.job_id = j.id AND e.direction = 'IN'), 0)
                    ) AS balance_paise,
                    COALESCE(j.completed_date, j.start_date, (SELECT MIN(e2.date) FROM entry e2 WHERE e2.job_id = j.id), '') AS since_date
                FROM job j
                JOIN party p ON p.id = j.party_id
                WHERE j.status != 'QUOTED'
            )
            WHERE balance_paise > 0
            ORDER BY since_date ASC, name COLLATE NOCASE
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new ReceivableItem(
                        rs.getLong(1),
                        rs.getLong(2),
                        rs.getString(3),
                        rs.getString(4),
                        rs.getLong(5),
                        rs.getString(6)
                ));
            }
        }
        return list;
    }
}
