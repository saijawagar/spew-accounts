package com.spew.model;

public class JobChange {
    private long id;
    private long jobId;
    private String date; // ISO YYYY-MM-DD
    private long amountDeltaPaise; // positive for increase, negative for reduction
    private String note;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getJobId() { return jobId; }
    public void setJobId(long jobId) { this.jobId = jobId; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public long getAmountDeltaPaise() { return amountDeltaPaise; }
    public void setAmountDeltaPaise(long amountDeltaPaise) { this.amountDeltaPaise = amountDeltaPaise; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
