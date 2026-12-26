package com.spew.dao;

import com.spew.db.Database;
import com.spew.model.SmallWork;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class SmallWorkDao {

    private final Database db;

    public SmallWorkDao(Database db) {
        this.db = db;
    }

    public long insert(SmallWork sw) throws SQLException {
        String sql = """
            INSERT INTO small_work (date, description, amount_received_paise, product_cost_paise, customer_name, account_id)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, sw.getDate());
            ps.setString(2, sw.getDescription().trim());
            ps.setLong(3, sw.getAmountReceivedPaise());
            ps.setLong(4, sw.getProductCostPaise());
            ps.setString(5, sw.getCustomerName() == null ? "" : sw.getCustomerName().trim());
            ps.setLong(6, sw.getAccountId());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                long id = keys.getLong(1);
                sw.setId(id);
                return id;
            }
        }
    }

    public void update(SmallWork sw) throws SQLException {
        String sql = """
            UPDATE small_work SET date = ?, description = ?, amount_received_paise = ?,
                   product_cost_paise = ?, customer_name = ?, account_id = ?
            WHERE id = ?
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, sw.getDate());
            ps.setString(2, sw.getDescription().trim());
            ps.setLong(3, sw.getAmountReceivedPaise());
            ps.setLong(4, sw.getProductCostPaise());
            ps.setString(5, sw.getCustomerName() == null ? "" : sw.getCustomerName().trim());
            ps.setLong(6, sw.getAccountId());
            ps.setLong(7, sw.getId());
            ps.executeUpdate();
        }
    }

    public void delete(long id) throws SQLException {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM small_work WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        }
    }

    public List<SmallWork> findAll() throws SQLException {
        return findByDateRange(null, null);
    }

    public List<SmallWork> findByDateRange(String startIso, String endIso) throws SQLException {
        StringBuilder sql = new StringBuilder("""
            SELECT sw.id, sw.date, sw.description, sw.amount_received_paise,
                   sw.product_cost_paise, sw.customer_name, sw.account_id, a.name
            FROM small_work sw
            JOIN account a ON a.id = sw.account_id
            WHERE 1=1
            """);
        if (startIso != null && !startIso.isBlank()) {
            sql.append(" AND sw.date >= ?");
        }
        if (endIso != null && !endIso.isBlank()) {
            sql.append(" AND sw.date <= ?");
        }
        sql.append(" ORDER BY sw.date DESC, sw.id DESC");

        List<SmallWork> list = new ArrayList<>();
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            if (startIso != null && !startIso.isBlank()) ps.setString(idx++, startIso);
            if (endIso != null && !endIso.isBlank()) ps.setString(idx++, endIso);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    SmallWork sw = new SmallWork();
                    sw.setId(rs.getLong(1));
                    sw.setDate(rs.getString(2));
                    sw.setDescription(rs.getString(3));
                    sw.setAmountReceivedPaise(rs.getLong(4));
                    sw.setProductCostPaise(rs.getLong(5));
                    sw.setCustomerName(rs.getString(6));
                    sw.setAccountId(rs.getLong(7));
                    sw.setAccountName(rs.getString(8));
                    list.add(sw);
                }
            }
        }
        return list;
    }

    public long getSmallWorksProfitTotal(String startIso, String endIso) throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount_received_paise - product_cost_paise), 0) FROM small_work WHERE date >= ? AND date <= ?";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, startIso);
            ps.setString(2, endIso);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }
}
