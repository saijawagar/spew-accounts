package com.spew.model;

public class CashCount {
    private long id;
    private String date; // ISO YYYY-MM-DD
    private long accountId;
    private String accountName;
    private long expectedAmountPaise;
    private long countedAmountPaise;
    private String note;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public long getAccountId() { return accountId; }
    public void setAccountId(long accountId) { this.accountId = accountId; }
    public String getAccountName() { return accountName; }
    public void setAccountName(String accountName) { this.accountName = accountName; }
    public long getExpectedAmountPaise() { return expectedAmountPaise; }
    public void setExpectedAmountPaise(long expectedAmountPaise) { this.expectedAmountPaise = expectedAmountPaise; }
    public long getCountedAmountPaise() { return countedAmountPaise; }
    public void setCountedAmountPaise(long countedAmountPaise) { this.countedAmountPaise = countedAmountPaise; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public long getDifferencePaise() {
        return countedAmountPaise - expectedAmountPaise;
    }
}
