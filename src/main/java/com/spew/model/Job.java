package com.spew.model;

import java.time.LocalDate;

public class Job {
    private long id;
    private long partyId;
    private String partyName;
    private String title;
    private String size;
    private long quotedAmountPaise;
    private int estimatedDays;
    private long estimatedLabourCostPaise;
    private long estimatedMaterialCostPaise;
    private JobStatus status = JobStatus.QUOTED;
    private String startDate;     // ISO YYYY-MM-DD (nullable)
    private String completedDate; // ISO YYYY-MM-DD (nullable; job counts in the month it is finished)
    private String notes;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getPartyId() { return partyId; }
    public void setPartyId(long partyId) { this.partyId = partyId; }
    public String getPartyName() { return partyName; }
    public void setPartyName(String partyName) { this.partyName = partyName; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }
    public long getQuotedAmountPaise() { return quotedAmountPaise; }
    public void setQuotedAmountPaise(long quotedAmountPaise) { this.quotedAmountPaise = quotedAmountPaise; }
    public int getEstimatedDays() { return estimatedDays; }
    public void setEstimatedDays(int estimatedDays) { this.estimatedDays = estimatedDays; }
    public long getEstimatedLabourCostPaise() { return estimatedLabourCostPaise; }
    public void setEstimatedLabourCostPaise(long estimatedLabourCostPaise) { this.estimatedLabourCostPaise = estimatedLabourCostPaise; }
    public long getEstimatedMaterialCostPaise() { return estimatedMaterialCostPaise; }
    public void setEstimatedMaterialCostPaise(long estimatedMaterialCostPaise) { this.estimatedMaterialCostPaise = estimatedMaterialCostPaise; }
    public JobStatus getStatus() { return status; }
    public void setStatus(JobStatus status) { this.status = status; }
    public String getStartDate() { return startDate; }
    public void setStartDate(String startDate) { this.startDate = startDate; }
    public String getCompletedDate() { return completedDate; }
    public void setCompletedDate(String completedDate) { this.completedDate = completedDate; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    /**
     * Returns true if the job is not completed, or was completed within {@code daysAfterCompletion} days of {@code today}.
     */
    public boolean isVisibleWithinDays(int daysAfterCompletion, LocalDate today) {
        if (status != JobStatus.COMPLETED || completedDate == null || completedDate.isBlank()) {
            return true;
        }
        LocalDate done = LocalDate.parse(completedDate);
        return !today.isAfter(done.plusDays(daysAfterCompletion));
    }

    @Override
    public String toString() {
        return partyName != null && !partyName.isBlank() ? title + " (" + partyName + ")" : title;
    }
}
