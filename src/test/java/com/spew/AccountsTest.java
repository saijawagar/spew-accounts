package com.spew;

import com.spew.dao.AccountDao;
import com.spew.dao.CategoryDao;
import com.spew.dao.EntryDao;
import com.spew.dao.JobDao;
import com.spew.dao.MaterialShopDao;
import com.spew.dao.PartyDao;
import com.spew.dao.SmallWorkDao;
import com.spew.db.Database;
import com.spew.model.Account;
import com.spew.model.AccountType;
import com.spew.model.CostKind;
import com.spew.model.Direction;
import com.spew.model.Entry;
import com.spew.model.Job;
import com.spew.model.JobChange;
import com.spew.model.JobStatus;
import com.spew.model.JobSummary;
import com.spew.model.PaidFrom;
import com.spew.model.Party;
import com.spew.model.SmallWork;
import com.spew.model.Workspace;
import com.spew.service.BackupService;
import com.spew.service.BillPdfService;
import com.spew.service.ReportService;
import com.spew.util.Dates;
import com.spew.util.Money;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class AccountsTest {

    @Test
    void testMoneyAndDates() {
        assertEquals(125050L, Money.parsePaise("1,250.50"));
        assertEquals("₹1,25,000.00", Money.format(12500000L));
        assertEquals("2026-12-03", Dates.toIso("03/12/2026"));
        assertEquals("03/12/2026", Dates.toDisplay("2026-12-03"));
        assertEquals("Labour", CategoryDao.normalizeSpelling("labur cherges"));
        assertEquals("Labour", CategoryDao.normalizeSpelling("labour cheearges"));
    }

    @Test
    void testFullWorkflowCalculationsAndExports(@TempDir Path tempDir) throws Exception {
        Database db = new Database(tempDir);
        db.initialize();

        AccountDao accountDao = new AccountDao(db);
        PartyDao partyDao = new PartyDao(db);
        CategoryDao categoryDao = new CategoryDao(db);
        JobDao jobDao = new JobDao(db);
        EntryDao entryDao = new EntryDao(db);
        SmallWorkDao smallWorkDao = new SmallWorkDao(db);

        Account officeCash = accountDao.findByWorkspaceAndType(Workspace.OFFICE, AccountType.CASH);
        accountDao.setOpeningBalance(officeCash.getId(), Money.parsePaise("10000")); // ₹10,000

        Party customer = partyDao.findOrCreate("Dhillip Shed", "Customer");

        // Create a job: Quoted ₹50,000
        Job job = new Job();
        job.setPartyId(customer.getId());
        job.setTitle("Shed Welding");
        job.setQuotedAmountPaise(Money.parsePaise("50000"));
        job.setEstimatedLabourCostPaise(Money.parsePaise("5000"));
        job.setEstimatedMaterialCostPaise(Money.parsePaise("35000"));
        job.setStatus(JobStatus.IN_PROGRESS);
        job.setStartDate("2026-12-01");
        jobDao.insert(job);

        // Design change: +₹5,000 => Final amount = ₹55,000
        JobChange jc = new JobChange();
        jc.setJobId(job.getId());
        jc.setDate("2026-12-05");
        jc.setAmountDeltaPaise(Money.parsePaise("5000"));
        jc.setNote("Extra truss");
        jobDao.addJobChange(jc);

        // Customer payment: ₹20,000 into Cash => Balance to collect = ₹35,000
        Entry pay = new Entry();
        pay.setDate("2026-12-02");
        pay.setWorkspace(Workspace.OFFICE);
        pay.setPartyId(customer.getId());
        pay.setCategoryName("Customer payment");
        pay.setJobId(job.getId());
        pay.setAccountId(officeCash.getId());
        pay.setPaidFrom(PaidFrom.CASH_IN_HAND);
        pay.setDirection(Direction.IN);
        pay.setAmountPaise(Money.parsePaise("20000"));
        entryDao.insert(pay);

        // Job spend: Labour ₹4,000 from Cash + Raw material ₹40,000 from Own Pocket (total cost ₹44,000 = 80% of 55,000!)
        Entry lab = new Entry();
        lab.setDate("2026-12-03");
        lab.setWorkspace(Workspace.OFFICE);
        lab.setCategoryName("Labour");
        lab.setCostKind(CostKind.LABOUR);
        lab.setJobId(job.getId());
        lab.setAccountId(officeCash.getId());
        lab.setPaidFrom(PaidFrom.CASH_IN_HAND);
        lab.setDirection(Direction.OUT);
        lab.setAmountPaise(Money.parsePaise("4000"));
        lab.setWorkersCount(4);
        entryDao.insert(lab);

        Entry raw = new Entry();
        raw.setDate("2026-12-04");
        raw.setWorkspace(Workspace.OFFICE);
        raw.setCategoryName("Raw material");
        raw.setCostKind(CostKind.RAW_MATERIAL);
        raw.setJobId(job.getId());
        raw.setAccountId(officeCash.getId());
        raw.setPaidFrom(PaidFrom.OWN_POCKET);
        raw.setDirection(Direction.OUT);
        raw.setAmountPaise(Money.parsePaise("40000"));
        entryDao.insert(raw);

        JobSummary summary = jobDao.getJobSummary(job.getId());
        assertEquals(Money.parsePaise("55000"), summary.getFinalAmountPaise());
        assertEquals(Money.parsePaise("35000"), summary.getBalanceToCollectPaise());
        assertEquals(Money.parsePaise("44000"), summary.getJobCostsPaise());
        assertEquals(Money.parsePaise("11000"), summary.getJobProfitPaise());
        assertEquals(Money.parsePaise("-24000"), summary.getCashPositionPaise());
        assertEquals(Money.parsePaise("4000"), summary.getActualLabourCostPaise());
        assertTrue(summary.isCostWarning80Percent());

        // Own pocket should be ₹40,000; Cash should be 10,000 + 20,000 - 4,000 = ₹26,000
        assertEquals(Money.parsePaise("40000"), entryDao.getOwnPocketTotal(Workspace.OFFICE));
        assertEquals(Money.parsePaise("26000"), accountDao.getCalculatedBalance(officeCash.getId()));
        assertEquals(1, partyDao.getMoneyToCollect().size());
        assertEquals(Money.parsePaise("35000"), partyDao.getMoneyToCollect().get(0).balancePaise());

        // Complete the job + add a Small Work (₹1,500 - ₹300 = ₹1,200) + General Expense (₹2,000)
        job.setStatus(JobStatus.COMPLETED);
        job.setCompletedDate("2026-12-20");
        jobDao.update(job);

        SmallWork sw = new SmallWork();
        sw.setDate("2026-12-10");
        sw.setDescription("Gate hinge weld");
        sw.setAmountReceivedPaise(Money.parsePaise("1500"));
        sw.setProductCostPaise(Money.parsePaise("300"));
        sw.setAccountId(officeCash.getId());
        smallWorkDao.insert(sw);

        Entry gen = new Entry();
        gen.setDate("2026-12-15");
        gen.setWorkspace(Workspace.OFFICE);
        gen.setCategoryName("Electricity");
        gen.setAccountId(officeCash.getId());
        gen.setPaidFrom(PaidFrom.CASH_IN_HAND);
        gen.setDirection(Direction.OUT);
        gen.setAmountPaise(Money.parsePaise("2000"));
        gen.setGeneralExpense(true);
        entryDao.insert(gen);

        // Monthly profit = 11,000 (job) + 1,200 (small work) - 2,000 (general) = ₹10,200
        ReportService reportService = new ReportService(db);
        ReportService.ReportData rep = reportService.generate(Workspace.OFFICE, "2026-12-01", "2026-12-31");
        assertEquals(Money.parsePaise("10200"), rep.monthlyProfitPaise());

        Path pdf = tempDir.resolve("report.pdf");
        Path xlsx = tempDir.resolve("report.xlsx");
        reportService.exportPdf(rep, pdf);
        reportService.exportExcel(rep, xlsx);
        assertTrue(Files.size(pdf) > 0);
        assertTrue(Files.size(xlsx) > 0);

        BackupService backupService = new BackupService(db);
        Path backup = backupService.createBackup();
        assertTrue(Files.exists(backup));
        assertTrue(Files.size(backup) > 0);

        BillPdfService billPdfService = new BillPdfService(db);
        assertEquals("Rupees Fifty Five Thousand Only", BillPdfService.toIndianWords(5500000L));
        BillPdfService.BillRequest qReq = new BillPdfService.BillRequest(
                "QUOTATION", "Q-01", "2026-12-26", customer.getId(), "Dhillip Shed", "9876543210", job.getId(),
                java.util.List.of(new BillPdfService.LineItem("Shed Welding Work", 5500000L))
        );
        long billId = billPdfService.saveToDatabase(qReq);
        assertTrue(billId > 0);
        Path qPdf = tempDir.resolve("quotation.pdf");
        billPdfService.generatePdf(qReq, qPdf);
        assertTrue(Files.size(qPdf) > 0);

        BillPdfService.BillRequest bReq = new BillPdfService.BillRequest(
                "BILL", "B-01", "2026-12-26", customer.getId(), "Dhillip Shed", "9876543210", job.getId(),
                java.util.List.of(new BillPdfService.LineItem("Shed Welding Work", 5500000L))
        );
        long bId = billPdfService.saveToDatabase(bReq);
        BillPdfService.BillRequest updatedBReq = new BillPdfService.BillRequest(
                "BILL", "B-01", "2026-12-26", customer.getId(), "Dhillip Shed", "9876543210", job.getId(),
                java.util.List.of(
                        new BillPdfService.LineItem("Shed Welding Work", 5500000L),
                        new BillPdfService.LineItem("Extra Paint", 250000L)
                )
        );
        billPdfService.updateInDatabase(bId, updatedBReq);
        BillPdfService.BillRequest reloaded = billPdfService.loadBill(bId);
        assertEquals(2, reloaded.items().size());
        assertEquals(5750000L, reloaded.items().stream().mapToLong(BillPdfService.LineItem::amountPaise).sum());

        Path bPdf = tempDir.resolve("bill.pdf");
        billPdfService.generatePdf(reloaded, bPdf);
        assertTrue(Files.size(bPdf) > 0);

        // Completed job visibility: 2 days for Day Book, 7 days for Bill generation
        assertTrue(job.isVisibleWithinDays(2, java.time.LocalDate.of(2026, 12, 22)));
        assertFalse(job.isVisibleWithinDays(2, java.time.LocalDate.of(2026, 12, 23)));
        assertTrue(job.isVisibleWithinDays(7, java.time.LocalDate.of(2026, 12, 27)));
        assertFalse(job.isVisibleWithinDays(7, java.time.LocalDate.of(2026, 12, 28)));

        // Raw Material Shop ledger: ₹10,000 bill, ₹4,000 paid => ₹6,000 balance to pay
        MaterialShopDao shopDao = new MaterialShopDao(db);
        Party shop = partyDao.findOrCreate("Lakshmi Steels", "Supplier");
        shopDao.addBill("2026-12-26", shop.getId(), Money.parsePaise("10000"), null, "Inv 42");
        shopDao.addPayment("2026-12-27", shop.getId(), Money.parsePaise("4000"), PaidFrom.CASH_IN_HAND, officeCash.getId(), null, "Part pay");
        var shopSummaries = shopDao.getShopSummaries();
        assertEquals(1, shopSummaries.size());
        assertEquals(Money.parsePaise("4000"), shopSummaries.get(0).totalPaidPaise());
        assertEquals(Money.parsePaise("6000"), shopSummaries.get(0).balanceToPayPaise());
    }
}
