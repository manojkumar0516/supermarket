package com.cooldrinks.erp.utils;

import com.cooldrinks.erp.model.CompanySettings;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

public class PDFUtils {
    private static final Logger logger = LoggerFactory.getLogger(PDFUtils.class);

    public static boolean createReportPdf(String title, List<String> headers, List<List<Object>> rows, File destinationFile) {
        return createReportPdfWithHeader(null, title, "", headers, rows, destinationFile);
    }

    public static boolean createReportPdfWithHeader(CompanySettings company, String title, String periodText, List<String> headers, List<List<Object>> rows, File destinationFile) {
        Document document = new Document(PageSize.A4.rotate(), 20, 20, 20, 20);
        try {
            PdfWriter.getInstance(document, new FileOutputStream(destinationFile));
            document.open();

            // Fonts
            Font companyFont = new Font(Font.HELVETICA, 16, Font.BOLD, new Color(15, 23, 42));
            Font subCompanyFont = new Font(Font.HELVETICA, 10, Font.NORMAL, new Color(71, 85, 105));
            Font titleFont = new Font(Font.HELVETICA, 13, Font.BOLD, new Color(37, 99, 235));
            Font periodFont = new Font(Font.HELVETICA, 9, Font.BOLD, new Color(100, 116, 139));
            Font headerFont = new Font(Font.HELVETICA, 9, Font.BOLD, Color.WHITE);
            Font dataFont = new Font(Font.HELVETICA, 8, Font.NORMAL, Color.BLACK);

            // Company Header if available
            if (company != null) {
                Paragraph compPara = new Paragraph(company.getCompanyName() != null ? company.getCompanyName() : "ANNACHI SUPERMARKET", companyFont);
                compPara.setAlignment(Element.ALIGN_CENTER);
                document.add(compPara);

                String subDetails = "";
                if (company.getAddress() != null && !company.getAddress().isEmpty()) subDetails += company.getAddress();
                if (company.getGstin() != null && !company.getGstin().isEmpty()) subDetails += (subDetails.isEmpty() ? "" : " | ") + "GSTIN: " + company.getGstin();
                if (company.getPhone() != null && !company.getPhone().isEmpty()) subDetails += (subDetails.isEmpty() ? "" : " | ") + "Ph: " + company.getPhone();

                if (!subDetails.isEmpty()) {
                    Paragraph subPara = new Paragraph(subDetails, subCompanyFont);
                    subPara.setAlignment(Element.ALIGN_CENTER);
                    subPara.setSpacingAfter(8);
                    document.add(subPara);
                }
            }

            // Title
            Paragraph titlePara = new Paragraph(title, titleFont);
            titlePara.setAlignment(Element.ALIGN_CENTER);
            if (periodText != null && !periodText.isEmpty()) {
                titlePara.setSpacingAfter(4);
                document.add(titlePara);
                Paragraph periodPara = new Paragraph("PERIOD: " + periodText, periodFont);
                periodPara.setAlignment(Element.ALIGN_CENTER);
                periodPara.setSpacingAfter(12);
                document.add(periodPara);
            } else {
                titlePara.setSpacingAfter(12);
                document.add(titlePara);
            }

            // Table
            PdfPTable table = new PdfPTable(headers.size());
            table.setWidthPercentage(100);

            // Header Cells
            for (String header : headers) {
                PdfPCell cell = new PdfPCell(new Paragraph(header, headerFont));
                cell.setBackgroundColor(new Color(30, 41, 59));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setPadding(6);
                table.addCell(cell);
            }

            // Data Rows
            for (List<Object> rowData : rows) {
                for (Object val : rowData) {
                    String str = val != null ? val.toString() : "";
                    PdfPCell cell = new PdfPCell(new Paragraph(str, dataFont));
                    cell.setPadding(5);
                    table.addCell(cell);
                }
            }

            document.add(table);
            document.close();
            logger.info("PDF Report generated successfully: {}", destinationFile.getAbsolutePath());
            return true;
        } catch (Exception e) {
            logger.error("Error generating PDF report: {}", destinationFile.getAbsolutePath(), e);
            if (document.isOpen()) {
                document.close();
            }
            return false;
        }
    }
}
