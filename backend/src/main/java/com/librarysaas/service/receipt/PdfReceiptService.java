package com.librarysaas.service.receipt;

import com.librarysaas.domain.entity.Branch;
import com.librarysaas.domain.entity.Payment;
import com.librarysaas.domain.entity.Student;
import com.librarysaas.security.PrivateStorageService;
import com.librarysaas.security.PrivateStorageService.AssetCategory;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Native Java OpenPDF generator producing branded A5/A4 library fee receipts and daily action PDFs
 * and uploading receipt artifacts to Cloudflare R2 / AWS S3.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PdfReceiptService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter IST_DATETIME_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a 'IST'").withZone(IST);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private static final Color BRAND_PRIMARY = new Color(15, 23, 42);
    private static final Color HEADER_BG = new Color(241, 245, 249);
    private static final Color BORDER_GRAY = new Color(203, 213, 225);

    private final PrivateStorageService storageService;

    public record GeneratedReceipt(
            byte[] pdfBytes,
            String objectKey
    ) {
    }

    public record DailyReportPdfData(
            Branch branch,
            LocalDate reportDate,
            BigDecimal todaysCollection,
            BigDecimal duePaid,
            long subscriptionRenewals,
            long newStudents,
            long subscriptionEnded,
            List<DailyActivityItem> activities
    ) {
    }

    public record DailyActivityItem(
            String timeIst,
            String action,
            String details
    ) {
    }

    public GeneratedReceipt generateAndUploadFeeReceipt(
            Branch branch,
            Student student,
            Payment payment,
            String seatLabel,
            String shiftSummary,
            LocalDate periodStart,
            LocalDate periodEnd
    ) {
        byte[] pdfBytes = renderFeeReceiptPdf(
                branch, student, payment, seatLabel, shiftSummary, periodStart, periodEnd);

        String objectKey = null;
        try {
            objectKey = storageService.putObjectBytes(
                    branch.getOrganizationId(),
                    branch.getId(),
                    AssetCategory.RECEIPT_PDF,
                    payment.getReceiptNumber() + ".pdf",
                    pdfBytes,
                    "application/pdf"
            );
        } catch (Exception ex) {
            log.warn("R2/S3 receipt upload skipped/failed for {}: {}", payment.getReceiptNumber(), ex.getMessage());
        }

        return new GeneratedReceipt(pdfBytes, objectKey);
    }

    public byte[] renderFeeReceiptPdf(
            Branch branch,
            Student student,
            Payment payment,
            String seatLabel,
            String shiftSummary,
            LocalDate periodStart,
            LocalDate periodEnd
    ) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A5.rotate(), 24, 24, 20, 20);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, BRAND_PRIMARY);
            Font subtitleFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.DARK_GRAY);
            Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, BRAND_PRIMARY);
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.DARK_GRAY);
            Font valueFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.BLACK);
            Font termsFont = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, Color.DARK_GRAY);

            // Header Table (Logo + Library Info + Receipt Badge)
            PdfPTable header = new PdfPTable(new float[]{1.2f, 4.3f, 2.5f});
            header.setWidthPercentage(100);

            PdfPCell logoCell = new PdfPCell();
            logoCell.setBorder(Rectangle.BOTTOM);
            logoCell.setBorderColor(BORDER_GRAY);
            logoCell.setPaddingBottom(8);
            Image logoImg = tryLoadImage(branch.getOrganizationId(), branch.getId(), branch.getLogoKey(), 48, 48);
            if (logoImg != null) {
                logoCell.addElement(logoImg);
            } else {
                logoCell.addElement(new Phrase(branch.getName().substring(0, Math.min(2, branch.getName().length())).toUpperCase(), titleFont));
            }
            header.addCell(logoCell);

            PdfPCell branchCell = new PdfPCell();
            branchCell.setBorder(Rectangle.BOTTOM);
            branchCell.setBorderColor(BORDER_GRAY);
            branchCell.setPaddingBottom(8);
            branchCell.addElement(new Paragraph(branch.getName(), titleFont));
            branchCell.addElement(new Paragraph(
                    branch.getAddress() + ", " + branch.getCity() + ", " + branch.getState() + " - " + branch.getPincode(),
                    subtitleFont));
            String contactLine = "Phone: " + branch.getContactPhone()
                    + (branch.getEmail() != null && !branch.getEmail().isBlank() ? " | Email: " + branch.getEmail() : "");
            branchCell.addElement(new Paragraph(contactLine, subtitleFont));
            header.addCell(branchCell);

            PdfPCell receiptBadge = new PdfPCell();
            receiptBadge.setBorder(Rectangle.BOTTOM);
            receiptBadge.setBorderColor(BORDER_GRAY);
            receiptBadge.setHorizontalAlignment(Element.ALIGN_RIGHT);
            receiptBadge.setPaddingBottom(8);
            Paragraph recTitle = new Paragraph("FEE RECEIPT", sectionFont);
            recTitle.setAlignment(Element.ALIGN_RIGHT);
            Paragraph recNo = new Paragraph("#" + payment.getReceiptNumber(), labelFont);
            recNo.setAlignment(Element.ALIGN_RIGHT);
            Paragraph recDate = new Paragraph(IST_DATETIME_FMT.format(payment.getPaymentDate()), subtitleFont);
            recDate.setAlignment(Element.ALIGN_RIGHT);
            receiptBadge.addElement(recTitle);
            receiptBadge.addElement(recNo);
            receiptBadge.addElement(recDate);
            header.addCell(receiptBadge);
            doc.add(header);

            // Student & Seat Details Grid
            PdfPTable details = new PdfPTable(new float[]{1.5f, 2.5f, 1.5f, 2.5f});
            details.setWidthPercentage(100);
            details.setSpacingBefore(10);

            addKeyValueCell(details, "Student Name", student.getName(), labelFont, valueFont);
            addKeyValueCell(details, "Member ID", student.getMemberCode(), labelFont, valueFont);
            addKeyValueCell(details, "Phone", student.getPhone(), labelFont, valueFont);
            addKeyValueCell(details, "Seat No.", seatLabel != null ? seatLabel : "FLOATING", labelFont, valueFont);
            addKeyValueCell(details, "Shift Timing", shiftSummary != null ? shiftSummary : "Flexible", labelFont, valueFont);
            addKeyValueCell(details, "Valid Period",
                    (periodStart != null ? DATE_FMT.format(periodStart) : "-") + " to "
                            + (periodEnd != null ? DATE_FMT.format(periodEnd) : "-"),
                    labelFont, valueFont);
            doc.add(details);

            // Financial Breakdown Table
            PdfPTable feeTable = new PdfPTable(new float[]{3f, 1.6f, 1.6f, 1.6f, 1.8f});
            feeTable.setWidthPercentage(100);
            feeTable.setSpacingBefore(10);

            for (String col : List.of("Transaction Type", "Total Fee", "Amount Paid", "Balance Due", "Payment Mode")) {
                PdfPCell th = new PdfPCell(new Phrase(col, labelFont));
                th.setBackgroundColor(HEADER_BG);
                th.setBorderColor(BORDER_GRAY);
                th.setPadding(6);
                feeTable.addCell(th);
            }

            addFeeRowCell(feeTable, payment.getTransactionType().name().replace('_', ' '), valueFont);
            addFeeRowCell(feeTable, "INR " + payment.getTotalFee().toPlainString(), valueFont);
            addFeeRowCell(feeTable, "INR " + payment.getAmountPaid().toPlainString(), labelFont);
            addFeeRowCell(feeTable, "INR " + payment.getFeeDue().toPlainString(), valueFont);
            addFeeRowCell(feeTable, payment.getPaymentMode().name().replace('_', ' '), valueFont);
            doc.add(feeTable);

            if (payment.getRemarks() != null && !payment.getRemarks().isBlank()) {
                Paragraph remarks = new Paragraph("Remarks: " + payment.getRemarks(), subtitleFont);
                remarks.setSpacingBefore(6);
                doc.add(remarks);
            }

            // Footer: Terms & Conditions + Authorized Signature
            PdfPTable footer = new PdfPTable(new float[]{5.5f, 2.5f});
            footer.setWidthPercentage(100);
            footer.setSpacingBefore(12);

            PdfPCell termsCell = new PdfPCell();
            termsCell.setBorder(Rectangle.NO_BORDER);
            termsCell.addElement(new Paragraph("Terms & Conditions:", labelFont));
            List<String> terms = branch.getTermsAndConditions();
            if (terms == null || terms.isEmpty()) {
                termsCell.addElement(new Paragraph("1. Fees once paid are non-refundable and non-transferable.", termsFont));
                termsCell.addElement(new Paragraph("2. Maintain strict silence inside the reading hall.", termsFont));
            } else {
                int idx = 1;
                for (String term : terms) {
                    termsCell.addElement(new Paragraph(idx++ + ". " + term, termsFont));
                }
            }
            footer.addCell(termsCell);

            PdfPCell sigCell = new PdfPCell();
            sigCell.setBorder(Rectangle.NO_BORDER);
            sigCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            Image sigImg = tryLoadImage(branch.getOrganizationId(), branch.getId(), branch.getSignatureKey(), 80, 32);
            if (sigImg != null) {
                sigImg.setAlignment(Element.ALIGN_RIGHT);
                sigCell.addElement(sigImg);
            } else {
                sigCell.addElement(new Paragraph(" ", valueFont));
            }
            Paragraph sigLabel = new Paragraph("Authorized Signatory", labelFont);
            sigLabel.setAlignment(Element.ALIGN_RIGHT);
            sigCell.addElement(sigLabel);
            footer.addCell(sigCell);

            doc.add(footer);
            doc.close();
            return baos.toByteArray();
        } catch (DocumentException | java.io.IOException ex) {
            throw new IllegalStateException("Failed to generate OpenPDF fee receipt", ex);
        }
    }

    public byte[] renderDailyActionReportPdf(DailyReportPdfData data) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 30, 30, 28, 28);
            PdfWriter.getInstance(doc, baos);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 15, BRAND_PRIMARY);
            Font sectionFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, BRAND_PRIMARY);
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.DARK_GRAY);
            Font valueFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

            doc.add(new Paragraph(data.branch().getName() + " — Daily Action Report", titleFont));
            doc.add(new Paragraph("Report Date: " + DATE_FMT.format(data.reportDate()), valueFont));

            PdfPTable kpis = new PdfPTable(new float[]{2.5f, 1.5f});
            kpis.setWidthPercentage(100);
            kpis.setSpacingBefore(12);
            addKeyValueCell(kpis, "Today's Collection", "INR " + data.todaysCollection().toPlainString(), labelFont, valueFont);
            addKeyValueCell(kpis, "Due Cleared Today", "INR " + data.duePaid().toPlainString(), labelFont, valueFont);
            addKeyValueCell(kpis, "Subscription Renewals", Long.toString(data.subscriptionRenewals()), labelFont, valueFont);
            addKeyValueCell(kpis, "New Student Admissions", Long.toString(data.newStudents()), labelFont, valueFont);
            addKeyValueCell(kpis, "Subscriptions Ended", Long.toString(data.subscriptionEnded()), labelFont, valueFont);
            doc.add(kpis);

            Paragraph actHeading = new Paragraph("Activity Log", sectionFont);
            actHeading.setSpacingBefore(14);
            doc.add(actHeading);

            PdfPTable actTable = new PdfPTable(new float[]{1.8f, 2.2f, 4.0f});
            actTable.setWidthPercentage(100);
            actTable.setSpacingBefore(6);
            for (String h : List.of("Time (IST)", "Action", "Details")) {
                PdfPCell th = new PdfPCell(new Phrase(h, labelFont));
                th.setBackgroundColor(HEADER_BG);
                th.setBorderColor(BORDER_GRAY);
                th.setPadding(5);
                actTable.addCell(th);
            }
            for (DailyActivityItem item : data.activities()) {
                addFeeRowCell(actTable, item.timeIst(), valueFont);
                addFeeRowCell(actTable, item.action(), valueFont);
                addFeeRowCell(actTable, item.details(), valueFont);
            }
            doc.add(actTable);
            doc.close();
            return baos.toByteArray();
        } catch (DocumentException | java.io.IOException ex) {
            throw new IllegalStateException("Failed to generate Daily Action Report PDF", ex);
        }
    }

    private Image tryLoadImage(java.util.UUID orgId, java.util.UUID branchId, String key, float maxW, float maxH) {
        if (key == null || key.isBlank()) {
            return null;
        }
        try {
            byte[] bytes = storageService.getObjectBytes(orgId, branchId, key);
            Image image = Image.getInstance(bytes);
            image.scaleToFit(maxW, maxH);
            return image;
        } catch (Exception ex) {
            log.debug("Could not load image {} for PDF receipt: {}", key, ex.getMessage());
            return null;
        }
    }

    private void addKeyValueCell(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
        PdfPCell lCell = new PdfPCell(new Phrase(label, labelFont));
        lCell.setBorderColor(BORDER_GRAY);
        lCell.setBackgroundColor(HEADER_BG);
        lCell.setPadding(5);
        table.addCell(lCell);

        PdfPCell vCell = new PdfPCell(new Phrase(value != null ? value : "-", valueFont));
        vCell.setBorderColor(BORDER_GRAY);
        vCell.setPadding(5);
        table.addCell(vCell);
    }

    private void addFeeRowCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "-", font));
        cell.setBorderColor(BORDER_GRAY);
        cell.setPadding(6);
        table.addCell(cell);
    }
}
