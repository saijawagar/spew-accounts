package com.spew.model;

public class BalanceCorrection {
    private long id;
    private String dateTime; // ISO YYYY-MM-DDTHH:MM:SS
    private long accountId;
    private String accountName;
    private long oldAmountPaise;
    private long newAmountPaise;
    private String note;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getDateTime() { return dateTime; }
    public void setDateTime(String dateTime) { this.dateTime = dateTime; }
    public long getAccountId() { return accountId; }
    public void setAccountId(long accountId) { this.accountId = accountId; }
    public String getAccountName() { return accountName; }
    public void setAccountName(String accountName) { this.accountName = accountName; }
    public long getOldAmountPaise() { return oldAmountPaise; }
    public void setOldAmountPaise(long oldAmountPaise) { this.oldAmountPaise = oldAmountPaise; }
    public long getNewAmountPaise() { return newAmountPaise; }
    public void setNewAmountPaise(long newAmountPaise) { this.newAmountPaise = newAmountPaise; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
