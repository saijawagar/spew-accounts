package com.spew.model;

public class Entry {
    private long id;
    private String date; // ISO YYYY-MM-DD
    private Workspace workspace;
    private Long partyId;
    private String partyName;
    private Long categoryId;
    private String categoryName;
    private CostKind costKind; // nullable; used for job costs
    private Long jobId;
    private String jobTitle;
    private long accountId;
    private String accountName;
    private PaidFrom paidFrom;
    private Direction direction;
    private long amountPaise;
    private String reason;
    private Integer workersCount; // optional for labour
    private boolean faultyOrReplaced;
    private boolean takenForHome; // true when money moved from Office to Family (not a business expense)
    private boolean generalExpense; // true for Office General Expenses (not split across jobs)

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public Workspace getWorkspace() { return workspace; }
    public void setWorkspace(Workspace workspace) { this.workspace = workspace; }
    public Long getPartyId() { return partyId; }
    public void setPartyId(Long partyId) { this.partyId = partyId; }
    public String getPartyName() { return partyName; }
    public void setPartyName(String partyName) { this.partyName = partyName; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public CostKind getCostKind() { return costKind; }
    public void setCostKind(CostKind costKind) { this.costKind = costKind; }
    public Long getJobId() { return jobId; }
    public void setJobId(Long jobId) { this.jobId = jobId; }
    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }
    public long getAccountId() { return accountId; }
    public void setAccountId(long accountId) { this.accountId = accountId; }
    public String getAccountName() { return accountName; }
    public void setAccountName(String accountName) { this.accountName = accountName; }
    public PaidFrom getPaidFrom() { return paidFrom; }
    public void setPaidFrom(PaidFrom paidFrom) { this.paidFrom = paidFrom; }
    public Direction getDirection() { return direction; }
    public void setDirection(Direction direction) { this.direction = direction; }
    public long getAmountPaise() { return amountPaise; }
    public void setAmountPaise(long amountPaise) { this.amountPaise = amountPaise; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Integer getWorkersCount() { return workersCount; }
    public void setWorkersCount(Integer workersCount) { this.workersCount = workersCount; }
    public boolean isFaultyOrReplaced() { return faultyOrReplaced; }
    public void setFaultyOrReplaced(boolean faultyOrReplaced) { this.faultyOrReplaced = faultyOrReplaced; }
    public boolean isTakenForHome() { return takenForHome; }
    public void setTakenForHome(boolean takenForHome) { this.takenForHome = takenForHome; }
    public boolean isGeneralExpense() { return generalExpense; }
    public void setGeneralExpense(boolean generalExpense) { this.generalExpense = generalExpense; }
}
