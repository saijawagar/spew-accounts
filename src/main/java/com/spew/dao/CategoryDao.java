package com.spew.dao;

import com.spew.db.Database;
import com.spew.model.Category;
import com.spew.model.CostKind;
import com.spew.model.Workspace;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class CategoryDao {

    private final Database db;

    public CategoryDao(Database db) {
        this.db = db;
    }

    public List<Category> findByWorkspace(Workspace ws) throws SQLException {
        List<Category> list = new ArrayList<>();
        String sql = "SELECT id, name, workspace, cost_kind, general_expense FROM category WHERE workspace = ? ORDER BY name COLLATE NOCASE";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ws.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String ck = rs.getString(4);
                    list.add(new Category(
                            rs.getLong(1),
                            rs.getString(2),
                            Workspace.valueOf(rs.getString(3)),
                            ck == null ? null : CostKind.valueOf(ck),
                            rs.getInt(5) == 1
                    ));
                }
            }
        }
        return list;
    }

    public Category findOrCreate(String rawName, Workspace ws) throws SQLException {
        String normalized = normalizeSpelling(rawName);
        try (Connection conn = db.getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, name, workspace, cost_kind, general_expense FROM category WHERE name = ? COLLATE NOCASE AND workspace = ?")) {
                ps.setString(1, normalized);
                ps.setString(2, ws.name());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        String ck = rs.getString(4);
                        return new Category(
                                rs.getLong(1),
                                rs.getString(2),
                                Workspace.valueOf(rs.getString(3)),
                                ck == null ? null : CostKind.valueOf(ck),
                                rs.getInt(5) == 1
                        );
                    }
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO category (name, workspace, cost_kind, general_expense) VALUES (?, ?, NULL, 0)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, normalized);
                ps.setString(2, ws.name());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return new Category(keys.getLong(1), normalized, ws, null, false);
                }
            }
        }
    }

    /**
     * Normalizes common spelling variations from Dad's Excel sheets
     * (e.g. "labur cherges", "labour cheearges" -> "Labour").
     */
    public static String normalizeSpelling(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim().replaceAll("\\s+", " ");
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.contains("labur") || lower.contains("labour") || lower.contains("labor")) {
            if (lower.contains("shop") || lower.contains("helper")) {
                return "Shop labour";
            }
            return "Labour";
        }
        if (lower.contains("raw") && lower.contains("mat")) {
            return "Raw material";
        }
        if (lower.contains("machin") && lower.contains("rent")) {
            return "Machine rent";
        }
        if (lower.contains("transport") || lower.contains("auto") || lower.contains("lorry")) {
            return "Transportation";
        }
        if (lower.equals("fuel") || lower.contains("petrol") || lower.contains("diesel")) {
            return "Fuel";
        }
        if (lower.contains("electric") || lower.contains("eb bill")) {
            return "Electricity";
        }
        if (lower.contains("rent")) {
            return "Shop rent";
        }
        return trimmed;
    }
}
