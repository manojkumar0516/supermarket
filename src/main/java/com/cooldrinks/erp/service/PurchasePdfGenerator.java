package com.cooldrinks.erp.service;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.CompanySettings;
import com.cooldrinks.erp.model.Purchase;
import com.cooldrinks.erp.model.PurchaseItem;
import com.cooldrinks.erp.model.Supplier;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.repository.SupplierRepository;
import com.cooldrinks.erp.utils.FormatUtils;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.awt.Desktop;
import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Generates an A4 Purchase Tax Invoice PDF matching the standard supplier Tax Invoice layout
 * (Supplier Header, Annachi Supermarket Billing/Shipping, PO/Vehicle/E-Way metadata,
 * HSN/MRP/Landed Cost/Qty/UOM/Basic Rate/Discount/Taxable/SGST/CGST/Total grid,
 * TCS/Roundoff/Total in Words, and Acknowledgment).
 */
public class PurchasePdfGenerator {
    private static final Logger logger = LoggerFactory.getLogger(PurchasePdfGenerator.class);

    public static File saveAndOpenPdf(Purchase purchase) {
        try {
            File dir = new File(AppConfig.getReportsDirectory(), "purchases");
            if (!dir.exists()) dir.mkdirs();
            String safeInv = nz(purchase.getInvoiceNo()).replaceAll("[^a-zA-Z0-9.-]", "_");
            if (safeInv.isEmpty()) safeInv = "PINV_" + System.currentTimeMillis();
            File pdf = new File(dir, "Purchase_" + safeInv + ".pdf");
            if (generatePdf(purchase, pdf)) {
                openInViewer(pdf);
                return pdf;
            }
        } catch (Exception e) {
            logger.error("Could not generate/open Purchase PDF", e);
        }
        return null;
    }

    public static boolean generatePdf(Purchase purchase, File outFile) {
        if (purchase == null) return false;
        CompanySettings company = new SettingsRepository().getCompanySettings();
        Supplier supplier = purchase.getSupplierId() > 0
                ? new SupplierRepository().findById(purchase.getSupplierId()).orElse(null)
                : null;

        Document doc = new Document(PageSize.A4, 20, 20, 20, 20);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            PdfWriter.getInstance(doc, fos);
            doc.open();

            Font fTitle = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, Color.BLACK);
            Font fSub = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.BLACK);
            Font fSmall = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, Color.DARK_GRAY);
            Font fHeadBold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8, Color.BLACK);
            Font fBody = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);
            Font fTblHead = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 6.8f, Color.BLACK);
            Font fTblCell = FontFactory.getFont(FontFactory.HELVETICA, 6.8f, Color.BLACK);
            Font fTblBold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7f, Color.BLACK);

            // 1. Supplier Header Banner
            String supName = supplier != null && !nz(supplier.getName()).isEmpty()
                    ? supplier.getName().toUpperCase()
                    : nz(purchase.getSupplierName()).toUpperCase();
            Paragraph pSup = new Paragraph(supName.isEmpty() ? "SUPPLIER TAX INVOICE" : supName, fTitle);
            pSup.setAlignment(Element.ALIGN_CENTER);
            doc.add(pSup);

            if (supplier != null) {
                String addr = nz(supplier.getAddress());
                if (!addr.isEmpty()) {
                    Paragraph pAddr = new Paragraph(addr, fSmall);
                    pAddr.setAlignment(Element.ALIGN_CENTER);
                    doc.add(pAddr);
                }
                String contactLine = joinParts(" | ",
                        !nz(supplier.getMobile()).isEmpty() ? "Ph: " + supplier.getMobile() : "",
                        !nz(supplier.getGstin()).isEmpty() ? "GSTIN: " + supplier.getGstin() : "",
                        !nz(supplier.getPan()).isEmpty() ? "PAN: " + supplier.getPan() : "");
                if (!contactLine.isEmpty()) {
                    Paragraph pCon = new Paragraph(contactLine, fSmall);
                    pCon.setAlignment(Element.ALIGN_CENTER);
                    doc.add(pCon);
                }
            }

            Paragraph pTaxInv = new Paragraph("TAX INVOICE", new Font(Font.HELVETICA, 11, Font.BOLD, Color.BLACK));
            pTaxInv.setAlignment(Element.ALIGN_CENTER);
            pTaxInv.setSpacingBefore(6);
            pTaxInv.setSpacingAfter(4);
            doc.add(pTaxInv);

            // 2. Billing Address | Shipping Address | Invoice Metadata
            PdfPTable metaTbl = new PdfPTable(new float[]{34f, 34f, 32f});
            metaTbl.setWidthPercentage(100);
            metaTbl.getDefaultCell().setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            metaTbl.getDefaultCell().setBorderColor(Color.BLACK);
            metaTbl.getDefaultCell().setPadding(5);

            String compName = nz(company.getCompanyName()).isEmpty() ? "Annachi Supermarket" : company.getCompanyName();
            String compAddr = nz(company.getAddress()).isEmpty() ? "2/89, SOUTH STREET, Saluppapillayarnatham" : company.getAddress();
            String compCity = nz(company.getCity()).isEmpty() ? "Madurai" : company.getCity();
            String compPin = nz(company.getPinCode()).isEmpty() ? "625706" : company.getPinCode();
            String compPhone = nz(company.getPhone()).isEmpty() ? "+91 7871745188" : company.getPhone();
            String compGstin = nz(company.getGstin()).isEmpty() ? "33OCTPK5827E1Z2" : company.getGstin();

            String addrBlock = compName + "\n" + compAddr + "\n" + compCity + " - " + compPin
                    + "\nPh: " + compPhone + "\nGSTIN: " + compGstin;

            PdfPCell cBill = new PdfPCell();
            cBill.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            cBill.setPadding(5);
            cBill.addElement(new Paragraph("Billing Address:", fHeadBold));
            cBill.addElement(new Paragraph(addrBlock, fBody));
            metaTbl.addCell(cBill);

            PdfPCell cShip = new PdfPCell();
            cShip.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            cShip.setPadding(5);
            cShip.addElement(new Paragraph("Shipping Address:", fHeadBold));
            cShip.addElement(new Paragraph(addrBlock, fBody));
            metaTbl.addCell(cShip);

            PdfPCell cInfo = new PdfPCell();
            cInfo.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
            cInfo.setPadding(5);
            StringBuilder info = new StringBuilder();
            info.append("Invoice No    : ").append(nz(purchase.getInvoiceNo())).append("\n");
            info.append("Invoice Date  : ").append(fmtDate(purchase.getInvoiceDate())).append("\n");
            info.append("PO No         : ").append(nz(purchase.getPoNo()).isEmpty() ? "-" : purchase.getPoNo()).append("\n");
            info.append("PO Date       : ").append(nz(purchase.getPoDate()).isEmpty() ? "-" : fmtDate(purchase.getPoDate())).append("\n");
            info.append("Payment Mode  : ").append(nz(purchase.getStatus())).append("\n");
            info.append("Due Date      : ").append(fmtDate(purchase.getDueDate()));
            cInfo.addElement(new Paragraph(info.toString(), fBody));
            metaTbl.addCell(cInfo);

            doc.add(metaTbl);

            // 3. Item Table (Matching Supplier Tax Invoice Columns)
            float[] widths = {4f, 22f, 8f, 6.5f, 7f, 4.5f, 5f, 6.5f, 7f, 5.5f, 7f, 4f, 5.5f, 4f, 5.5f, 8f};
            PdfPTable itemsTbl = new PdfPTable(widths);
            itemsTbl.setWidthPercentage(100);
            itemsTbl.setSpacingBefore(6);

            String[] headers = {
                    "S.No", "Item Description", "HSN Code", "MRP", "Landed\nCost", "Qty", "UOM",
                    "Rate\n(Rs.)", "Basic\nAmt", "Dis\nAmt", "Taxable\nValue", "SGST\n%",
                    "SGST\nAmt", "CGST\n%", "CGST\nAmt", "Total\nAmount"
            };
            for (String h : headers) {
                PdfPCell hc = new PdfPCell(new Phrase(h, fTblHead));
                hc.setHorizontalAlignment(Element.ALIGN_CENTER);
                hc.setVerticalAlignment(Element.ALIGN_MIDDLE);
                hc.setBackgroundColor(new Color(241, 245, 249));
                hc.setPadding(3);
                itemsTbl.addCell(hc);
            }

            int totalQty = 0;
            double totalBasic = 0;
            double totalDis = 0;
            double totalTaxable = 0;
            double totalSgst = 0;
            double totalCgst = 0;
            double totalLineSum = 0;

            int sno = 1;
            if (purchase.getItems() != null) {
                for (PurchaseItem it : purchase.getItems()) {
                    double basicAmt = it.getBasicAmount();
                    double disAmt = it.getDiscount();
                    double taxable = it.getTaxableAmount();
                    double halfPct = it.getGstPercent() / 2.0;
                    double halfTax = Math.round((taxable * (it.getGstPercent() / 100.0) / 2.0) * 100.0) / 100.0;
                    double lineTot = it.getTotal();
                    double landed = it.getLandedCost() > 0 ? it.getLandedCost()
                            : Math.round(it.getPurchaseRate() * (1.0 + it.getGstPercent() / 100.0) * 100.0) / 100.0;
                    String uom = (it.getUnit() != null && it.getUnit().toUpperCase().contains("BOX"))
                            ? "BOX (" + it.getPackSize() + ")"
                            : "EA";

                    totalQty += it.getQty();
                    totalBasic += basicAmt;
                    totalDis += disAmt;
                    totalTaxable += taxable;
                    totalSgst += halfTax;
                    totalCgst += halfTax;
                    totalLineSum += lineTot;

                    itemsTbl.addCell(cell(String.valueOf(sno++), fTblCell, Element.ALIGN_CENTER));
                    itemsTbl.addCell(cell(nz(it.getProductName()), fTblCell, Element.ALIGN_LEFT));
                    itemsTbl.addCell(cell(nz(it.getHsn()), fTblCell, Element.ALIGN_CENTER));
                    itemsTbl.addCell(cell(fmt2(it.getMrp()), fTblCell, Element.ALIGN_RIGHT));
                    itemsTbl.addCell(cell(fmt2(landed), fTblCell, Element.ALIGN_RIGHT));
                    itemsTbl.addCell(cell(String.valueOf(it.getQty()), fTblCell, Element.ALIGN_CENTER));
                    itemsTbl.addCell(cell(uom, fTblCell, Element.ALIGN_CENTER));
                    itemsTbl.addCell(cell(fmt2(it.getPurchaseRate()), fTblCell, Element.ALIGN_RIGHT));
                    itemsTbl.addCell(cell(fmt2(basicAmt), fTblCell, Element.ALIGN_RIGHT));
                    itemsTbl.addCell(cell(fmt2(disAmt), fTblCell, Element.ALIGN_RIGHT));
                    itemsTbl.addCell(cell(fmt2(taxable), fTblCell, Element.ALIGN_RIGHT));
                    itemsTbl.addCell(cell(fmt2(halfPct), fTblCell, Element.ALIGN_RIGHT));
                    itemsTbl.addCell(cell(fmt2(halfTax), fTblCell, Element.ALIGN_RIGHT));
                    itemsTbl.addCell(cell(fmt2(halfPct), fTblCell, Element.ALIGN_RIGHT));
                    itemsTbl.addCell(cell(fmt2(halfTax), fTblCell, Element.ALIGN_RIGHT));
                    itemsTbl.addCell(cell(fmt2(lineTot), fTblBold, Element.ALIGN_RIGHT));
                }
            }

            // Grand Total Row inside table
            PdfPCell gtLabel = new PdfPCell(new Phrase("Grand Total", fTblBold));
            gtLabel.setColspan(5);
            gtLabel.setPadding(4);
            itemsTbl.addCell(gtLabel);
            itemsTbl.addCell(cell(String.valueOf(totalQty), fTblBold, Element.ALIGN_CENTER));
            itemsTbl.addCell(cell("", fTblBold, Element.ALIGN_CENTER));
            itemsTbl.addCell(cell("", fTblBold, Element.ALIGN_RIGHT));
            itemsTbl.addCell(cell(fmt2(totalBasic), fTblBold, Element.ALIGN_RIGHT));
            itemsTbl.addCell(cell(fmt2(totalDis), fTblBold, Element.ALIGN_RIGHT));
            itemsTbl.addCell(cell(fmt2(totalTaxable), fTblBold, Element.ALIGN_RIGHT));
            itemsTbl.addCell(cell("", fTblBold, Element.ALIGN_RIGHT));
            itemsTbl.addCell(cell(fmt2(totalSgst), fTblBold, Element.ALIGN_RIGHT));
            itemsTbl.addCell(cell("", fTblBold, Element.ALIGN_RIGHT));
            itemsTbl.addCell(cell(fmt2(totalCgst), fTblBold, Element.ALIGN_RIGHT));
            itemsTbl.addCell(cell(fmt2(totalLineSum), fTblBold, Element.ALIGN_RIGHT));

            doc.add(itemsTbl);

            // 4. Right Summary Box (TCS, Discount, Roundoff, Total Invoice Value)
            PdfPTable sumTbl = new PdfPTable(new float[]{68f, 22f, 10f});
            sumTbl.setWidthPercentage(100);
            sumTbl.setSpacingBefore(4);

            addSumRow(sumTbl, "", "Total TCS Value", fmt2(purchase.getTcsAmount()), fBody);
            addSumRow(sumTbl, "", "Total Discount Value", fmt2(purchase.getDiscount()), fBody);
            addSumRow(sumTbl, "", "Total Roundoff Value", fmt2(purchase.getRoundOff()), fBody);
            addSumRow(sumTbl, "Total in Words [ " + amountInWords((long) Math.round(purchase.getGrandTotal())) + " Rupees Only ]",
                    "Total Invoice Value", fmt2(purchase.getGrandTotal()), fHeadBold);
            doc.add(sumTbl);

            // 5. Despatch / Vehicle / E-Way & Payment Footer
            PdfPTable transportTbl = new PdfPTable(new float[]{34f, 33f, 33f});
            transportTbl.setWidthPercentage(100);
            transportTbl.setSpacingBefore(8);
            transportTbl.addCell(noBorderTopBottom("Vehicle No: " + (nz(purchase.getVehicleNo()).isEmpty() ? "-" : purchase.getVehicleNo()), fBody));
            transportTbl.addCell(noBorderTopBottom("E-Way Bill No: " + (nz(purchase.getEwayBillNo()).isEmpty() ? "-" : purchase.getEwayBillNo()), fBody));
            transportTbl.addCell(noBorderTopBottom("Paid: Rs." + fmt2(purchase.getPaidAmount()) + "  |  Due: Rs." + fmt2(purchase.getBalanceAmount()), fHeadBold));
            doc.add(transportTbl);

            // 6. Signature / Acknowledgment Block
            PdfPTable sigTbl = new PdfPTable(new float[]{34f, 33f, 33f});
            sigTbl.setWidthPercentage(100);
            sigTbl.setSpacingBefore(10);
            PdfPCell s1 = noBorderCell("For " + (supName.isEmpty() ? "SUPPLIER" : supName) + "\n\n\nAuthorized Signatory", fBody);
            PdfPCell s2 = noBorderCell("Remarks:\n" + (nz(purchase.getNotes()).isEmpty() ? "-" : purchase.getNotes()), fBody);
            PdfPCell s3 = noBorderCell("Acknowledgment\nUnloading Date: ________\n\nCustomer Signature With Seal", fBody);
            sigTbl.addCell(s1);
            sigTbl.addCell(s2);
            sigTbl.addCell(s3);
            doc.add(sigTbl);

            doc.close();
            return outFile.length() > 0;
        } catch (Exception e) {
            logger.error("Failed generating purchase PDF {}", outFile, e);
            return false;
        }
    }

    private static PdfPCell cell(String txt, Font font, int align) {
        PdfPCell c = new PdfPCell(new Phrase(txt == null ? "" : txt, font));
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setPadding(3);
        return c;
    }

    private static PdfPCell noBorderTopBottom(String txt, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(txt, font));
        c.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
        c.setPadding(4);
        return c;
    }

    private static PdfPCell noBorderCell(String txt, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(txt, font));
        c.setBorder(Rectangle.NO_BORDER);
        c.setPadding(4);
        return c;
    }

    private static void addSumRow(PdfPTable tbl, String leftNote, String lbl, String val, Font f) {
        PdfPCell c1 = noBorderCell(leftNote, f);
        PdfPCell c2 = noBorderCell(lbl, f);
        c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
        PdfPCell c3 = noBorderCell(val, f);
        c3.setHorizontalAlignment(Element.ALIGN_RIGHT);
        tbl.addCell(c1);
        tbl.addCell(c2);
        tbl.addCell(c3);
    }

    private static void openInViewer(File file) throws Exception {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            Desktop.getDesktop().open(file);
        }
    }

    private static String fmt2(double v) {
        return FormatUtils.formatTwoDecimals(v);
    }

    private static String fmtDate(String iso) {
        try {
            return LocalDate.parse(nz(iso).substring(0, 10)).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));
        } catch (Exception e) {
            return nz(iso);
        }
    }

    private static String nz(String s) {
        return s == null ? "" : s.trim();
    }

    private static String joinParts(String sep, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                if (sb.length() > 0) sb.append(sep);
                sb.append(p.trim());
            }
        }
        return sb.toString();
    }

    private static String amountInWords(long n) {
        if (n == 0) return "Zero";
        final String[] units = {"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
                "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
        final String[] tens = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};
        return convertWords(n, units, tens).trim().replaceAll("\\s+", " ");
    }

    private static String convertWords(long n, String[] units, String[] tens) {
        if (n < 20) return units[(int) n];
        if (n < 100) return tens[(int) (n / 10)] + (n % 10 != 0 ? " " + units[(int) (n % 10)] : "");
        if (n < 1000) return units[(int) (n / 100)] + " Hundred" + (n % 100 != 0 ? " " + convertWords(n % 100, units, tens) : "");
        if (n < 100000) return convertWords(n / 1000, units, tens) + " Thousand" + (n % 1000 != 0 ? " " + convertWords(n % 1000, units, tens) : "");
        if (n < 10000000) return convertWords(n / 100000, units, tens) + " Lakh" + (n % 100000 != 0 ? " " + convertWords(n % 100000, units, tens) : "");
        return convertWords(n / 10000000, units, tens) + " Crore" + (n % 10000000 != 0 ? " " + convertWords(n % 10000000, units, tens) : "");
    }
}
