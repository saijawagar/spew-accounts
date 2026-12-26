package com.spew.model;

import java.util.EnumMap;
import java.util.Map;

/**
 * Computed figures for a Job, matching the spec's exact formulas:
 * - Final amount = Quotation + increases - reductions
 * - Balance to collect = Final amount - payments received
 * - Job profit = Final amount - job costs
 * - Cash position = Payments received - job costs
 */
public class JobSummary {
    private Job job;
    private long changesNetPaise;
    private long paymentsReceivedPaise;
    private long jobCostsPaise;
    private final Map<CostKind, Long> costsByKind = new EnumMap<>(CostKind.class);
    private final Map<PaidFrom, Long> costsBySource = new EnumMap<>(PaidFrom.class);
    private int actualLabourDays;
    private long actualLabourCostPaise;
    private long actualRawMaterialPaise;

    public Job getJob() { return job; }
    public void setJob(Job job) { this.job = job; }
    public long getChangesNetPaise() { return changesNetPaise; }
    public void setChangesNetPaise(long changesNetPaise) { this.changesNetPaise = changesNetPaise; }
    public long getPaymentsReceivedPaise() { return paymentsReceivedPaise; }
    public void setPaymentsReceivedPaise(long paymentsReceivedPaise) { this.paymentsReceivedPaise = paymentsReceivedPaise; }
    public long getJobCostsPaise() { return jobCostsPaise; }
    public void setJobCostsPaise(long jobCostsPaise) { this.jobCostsPaise = jobCostsPaise; }
    public Map<CostKind, Long> getCostsByKind() { return costsByKind; }
    public Map<PaidFrom, Long> getCostsBySource() { return costsBySource; }
    public int getActualLabourDays() { return actualLabourDays; }
    public void setActualLabourDays(int actualLabourDays) { this.actualLabourDays = actualLabourDays; }
    public long getActualLabourCostPaise() { return actualLabourCostPaise; }
    public void setActualLabourCostPaise(long actualLabourCostPaise) { this.actualLabourCostPaise = actualLabourCostPaise; }
    public long getActualRawMaterialPaise() { return actualRawMaterialPaise; }
    public void setActualRawMaterialPaise(long actualRawMaterialPaise) { this.actualRawMaterialPaise = actualRawMaterialPaise; }

    public long getFinalAmountPaise() {
        return job.getQuotedAmountPaise() + changesNetPaise;
    }

    public long getBalanceToCollectPaise() {
        return getFinalAmountPaise() - paymentsReceivedPaise;
    }

    public long getJobProfitPaise() {
        return getFinalAmountPaise() - jobCostsPaise;
    }

    public long getCashPositionPaise() {
        return paymentsReceivedPaise - jobCostsPaise;
    }

    /**
     * Profit warning: when a job's costs reach about 80% of its final amount.
     */
    public boolean isCostWarning80Percent() {
        long finalAmt = getFinalAmountPaise();
        return finalAmt > 0 && (jobCostsPaise * 100L) >= (finalAmt * 80L);
    }
}
