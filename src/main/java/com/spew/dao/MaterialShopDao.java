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

/**
 * Tracks raw material shop bills (credit purchases), payments made to each shop,
 * and the remaining balance to be paid.
 */
public class MaterialShopDao {

    public record ShopSummary(long partyId, String shopName, long totalBilledPaise, long totalPaidPaise) {
        public long balanceToPayPaise() {
            return totalBilledPaise - totalPaidPaise;
        }
    }

    public record ShopTx(
            long id,
            String dateIso,
            long partyId,
            String shopName,
            String txType, // BILL or PAYMENT
            long amountPaise,
            String paidFromLabel,
            Long entryId,
            String jobTitle,
            String note
    ) {}

    private final Database db;
    private final EntryDao entryDao;
    private final CategoryDao categoryDao;

    public MaterialShopDao(Database db) {
        this.db = db;
        this.entryDao = new EntryDao(db);
        this.categoryDao = new CategoryDao(db);
    }

    public void addBill(String dateIso, long partyId, long amountPaise, Long jobId, String note) throws SQLException {
        String sql = "INSERT INTO shop_ledger (date, party_id, tx_type, amount_paise, job_id, note) VALUES (?, ?, 'BILL', ?, ?, ?)";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, dateIso);
            ps.setLong(2, partyId);
            ps.setLong(3, amountPaise);
            if (jobId == null) ps.setNull(4, Types.INTEGER); else ps.setLong(4, jobId);
            ps.setString(5, note == null ? "" : note.trim());
            ps.executeUpdate();
        }
    }

    /**
     * Records a payment to a raw material shop and creates a matching OUT entry
     * so Office Cash / Bank / Own Pocket balances stay accurate.
     */
    public void addPayment(String dateIso, long partyId, long amountPaise, PaidFrom paidFrom,
                           long accountId, Long jobId, String note) throws SQLException {
        var cat = categoryDao.findOrCreate("Raw material", Workspace.OFFICE);
        Entry e = new Entry();
        e.setDate(dateIso);
        e.setWorkspace(Workspace.OFFICE);
        e.setPartyId(partyId);
        e.setCategoryId(cat.getId());
        e.setCategoryName(cat.getName());
        e.setCostKind(CostKind.RAW_MATERIAL);
        e.setJobId(jobId);
        e.setAccountId(accountId);
        e.setPaidFrom(paidFrom);
        e.setDirection(Direction.OUT);
        e.setAmountPaise(amountPaise);
        e.setReason("Shop payment" + (note != null && !note.isBlank() ? ": " + note.trim() : ""));
        long entryId = entryDao.insert(e);

        String sql = """
            INSERT INTO shop_ledger (date, party_id, tx_type, amount_paise, paid_from, account_id, entry_id, job_id, note)
            VALUES (?, ?, 'PAYMENT', ?, ?, ?, ?, ?, ?)
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, dateIso);
            ps.setLong(2, partyId);
            ps.setLong(3, amountPaise);
            ps.setString(4, paidFrom.name());
            ps.setLong(5, accountId);
            ps.setLong(6, entryId);
            if (jobId == null) ps.setNull(7, Types.INTEGER); else ps.setLong(7, jobId);
            ps.setString(8, note == null ? "" : note.trim());
            ps.executeUpdate();
        }
    }

    public void deleteTx(long txId, Long entryId) throws SQLException {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM shop_ledger WHERE id = ?")) {
            ps.setLong(1, txId);
            ps.executeUpdate();
        }
        if (entryId != null) {
            entryDao.delete(entryId);
        }
    }

    public List<ShopSummary> getShopSummaries() throws SQLException {
        List<ShopSummary> list = new ArrayList<>();
        String sql = """
            SELECT p.id, p.name,
                   COALESCE(SUM(CASE WHEN sl.tx_type = 'BILL' THEN sl.amount_paise ELSE 0 END), 0),
                   COALESCE(SUM(CASE WHEN sl.tx_type = 'PAYMENT' THEN sl.amount_paise ELSE 0 END), 0)
            FROM party p
            LEFT JOIN shop_ledger sl ON sl.party_id = p.id
            WHERE p.type = 'Supplier' OR sl.id IS NOT NULL
            GROUP BY p.id
            ORDER BY p.name COLLATE NOCASE
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new ShopSummary(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getLong(4)));
            }
        }
        return list;
    }

    public List<ShopTx> getShopTransactions(long partyId) throws SQLException {
        List<ShopTx> list = new ArrayList<>();
        String sql = """
            SELECT sl.id, sl.date, sl.party_id, p.name, sl.tx_type, sl.amount_paise,
                   sl.paid_from, sl.entry_id, COALESCE(j.title, ''), sl.note
            FROM shop_ledger sl
            JOIN party p ON p.id = sl.party_id
            LEFT JOIN job j ON j.id = sl.job_id
            WHERE sl.party_id = ?
            ORDER BY sl.date DESC, sl.id DESC
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, partyId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String pfStr = rs.getString(7);
                    String pfLabel = pfStr == null ? "-" : PaidFrom.valueOf(pfStr).getLabel();
                    long eid = rs.getLong(8);
                    Long entryId = rs.wasNull() ? null : eid;
                    list.add(new ShopTx(
                            rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getString(4),
                            rs.getString(5), rs.getLong(6), pfLabel, entryId, rs.getString(9), rs.getString(10)
                    ));
                }
            }
        }
        return list;
    }
}
