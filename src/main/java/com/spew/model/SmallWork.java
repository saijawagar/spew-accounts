package com.spew.model;

/**
 * Quick jobs of 1-2 hours done with leftover material from jobs already running.
 * Kept apart from the Jobs screen. Profit = amountReceivedPaise - productCostPaise.
 */
public class SmallWork {
    private long id;
    private String date; // ISO YYYY-MM-DD
    private String description; // compulsory short note
    private long amountReceivedPaise; // compulsory
    private long productCostPaise; // optional (0 if none)
    private String customerName; // optional
    private long accountId; // Cash or Bank where received
    private String accountName;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public long getAmountReceivedPaise() { return amountReceivedPaise; }
    public void setAmountReceivedPaise(long amountReceivedPaise) { this.amountReceivedPaise = amountReceivedPaise; }
    public long getProductCostPaise() { return productCostPaise; }
    public void setProductCostPaise(long productCostPaise) { this.productCostPaise = productCostPaise; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public long getAccountId() { return accountId; }
    public void setAccountId(long accountId) { this.accountId = accountId; }
    public String getAccountName() { return accountName; }
    public void setAccountName(String accountName) { this.accountName = accountName; }

    public long getProfitPaise() {
        return amountReceivedPaise - productCostPaise;
    }
}
