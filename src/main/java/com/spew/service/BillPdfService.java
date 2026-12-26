package com.spew.service;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.spew.db.Database;
import com.spew.util.Dates;
import com.spew.util.Money;

import java.awt.Color;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates Quotation and Bill PDFs matching the sample designs on pages 5-6 of the spec:
 * - S.No, Description, Amount columns with no horizontal row lines and TOTAL at the bottom
 * - Quotation is titled "QUOTATION"; Bill has no title word
 * - Shop address, mobile numbers, Udyam number, and Canara Bank details; no costs or profit shown
 */
public class BillPdfService {

    public record LineItem(String description, long amountPaise) {}

    public record BillRequest(
            String kind, // "QUOTATION" or "BILL"
            String number,
            String dateIso,
            Long partyId,
            String customerName,
            String customerPhone,
            Long jobId,
            List<LineItem> items
    ) {}

    private static final Color NAVY = new Color(20, 42, 76);
    private static final Color ORANGE = new Color(195, 95, 25);
    private static final Color MUTED = new Color(100, 108, 120);
    private static final Color LIGHT_BG = new Color(246, 248, 251);
    private static final Color BORDER = new Color(195, 202, 212);

    private final Database db;

    public BillPdfService(Database db) {
        this.db = db;
    }

    public long saveToDatabase(BillRequest req) throws SQLException {
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                long billId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO bill (number, date, party_id, job_id, kind) VALUES (?, ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, req.number());
                    ps.setString(2, req.dateIso());
                    if (req.partyId() == null) ps.setNull(3, Types.INTEGER); else ps.setLong(3, req.partyId());
                    if (req.jobId() == null) ps.setNull(4, Types.INTEGER); else ps.setLong(4, req.jobId());
                    ps.setString(5, req.kind());
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        keys.next();
                        billId = keys.getLong(1);
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO bill_item (bill_id, description, quantity, rate_paise) VALUES (?, ?, 1, ?)")) {
                    for (LineItem item : req.items()) {
                        ps.setLong(1, billId);
                        ps.setString(2, item.description());
                        ps.setLong(3, item.amountPaise());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                conn.commit();
                return billId;
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }
    }

    public BillRequest loadBill(long billId) throws SQLException {
        String sql = """
            SELECT b.kind, b.number, b.date, b.party_id, COALESCE(p.name, ''), COALESCE(p.phone, ''), b.job_id
            FROM bill b
            LEFT JOIN party p ON p.id = b.party_id
            WHERE b.id = ?
            """;
        try (Connection conn = db.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, billId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Bill not found: " + billId);
                }
                String kind = rs.getString(1);
                String number = rs.getString(2);
                String dateIso = rs.getString(3);
                long pid = rs.getLong(4);
                Long partyId = rs.wasNull() ? null : pid;
                String custName = rs.getString(5);
                String custPhone = rs.getString(6);
                long jid = rs.getLong(7);
                Long jobId = rs.wasNull() ? null : jid;

                List<LineItem> items = new ArrayList<>();
                try (PreparedStatement ips = conn.prepareStatement(
                        "SELECT description, rate_paise FROM bill_item WHERE bill_id = ? ORDER BY id")) {
                    ips.setLong(1, billId);
                    try (ResultSet irs = ips.executeQuery()) {
                        while (irs.next()) {
                            items.add(new LineItem(irs.getString(1), irs.getLong(2)));
                        }
                    }
                }
                return new BillRequest(kind, number, dateIso, partyId, custName, custPhone, jobId, items);
            }
        }
    }

    public void updateInDatabase(long billId, BillRequest req) throws SQLException {
        try (Connection conn = db.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE bill SET number = ?, date = ?, party_id = ?, job_id = ?, kind = ? WHERE id = ?")) {
                    ps.setString(1, req.number());
                    ps.setString(2, req.dateIso());
                    if (req.partyId() == null) ps.setNull(3, Types.INTEGER); else ps.setLong(3, req.partyId());
                    if (req.jobId() == null) ps.setNull(4, Types.INTEGER); else ps.setLong(4, req.jobId());
                    ps.setString(5, req.kind());
                    ps.setLong(6, billId);
                    ps.executeUpdate();
                }
                try (PreparedStatement del = conn.prepareStatement("DELETE FROM bill_item WHERE bill_id = ?")) {
                    del.setLong(1, billId);
                    del.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO bill_item (bill_id, description, quantity, rate_paise) VALUES (?, ?, 1, ?)")) {
                    for (LineItem item : req.items()) {
                        ps.setLong(1, billId);
                        ps.setString(2, item.description());
                        ps.setLong(3, item.amountPaise());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }
    }

    public void generatePdf(BillRequest req, Path outputPath) throws IOException {
        Document doc = new Document(PageSize.A4, 42, 42, 32, 32);
        try (FileOutputStream fos = new FileOutputStream(outputPath.toFile())) {
            PdfWriter writer = PdfWriter.getInstance(doc, fos);
            doc.open();

            Font smallMuted = new Font(Font.HELVETICA, 8, Font.NORMAL, MUTED);
            Font companyNavy = new Font(Font.HELVETICA, 18, Font.BOLD, NAVY);
            Font companyOrange = new Font(Font.HELVETICA, 12, Font.BOLD, ORANGE);
            Font infoFont = new Font(Font.HELVETICA, 9, Font.NORMAL, Color.DARK_GRAY);
            Font infoBold = new Font(Font.HELVETICA, 9, Font.BOLD, Color.BLACK);
            Font titleFont = new Font(Font.HELVETICA, 14, Font.BOLD, NAVY);
            Font thFont = new Font(Font.HELVETICA, 9.5f, Font.BOLD, Color.WHITE);
            Font bodyFont = new Font(Font.HELVETICA, 10, Font.NORMAL, Color.BLACK);
            Font totalFont = new Font(Font.HELVETICA, 11, Font.BOLD, Color.BLACK);

            // Top blessing
            Paragraph top = new Paragraph("SRI PERIYANDAVAR THUNAI", smallMuted);
            top.setAlignment(Element.ALIGN_CENTER);
            top.setSpacingAfter(8);
            doc.add(top);

            // Draw SPE gear logo on left
            PdfContentByte cb = writer.getDirectContent();
            drawSpeGearLogo(cb, 68, 760);

            // Header text next to logo
            PdfPTable hdr = new PdfPTable(new float[]{1.2f, 5.8f});
            hdr.setWidthPercentage(100);
            PdfPCell logoSpacer = new PdfPCell(new Phrase(" "));
            logoSpacer.setBorder(Rectangle.NO_BORDER);
            logoSpacer.setFixedHeight(54);
            hdr.addCell(logoSpacer);

            PdfPCell nameCell = new PdfPCell();
            nameCell.setBorder(Rectangle.NO_BORDER);
            nameCell.addElement(new Paragraph("SRI PERIYANDAVAR", companyNavy));
            nameCell.addElement(new Paragraph("ENGINEERING WORKS", companyOrange));
            nameCell.addElement(new Paragraph("Gates  •  Doors  •  Windows  •  Shutters  •  Metal fabrication", smallMuted));
            hdr.addCell(nameCell);
            doc.add(hdr);

            // Navy + Orange divider line
            PdfPTable bar = new PdfPTable(new float[]{7.5f, 2.5f});
            bar.setWidthPercentage(100);
            bar.setSpacingBefore(6);
            bar.setSpacingAfter(6);
            PdfPCell b1 = new PdfPCell(); b1.setFixedHeight(2.5f); b1.setBackgroundColor(NAVY); b1.setBorder(Rectangle.NO_BORDER);
            PdfPCell b2 = new PdfPCell(); b2.setFixedHeight(2.5f); b2.setBackgroundColor(ORANGE); b2.setBorder(Rectangle.NO_BORDER);
            bar.addCell(b1); bar.addCell(b2);
            doc.add(bar);

            // Address & Udyam
            Paragraph addr = new Paragraph("No. 2/378B, Bypass Road, Redhills, Chennai - 600052 (Opposite to SSR Palace)", infoFont);
            addr.setSpacingAfter(2);
            doc.add(addr);

            PdfPTable mobRow = new PdfPTable(new float[]{6f, 4f});
            mobRow.setWidthPercentage(100);
            mobRow.setSpacingAfter(10);
            PdfPCell mLeft = new PdfPCell(new Phrase("Mobile: 9894657317, 7904208578", infoBold));
            mLeft.setBorder(Rectangle.NO_BORDER);
            mLeft.setPadding(0);
            PdfPCell mRight = new PdfPCell(new Phrase("Udyam: UDYAM-TN-02-0527551", smallMuted));
            mRight.setBorder(Rectangle.NO_BORDER);
            mRight.setHorizontalAlignment(Element.ALIGN_RIGHT);
            mRight.setPadding(0);
            mobRow.addCell(mLeft);
            mobRow.addCell(mRight);
            doc.add(mobRow);

            // Title: QUOTATION for Quotation, no title word for Bill
            if ("QUOTATION".equalsIgnoreCase(req.kind())) {
                Paragraph qTitle = new Paragraph("QUOTATION", titleFont);
                qTitle.setAlignment(Element.ALIGN_CENTER);
                qTitle.setSpacingAfter(10);
                doc.add(qTitle);
            } else {
                Paragraph spacer = new Paragraph(" ");
                spacer.setSpacingAfter(6);
                doc.add(spacer);
            }

            // TO / No. / Date box
            PdfPTable toTable = new PdfPTable(new float[]{6f, 4f});
            toTable.setWidthPercentage(100);
            toTable.setSpacingAfter(12);

            PdfPCell leftBox = new PdfPCell();
            leftBox.setBorderColor(BORDER);
            leftBox.setPadding(8);
            leftBox.addElement(new Paragraph("TO", new Font(Font.HELVETICA, 8.5f, Font.BOLD, ORANGE)));
            leftBox.addElement(new Paragraph("Name:   " + safe(req.customerName()), bodyFont));
            leftBox.addElement(new Paragraph("Phone:  " + safe(req.customerPhone()), bodyFont));

            PdfPCell rightBox = new PdfPCell();
            rightBox.setBorderColor(BORDER);
            rightBox.setPadding(8);
            rightBox.addElement(new Paragraph("No.:    " + safe(req.number()), bodyFont));
            rightBox.addElement(new Paragraph("Date:   " + Dates.toDisplay(req.dateIso()), bodyFont));

            toTable.addCell(leftBox);
            toTable.addCell(rightBox);
            doc.add(toTable);

            // Main items table (no horizontal row lines inside body!)
            PdfPTable itemsTable = new PdfPTable(new float[]{1f, 6.5f, 2.5f});
            itemsTable.setWidthPercentage(100);

            String[] headers = {"S.No", "Description", "Amount (Rs.)"};
            for (int i = 0; i < headers.length; i++) {
                PdfPCell hc = new PdfPCell(new Phrase(headers[i], thFont));
                hc.setBackgroundColor(NAVY);
                hc.setPadding(7);
                hc.setBorderColor(NAVY);
                if (i == 2) hc.setHorizontalAlignment(Element.ALIGN_RIGHT);
                itemsTable.addCell(hc);
            }

            long totalPaise = 0;
            StringBuilder snoCol = new StringBuilder();
            StringBuilder descCol = new StringBuilder();
            StringBuilder amtCol = new StringBuilder();
            for (int i = 0; i < req.items().size(); i++) {
                LineItem it = req.items().get(i);
                totalPaise += it.amountPaise();
                snoCol.append(i + 1).append("\n\n");
                descCol.append(it.description()).append("\n\n");
                amtCol.append(Money.formatPlain(it.amountPaise())).append("\n\n");
            }

            PdfPCell cSno = new PdfPCell(new Phrase(snoCol.toString(), bodyFont));
            PdfPCell cDesc = new PdfPCell(new Phrase(descCol.toString(), bodyFont));
            PdfPCell cAmt = new PdfPCell(new Phrase(amtCol.toString(), bodyFont));
            cAmt.setHorizontalAlignment(Element.ALIGN_RIGHT);

            for (PdfPCell c : new PdfPCell[]{cSno, cDesc, cAmt}) {
                c.setFixedHeight(260);
                c.setPadding(8);
                c.setBorder(Rectangle.LEFT | Rectangle.RIGHT | Rectangle.BOTTOM);
                c.setBorderColor(NAVY);
                itemsTable.addCell(c);
            }

            // TOTAL row
            PdfPCell tLabel = new PdfPCell(new Phrase("TOTAL", totalFont));
            tLabel.setColspan(2);
            tLabel.setHorizontalAlignment(Element.ALIGN_RIGHT);
            tLabel.setPadding(7);
            tLabel.setBorderColor(NAVY);
            itemsTable.addCell(tLabel);

            PdfPCell tVal = new PdfPCell(new Phrase("Rs. " + Money.formatPlain(totalPaise), totalFont));
            tVal.setHorizontalAlignment(Element.ALIGN_RIGHT);
            tVal.setPadding(7);
            tVal.setBorderColor(NAVY);
            itemsTable.addCell(tVal);
            doc.add(itemsTable);

            // Amount in words
            Paragraph words = new Paragraph("Amount in words:  " + toIndianWords(totalPaise), infoBold);
            words.setSpacingBefore(10);
            words.setSpacingAfter(14);
            doc.add(words);

            // Bank details + Authorised Signatory
            PdfPTable bottom = new PdfPTable(new float[]{5.5f, 4.5f});
            bottom.setWidthPercentage(100);

            PdfPCell bankCell = new PdfPCell();
            bankCell.setBackgroundColor(LIGHT_BG);
            bankCell.setBorderColor(BORDER);
            bankCell.setPadding(10);
            bankCell.addElement(new Paragraph("BANK DETAILS", new Font(Font.HELVETICA, 9, Font.BOLD, NAVY)));
            bankCell.addElement(new Paragraph("Account name:   SRI PERIYANDAVAR ENGINEERING WORKS", infoBold));
            bankCell.addElement(new Paragraph("Account no.:    120043261891", infoFont));
            bankCell.addElement(new Paragraph("IFSC:           CNRB0003261", infoFont));
            bankCell.addElement(new Paragraph("Bank:           Canara Bank (Padianallur, Red Hills)", infoFont));

            PdfPCell sigCell = new PdfPCell();
            sigCell.setBorder(Rectangle.NO_BORDER);
            sigCell.setPadding(10);
            Paragraph forShop = new Paragraph("For Sri Periyandavar Engineering Works", infoBold);
            forShop.setAlignment(Element.ALIGN_RIGHT);
            sigCell.addElement(forShop);
            Paragraph sigLine = new Paragraph("\n\n\n____________________________\nAuthorised Signatory", smallMuted);
            sigLine.setAlignment(Element.ALIGN_RIGHT);
            sigCell.addElement(sigLine);

            bottom.addCell(bankCell);
            bottom.addCell(sigCell);
            doc.add(bottom);

            Paragraph thanks = new Paragraph("Thank you for your business.", smallMuted);
            thanks.setAlignment(Element.ALIGN_CENTER);
            thanks.setSpacingBefore(16);
            doc.add(thanks);

            doc.close();
        }
    }

    private void drawSpeGearLogo(PdfContentByte cb, float cx, float cy) {
        cb.saveState();
        cb.setColorFill(NAVY);
        int teeth = 12;
        double outerR = 24;
        double innerR = 19;
        for (int i = 0; i < teeth; i++) {
            double a1 = (2 * Math.PI * i) / teeth - 0.14;
            double a2 = (2 * Math.PI * i) / teeth + 0.14;
            cb.moveTo(cx + (float) (innerR * Math.cos(a1)), cy + (float) (innerR * Math.sin(a1)));
            cb.lineTo(cx + (float) (outerR * Math.cos(a1)), cy + (float) (outerR * Math.sin(a1)));
            cb.lineTo(cx + (float) (outerR * Math.cos(a2)), cy + (float) (outerR * Math.sin(a2)));
            cb.lineTo(cx + (float) (innerR * Math.cos(a2)), cy + (float) (innerR * Math.sin(a2)));
            cb.closePathFillStroke();
        }
        cb.circle(cx, cy, 19);
        cb.fill();
        cb.setColorFill(Color.WHITE);
        cb.circle(cx, cy, 13.5f);
        cb.fill();
        cb.setColorStroke(ORANGE);
        cb.setLineWidth(1.8f);
        cb.circle(cx, cy, 13.5f);
        cb.stroke();
        cb.restoreState();
    }

    private String safe(String s) {
        return s == null ? "" : s.trim();
    }

    public static String toIndianWords(long paise) {
        long rupees = paise / 100;
        if (rupees == 0) return "Rupees Zero Only";
        return "Rupees " + convertNumber(rupees).trim() + " Only";
    }

    private static final String[] UNITS = {
            "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
            "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"
    };
    private static final String[] TENS = {
            "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    };

    private static String convertNumber(long n) {
        if (n < 20) return UNITS[(int) n];
        if (n < 100) return TENS[(int) (n / 10)] + (n % 10 != 0 ? " " + UNITS[(int) (n % 10)] : "");
        if (n < 1000) return UNITS[(int) (n / 100)] + " Hundred" + (n % 100 != 0 ? " " + convertNumber(n % 100) : "");
        if (n < 100000) return convertNumber(n / 1000) + " Thousand" + (n % 1000 != 0 ? " " + convertNumber(n % 1000) : "");
        if (n < 10000000) return convertNumber(n / 100000) + " Lakh" + (n % 100000 != 0 ? " " + convertNumber(n % 100000) : "");
        return convertNumber(n / 10000000) + " Crore" + (n % 10000000 != 0 ? " " + convertNumber(n % 10000000) : "");
    }
}
