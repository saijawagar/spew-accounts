package com.spew.dao;

import com.spew.db.Database;
import com.spew.model.CostKind;
import com.spew.model.Job;
import com.spew.model.JobChange;
import com.spew.model.JobStatus;
import com.spew.model.JobSummary;
import com.spew.model.PaidFrom;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class JobDao {

    private final Database db;

    public JobDao(Database db) {
        this.db = db;
    }

    public long insert(Job j) throws SQLException {
        String sql = """
            INSERT INTO job (
                party_id, title, size, quoted_amount_paise, estimated_days,
                estimated_labour_cost_paise, estimated_material_cost_paise,
                status, start_date, completed_date, notes
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindJob(ps, j);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                long id = keys.getLong(1);
                j.setId(id);
                return id;
            }
        }
    }

    public void update(Job j) throws SQLException {
        String sql = """
            UPDATE job SET
                party_id = ?, title = ?, size = ?, quoted_amount_paise = ?, estimated_days = ?,
                estimated_labour_cost_paise = ?, estimated_material_cost_paise = ?,
                status = ?, start_date = ?, completed_date = ?, notes = ?
            WHERE id = ?
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindJob(ps, j);
            ps.setLong(12, j.getId());
            ps.executeUpdate();
        }
    }

    public void delete(long jobId) throws SQLException {
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM job WHERE id = ?")) {
            ps.setLong(1, jobId);
            ps.executeUpdate();
        }
    }

    public void addJobChange(JobChange jc) throws SQLException {
        String sql = "INSERT INTO job_change (job_id, date, amount_delta_paise, note) VALUES (?, ?, ?, ?)";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, jc.getJobId());
            ps.setString(2, jc.getDate());
            ps.setLong(3, jc.getAmountDeltaPaise());
            ps.setString(4, jc.getNote() == null ? "" : jc.getNote().trim());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    jc.setId(keys.getLong(1));
                }
            }
        }
    }

    public List<JobChange> getJobChanges(long jobId) throws SQLException {
        List<JobChange> list = new ArrayList<>();
        String sql = "SELECT id, job_id, date, amount_delta_paise, note FROM job_change WHERE job_id = ? ORDER BY date DESC, id DESC";
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, jobId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    JobChange jc = new JobChange();
                    jc.setId(rs.getLong(1));
                    jc.setJobId(rs.getLong(2));
                    jc.setDate(rs.getString(3));
                    jc.setAmountDeltaPaise(rs.getLong(4));
                    jc.setNote(rs.getString(5));
                    list.add(jc);
                }
            }
        }
        return list;
    }

    public List<Job> findAll() throws SQLException {
        List<Job> list = new ArrayList<>();
        String sql = """
            SELECT j.id, j.party_id, p.name, j.title, j.size, j.quoted_amount_paise,
                   j.estimated_days, j.estimated_labour_cost_paise, j.estimated_material_cost_paise,
                   j.status, j.start_date, j.completed_date, j.notes
            FROM job j
            JOIN party p ON p.id = j.party_id
            ORDER BY CASE j.status WHEN 'IN_PROGRESS' THEN 0 WHEN 'QUOTED' THEN 1 ELSE 2 END, j.id DESC
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapJob(rs));
            }
        }
        return list;
    }

    public List<JobSummary> getAllJobSummaries() throws SQLException {
        List<Job> jobs = findAll();
        List<JobSummary> summaries = new ArrayList<>(jobs.size());
        try (Connection conn = db.getConnection()) {
            for (Job j : jobs) {
                summaries.add(buildSummary(conn, j));
            }
        }
        return summaries;
    }

    public JobSummary getJobSummary(long jobId) throws SQLException {
        String sql = """
            SELECT j.id, j.party_id, p.name, j.title, j.size, j.quoted_amount_paise,
                   j.estimated_days, j.estimated_labour_cost_paise, j.estimated_material_cost_paise,
                   j.status, j.start_date, j.completed_date, j.notes
            FROM job j
            JOIN party p ON p.id = j.party_id
            WHERE j.id = ?
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, jobId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return buildSummary(conn, mapJob(rs));
            }
        }
    }

    /**
     * Monthly profit rule: "A job counts in the month it is finished, and an advance
     * for a job not yet started does not count as profit."
     */
    public long getCompletedJobProfitTotal(String startIso, String endIso) throws SQLException {
        long totalProfit = 0L;
        for (JobSummary s : getAllJobSummaries()) {
            Job j = s.getJob();
            if (j.getStatus() == JobStatus.COMPLETED && j.getCompletedDate() != null) {
                String cd = j.getCompletedDate();
                if (cd.compareTo(startIso) >= 0 && cd.compareTo(endIso) <= 0) {
                    totalProfit += s.getJobProfitPaise();
                }
            }
        }
        return totalProfit;
    }

    private JobSummary buildSummary(Connection conn, Job j) throws SQLException {
        JobSummary s = new JobSummary();
        s.setJob(j);

        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COALESCE(SUM(amount_delta_paise), 0) FROM job_change WHERE job_id = ?")) {
            ps.setLong(1, j.getId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    s.setChangesNetPaise(rs.getLong(1));
                }
            }
        }

        String entrySql = """
            SELECT direction, cost_kind, paid_from, amount_paise, workers_count
            FROM entry
            WHERE job_id = ?
            """;
        long payments = 0;
        long totalCosts = 0;
        int labourDays = 0;
        long labourCost = 0;
        long rawMat = 0;

        try (PreparedStatement ps = conn.prepareStatement(entrySql)) {
            ps.setLong(1, j.getId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String dir = rs.getString(1);
                    String ckStr = rs.getString(2);
                    String pfStr = rs.getString(3);
                    long amt = rs.getLong(4);

                    if ("IN".equals(dir)) {
                        payments += amt;
                    } else {
                        totalCosts += amt;
                        CostKind ck = ckStr != null ? CostKind.valueOf(ckStr) : CostKind.MISCELLANEOUS;
                        s.getCostsByKind().merge(ck, amt, Long::sum);

                        PaidFrom pf = PaidFrom.valueOf(pfStr);
                        s.getCostsBySource().merge(pf, amt, Long::sum);

                        if (ck == CostKind.LABOUR) {
                            labourDays++;
                            labourCost += amt;
                        } else if (ck == CostKind.RAW_MATERIAL) {
                            rawMat += amt;
                        }
                    }
                }
            }
        }
        s.setPaymentsReceivedPaise(payments);
        s.setJobCostsPaise(totalCosts);
        s.setActualLabourDays(labourDays);
        s.setActualLabourCostPaise(labourCost);
        s.setActualRawMaterialPaise(rawMat);
        return s;
    }

    private void bindJob(PreparedStatement ps, Job j) throws SQLException {
        ps.setLong(1, j.getPartyId());
        ps.setString(2, j.getTitle().trim());
        ps.setString(3, j.getSize() == null ? "" : j.getSize().trim());
        ps.setLong(4, j.getQuotedAmountPaise());
        ps.setInt(5, j.getEstimatedDays());
        ps.setLong(6, j.getEstimatedLabourCostPaise());
        ps.setLong(7, j.getEstimatedMaterialCostPaise());
        ps.setString(8, j.getStatus().name());
        ps.setString(9, j.getStartDate());
        ps.setString(10, j.getCompletedDate());
        ps.setString(11, j.getNotes() == null ? "" : j.getNotes().trim());
    }

    private Job mapJob(ResultSet rs) throws SQLException {
        Job j = new Job();
        j.setId(rs.getLong(1));
        j.setPartyId(rs.getLong(2));
        j.setPartyName(rs.getString(3));
        j.setTitle(rs.getString(4));
        j.setSize(rs.getString(5));
        j.setQuotedAmountPaise(rs.getLong(6));
        j.setEstimatedDays(rs.getInt(7));
        j.setEstimatedLabourCostPaise(rs.getLong(8));
        j.setEstimatedMaterialCostPaise(rs.getLong(9));
        j.setStatus(JobStatus.valueOf(rs.getString(10)));
        j.setStartDate(rs.getString(11));
        j.setCompletedDate(rs.getString(12));
        j.setNotes(rs.getString(13));
        return j;
    }
}
