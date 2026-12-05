package com.cooldrinks.erp.service;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.CompanySettings;
import com.cooldrinks.erp.model.Purchase;
import com.cooldrinks.erp.model.PurchaseItem;
import com.cooldrinks.erp.model.Supplier;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.repository.SupplierRepository;
import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.awt.Desktop;
import java.io.File;
import java.io.FileOutputStream;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Generates an A4 Purchase Tax Invoice PDF matching the standard GST Tax Invoice format:
 * - Times Roman typography, clean horizontal rules (no heavy cell grid borders)
 * - Repeating top Supplier Banner + TAX INVOICE + Billing/Shipping/Invoice Metadata on every page
 * - 16-column Item Table with repeating header row, clean borderless rows, and comma-formatted Grand Total
 * - Right-aligned TCS / Discount / Roundoff / Total Invoice Value + Total in Words
 * - Despatch / Vehicle / E-Way metadata strip + repeating Signature / Acknowledgment footer + Page X of Y
 */
public class PurchasePdfGenerator {
    private static final Logger logger = LoggerFactory.getLogger(PurchasePdfGenerator.class);

    private static final float MARGIN_LEFT = 20f;
    private static final float MARGIN_RIGHT = 20f;
    private static final float PAGE_WIDTH = PageSize.A4.getWidth();
    private static final float CONTENT_WIDTH = PAGE_WIDTH - MARGIN_LEFT - MARGIN_RIGHT;

    private static final DecimalFormat DEC_2 = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
    private static final DecimalFormat PLAIN_2 = new DecimalFormat("0.00", DecimalFormatSymbols.getInstance(Locale.US));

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

        try {
            Font fSupTitle = FontFactory.getFont(FontFactory.TIMES_BOLD, 17, Color.BLACK);
            Font fSupSub = FontFactory.getFont(FontFactory.TIMES_BOLD, 9, Color.BLACK);
            Font fSupInfo = FontFactory.getFont(FontFactory.TIMES_ROMAN, 8, Color.BLACK);
            Font fTaxInv = FontFactory.getFont(FontFactory.TIMES_BOLD, 11, Color.BLACK);
            Font fHeadBold = FontFactory.getFont(FontFactory.TIMES_BOLD, 8.5f, Color.BLACK);
            Font fBody = FontFactory.getFont(FontFactory.TIMES_ROMAN, 8.5f, Color.BLACK);
            Font fBodyBold = FontFactory.getFont(FontFactory.TIMES_BOLD, 8.5f, Color.BLACK);
            Font fMetaLbl = FontFactory.getFont(FontFactory.TIMES_BOLD, 8f, Color.BLACK);
            Font fMetaVal = FontFactory.getFont(FontFactory.TIMES_ROMAN, 8f, Color.BLACK);
            Font fTblHead = FontFactory.getFont(FontFactory.TIMES_BOLD, 7f, Color.BLACK);
            Font fTblCell = FontFactory.getFont(FontFactory.TIMES_ROMAN, 7f, Color.BLACK);
            Font fTblBold = FontFactory.getFont(FontFactory.TIMES_BOLD, 7.5f, Color.BLACK);
            Font fFootSmall = FontFactory.getFont(FontFactory.TIMES_ROMAN, 7f, Color.BLACK);
            Font fFootBold = FontFactory.getFont(FontFactory.TIMES_BOLD, 8f, Color.BLACK);
            Font fFootBig = FontFactory.getFont(FontFactory.TIMES_BOLD, 9.5f, Color.BLACK);
            Font fPageNum = FontFactory.getFont(FontFactory.TIMES_ROMAN, 8f, Color.BLACK);

            String supName = supplier != null && !nz(supplier.getName()).isEmpty()
                    ? supplier.getName().toUpperCase()
                    : nz(purchase.getSupplierName()).toUpperCase();
            if (supName.isEmpty()) supName = "SUPPLIER TAX INVOICE";

            PdfPTable headerTable = buildHeaderTable(
                    purchase, company, supplier, supName,
                    fSupTitle, fSupSub, fSupInfo, fTaxInv, fHeadBold, fBody, fBodyBold, fMetaLbl, fMetaVal);
            headerTable.setTotalWidth(CONTENT_WIDTH);
            headerTable.setLockedWidth(true);
            float headerHeight = headerTable.getTotalHeight();

            PdfPTable footerTable = buildFooterTable(
                    purchase, company, supplier, supName,
                    fHeadBold, fFootBold, fFootSmall, fFootBig);
            footerTable.setTotalWidth(CONTENT_WIDTH);
            footerTable.setLockedWidth(true);
            float footerHeight = footerTable.getTotalHeight();

            float topMargin = 16f + headerHeight + 4f;
            float bottomMargin = 22f + footerHeight + 8f;

            Document doc = new Document(PageSize.A4, MARGIN_LEFT, MARGIN_RIGHT, topMargin, bottomMargin);
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                PdfWriter writer = PdfWriter.getInstance(doc, fos);
                writer.setPageEvent(new InvoicePageEventHelper(headerTable, footerTable, fPageNum));
                doc.open();

                // 1. Items Table (16 columns, repeating header row, borderless data rows)
                // UOM is wide enough for "BOX(24)" on one line
                float[] widths = {3.5f, 17.3f, 7.2f, 5.5f, 6.2f, 4.0f, 5.7f, 6.0f, 6.8f, 5.0f, 6.8f, 4.2f, 5.5f, 4.2f, 5.5f, 7.6f};
                PdfPTable itemsTbl = new PdfPTable(widths);
                itemsTbl.setWidthPercentage(100);
                itemsTbl.setHeaderRows(1);

                String[] headers = {
                        "S.No", "Item Description", "HSN\nCode", "MRP", "Landed\nCost", "Qty", "UOM",
                        "Rate\n(Rs.)", "Basic\nAmt\n(Rs.)", "Dis\nAmt", "Taxable\nValue", "SGST\n%",
                        "SGST\nAmount", "CGST\n%", "CGST\nAmount", "Total\nAmount"
                };
                int[] hAlign = {
                        Element.ALIGN_CENTER, Element.ALIGN_LEFT, Element.ALIGN_CENTER, Element.ALIGN_RIGHT,
                        Element.ALIGN_RIGHT, Element.ALIGN_RIGHT, Element.ALIGN_CENTER, Element.ALIGN_RIGHT,
                        Element.ALIGN_RIGHT, Element.ALIGN_RIGHT, Element.ALIGN_RIGHT, Element.ALIGN_RIGHT,
                        Element.ALIGN_RIGHT, Element.ALIGN_RIGHT, Element.ALIGN_RIGHT, Element.ALIGN_RIGHT
                };
                for (int i = 0; i < headers.length; i++) {
                    PdfPCell hc = new PdfPCell(new Phrase(headers[i], fTblHead));
                    hc.setHorizontalAlignment(hAlign[i]);
                    hc.setVerticalAlignment(Element.ALIGN_TOP);
                    hc.setBorder(Rectangle.BOTTOM);
                    hc.setBorderWidthBottom(0.8f);
                    hc.setBorderColor(Color.BLACK);
                    hc.setPaddingTop(3f);
                    hc.setPaddingBottom(4f);
                    hc.setPaddingLeft(2f);
                    hc.setPaddingRight(2f);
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
                                ? "BOX(" + it.getPackSize() + ")"
                                : "EA";

                        totalQty += it.getQty();
                        totalBasic += basicAmt;
                        totalDis += disAmt;
                        totalTaxable += taxable;
                        totalSgst += halfTax;
                        totalCgst += halfTax;
                        totalLineSum += lineTot;

                        itemsTbl.addCell(itemCell(String.valueOf(sno++), fTblCell, Element.ALIGN_CENTER));
                        itemsTbl.addCell(itemCell(nz(it.getProductName()), fTblCell, Element.ALIGN_LEFT));
                        itemsTbl.addCell(itemCell(nz(it.getHsn()), fTblCell, Element.ALIGN_CENTER));
                        itemsTbl.addCell(itemCell(plain2(it.getMrp()), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(plain2(landed), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(String.valueOf(it.getQty()), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(uom, fTblCell, Element.ALIGN_CENTER));
                        itemsTbl.addCell(itemCell(plain2(it.getPurchaseRate()), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(plain2(basicAmt), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(plain2(disAmt), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(plain2(taxable), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(plain2(halfPct), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(plain2(halfTax), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(plain2(halfPct), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(plain2(halfTax), fTblCell, Element.ALIGN_RIGHT));
                        itemsTbl.addCell(itemCell(plain2(lineTot), fTblCell, Element.ALIGN_RIGHT));
                    }
                }

                // Grand Total Row (top + bottom horizontal rule, no vertical lines)
                PdfPCell gtBlank = grandTotalCell("", fTblBold, Element.ALIGN_CENTER);
                PdfPCell gtLabel = grandTotalCell("Grand Total", fTblBold, Element.ALIGN_LEFT);
                gtLabel.setColspan(4);

                itemsTbl.addCell(gtBlank);
                itemsTbl.addCell(gtLabel);
                itemsTbl.addCell(grandTotalCell(String.valueOf(totalQty), fTblBold, Element.ALIGN_RIGHT));
                itemsTbl.addCell(grandTotalCell("", fTblBold, Element.ALIGN_CENTER));
                itemsTbl.addCell(grandTotalCell("", fTblBold, Element.ALIGN_RIGHT));
                itemsTbl.addCell(grandTotalCell(dec2(totalBasic), fTblBold, Element.ALIGN_RIGHT));
                itemsTbl.addCell(grandTotalCell(dec2(totalDis), fTblBold, Element.ALIGN_RIGHT));
                itemsTbl.addCell(grandTotalCell(dec2(totalTaxable), fTblBold, Element.ALIGN_RIGHT));
                itemsTbl.addCell(grandTotalCell("", fTblBold, Element.ALIGN_RIGHT));
                itemsTbl.addCell(grandTotalCell(dec2(totalSgst), fTblBold, Element.ALIGN_RIGHT));
                itemsTbl.addCell(grandTotalCell("", fTblBold, Element.ALIGN_RIGHT));
                itemsTbl.addCell(grandTotalCell(dec2(totalCgst), fTblBold, Element.ALIGN_RIGHT));
                itemsTbl.addCell(grandTotalCell(dec2(totalLineSum), fTblBold, Element.ALIGN_RIGHT));

                doc.add(itemsTbl);

                // 2. Right-aligned Summary Values (TCS, Discount, Roundoff, Total Invoice Value)
                PdfPTable sumTbl = new PdfPTable(new float[]{64f, 24f, 12f});
                sumTbl.setWidthPercentage(100);
                sumTbl.setSpacingBefore(4f);

                addSummaryRow(sumTbl, "Total TCS Value", dec2(purchase.getTcsAmount()), fBodyBold);
                addSummaryRow(sumTbl, "Total Discount Value", dec2(purchase.getDiscount()), fBodyBold);
                addSummaryRow(sumTbl, "Total Roundoff Value", dec2(purchase.getRoundOff()), fBodyBold);
                addSummaryRow(sumTbl, "Total Invoice Value", dec2(purchase.getGrandTotal()), fBodyBold);
                doc.add(sumTbl);

                // 3. Total in Words + Transport / Payment Strip
                PdfPTable wordsAndTransport = new PdfPTable(new float[]{34f, 33f, 33f});
                wordsAndTransport.setWidthPercentage(100);
                wordsAndTransport.setSpacingBefore(10f);

                PdfPCell wordsCell = new PdfPCell(new Phrase(
                        "Total in Words [ " + amountInWords((long) Math.round(purchase.getGrandTotal())) + " Rupees Only ]",
                        fBodyBold));
                wordsCell.setColspan(3);
                wordsCell.setBorder(Rectangle.BOTTOM);
                wordsCell.setBorderWidthBottom(0.8f);
                wordsCell.setBorderColor(Color.BLACK);
                wordsCell.setPaddingTop(2f);
                wordsCell.setPaddingBottom(4f);
                wordsCell.setPaddingLeft(0f);
                wordsAndTransport.addCell(wordsCell);

                String despatchFrom = supplier != null && !nz(supplier.getAddress()).isEmpty()
                        ? firstSegment(supplier.getAddress())
                        : "";
                String vehNo = nz(purchase.getVehicleNo());
                String ewayNo = nz(purchase.getEwayBillNo());

                wordsAndTransport.addCell(stripCell("Despatch From - " + despatchFrom, fBodyBold, Element.ALIGN_LEFT));
                wordsAndTransport.addCell(stripCell("Vehicle No - " + vehNo, fBodyBold, Element.ALIGN_LEFT));
                wordsAndTransport.addCell(stripCell("E-Way Bill No - " + ewayNo, fBodyBold, Element.ALIGN_RIGHT));

                doc.add(wordsAndTransport);
                doc.close();
                return outFile.length() > 0;
            }
        } catch (Exception e) {
            logger.error("Failed generating purchase PDF {}", outFile, e);
            return false;
        }
    }

    private static PdfPTable buildHeaderTable(
            Purchase purchase,
            CompanySettings company,
            Supplier supplier,
            String supName,
            Font fSupTitle,
            Font fSupSub,
            Font fSupInfo,
            Font fTaxInv,
            Font fHeadBold,
            Font fBody,
            Font fBodyBold,
            Font fMetaLbl,
            Font fMetaVal
    ) {
        PdfPTable wrapper = new PdfPTable(1);
        wrapper.setWidthPercentage(100);

        // Top Supplier Banner
        PdfPCell bannerCell = new PdfPCell();
        bannerCell.setBorder(Rectangle.BOTTOM);
        bannerCell.setBorderWidthBottom(0.8f);
        bannerCell.setBorderColor(Color.BLACK);
        bannerCell.setPaddingTop(0f);
        bannerCell.setPaddingBottom(5f);
        bannerCell.setPaddingLeft(0f);
        bannerCell.setPaddingRight(0f);

        Paragraph pSup = new Paragraph(supName, fSupTitle);
        pSup.setAlignment(Element.ALIGN_CENTER);
        pSup.setLeading(18f);
        bannerCell.addElement(pSup);

        if (supplier != null) {
            if (!nz(supplier.getCode()).isEmpty()) {
                Paragraph pCode = new Paragraph("Supplier Code: " + nz(supplier.getCode()), fSupSub);
                pCode.setAlignment(Element.ALIGN_CENTER);
                pCode.setLeading(11f);
                bannerCell.addElement(pCode);
            }
            if (!nz(supplier.getAddress()).isEmpty()) {
                Paragraph pAddr = new Paragraph("Branch/Depot:" + nz(supplier.getAddress()), fSupInfo);
                pAddr.setAlignment(Element.ALIGN_CENTER);
                pAddr.setLeading(10.5f);
                bannerCell.addElement(pAddr);
            }
            if (!nz(supplier.getMobile()).isEmpty()) {
                Paragraph pPh = new Paragraph("Ph:" + nz(supplier.getMobile()), fSupInfo);
                pPh.setAlignment(Element.ALIGN_CENTER);
                pPh.setLeading(10.5f);
                bannerCell.addElement(pPh);
            }
            String supGstin = nz(supplier.getGstin());
            String stateCode = supGstin.length() >= 2 ? "State Code-" + supGstin.substring(0, 2) : "";
            String taxLine = joinParts(",",
                    !supGstin.isEmpty() ? "GSTIN:" + supGstin : "",
                    !nz(supplier.getPan()).isEmpty() ? "PAN:" + nz(supplier.getPan()) : "",
                    stateCode);
            if (!taxLine.isEmpty()) {
                Paragraph pTax = new Paragraph(taxLine, fSupInfo);
                pTax.setAlignment(Element.ALIGN_CENTER);
                pTax.setLeading(10.5f);
                bannerCell.addElement(pTax);
            }
        } else if (!nz(purchase.getSupplierGstin()).isEmpty()) {
            Paragraph pTax = new Paragraph("GSTIN:" + nz(purchase.getSupplierGstin()), fSupInfo);
            pTax.setAlignment(Element.ALIGN_CENTER);
            pTax.setLeading(10.5f);
            bannerCell.addElement(pTax);
        }
        wrapper.addCell(bannerCell);

        // TAX INVOICE title
        PdfPCell titleCell = new PdfPCell(new Phrase("TAX INVOICE", fTaxInv));
        titleCell.setBorder(Rectangle.NO_BORDER);
        titleCell.setHorizontalAlignment(Element.ALIGN_CENTER);
        titleCell.setPaddingTop(4f);
        titleCell.setPaddingBottom(3f);
        wrapper.addCell(titleCell);

        // 3-Column Billing Address | Shipping Address | Invoice Metadata
        PdfPTable metaTbl = new PdfPTable(new float[]{34f, 34f, 32f});
        metaTbl.setWidthPercentage(100);

        String compName = nz(company.getCompanyName()).isEmpty() ? "Annachi Supermarket" : nz(company.getCompanyName());
        String compAddr = nz(company.getAddress()).isEmpty() ? "2/89, SOUTH STREET, Saluppapillayarnatham" : nz(company.getAddress());
        String compCity = nz(company.getCity()).isEmpty() ? "Madurai" : nz(company.getCity());
        String compState = nz(company.getState()).isEmpty() ? "Tamil Nadu" : nz(company.getState());
        String compPin = nz(company.getPinCode()).isEmpty() ? "625706" : nz(company.getPinCode());
        String compPhone = nz(company.getPhone()).isEmpty() ? "7871745188" : nz(company.getPhone());
        String compGstin = nz(company.getGstin()).isEmpty() ? "33OCTPK5827E1Z2" : nz(company.getGstin());
        String compFssai = nz(company.getFssai());
        String stateCode = compGstin.length() >= 2 ? compGstin.substring(0, 2) : "33";

        PdfPCell cBill = buildAddressCell("Billing Address:", compName, compAddr, compCity, compPin, compState, stateCode, compPhone, compGstin, compFssai, true, fHeadBold, fBody, fBodyBold);
        PdfPCell cShip = buildAddressCell("Shipping Address:", compName, compAddr, compCity, compPin, compState, stateCode, compPhone, compGstin, "", false, fHeadBold, fBody, fBodyBold);

        PdfPCell cMeta = new PdfPCell();
        cMeta.setBorder(Rectangle.BOTTOM);
        cMeta.setBorderWidthBottom(0.8f);
        cMeta.setBorderColor(Color.BLACK);
        cMeta.setPaddingTop(1f);
        cMeta.setPaddingBottom(5f);
        cMeta.setPaddingLeft(4f);
        cMeta.setPaddingRight(0f);

        PdfPTable kvTbl = new PdfPTable(new float[]{40f, 6f, 54f});
        kvTbl.setWidthPercentage(100);
        addKvRow(kvTbl, "Invoice No", nz(purchase.getInvoiceNo()), fMetaLbl, fMetaVal);
        addKvRow(kvTbl, "Invoice Date", fmtDate(purchase.getInvoiceDate()), fMetaLbl, fMetaVal);
        addKvRow(kvTbl, "Invoice Time", fmtTime(purchase.getCreatedAt()), fMetaLbl, fMetaVal);
        addKvRow(kvTbl, "PO No", nz(purchase.getPoNo()), fMetaLbl, fMetaVal);
        addKvRow(kvTbl, "PO Date", fmtDate(purchase.getPoDate()), fMetaLbl, fMetaVal);
        addKvRow(kvTbl, "Due Date", fmtDate(purchase.getDueDate()), fMetaLbl, fMetaVal);
        addKvRow(kvTbl, "Payment Mode", nz(purchase.getStatus()), fMetaLbl, fMetaVal);
        cMeta.addElement(kvTbl);

        metaTbl.addCell(cBill);
        metaTbl.addCell(cShip);
        metaTbl.addCell(cMeta);

        PdfPCell metaWrap = new PdfPCell(metaTbl);
        metaWrap.setBorder(Rectangle.NO_BORDER);
        metaWrap.setPadding(0f);
        wrapper.addCell(metaWrap);

        return wrapper;
    }

    private static PdfPCell buildAddressCell(
            String heading,
            String compName,
            String compAddr,
            String compCity,
            String compPin,
            String compState,
            String stateCode,
            String compPhone,
            String compGstin,
            String compFssai,
            boolean includeFssai,
            Font fHeadBold,
            Font fBody,
            Font fBodyBold
    ) {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderWidthBottom(0.8f);
        cell.setBorderColor(Color.BLACK);
        cell.setPaddingTop(1f);
        cell.setPaddingBottom(5f);
        cell.setPaddingLeft(0f);
        cell.setPaddingRight(6f);

        Paragraph pHead = new Paragraph(heading, fHeadBold);
        pHead.setLeading(10.5f);
        cell.addElement(pHead);

        Paragraph pName = new Paragraph(compName, fBody);
        pName.setLeading(10.5f);
        cell.addElement(pName);

        Paragraph pAddr = new Paragraph(compAddr, fBody);
        pAddr.setLeading(10.5f);
        cell.addElement(pAddr);

        Paragraph pCityPin = new Paragraph(compCity + "-" + compPin, fBodyBold);
        pCityPin.setLeading(11f);
        pCityPin.setSpacingBefore(3f);
        cell.addElement(pCityPin);

        Paragraph pState = new Paragraph(compCity + "-" + compState + "-" + stateCode, fBodyBold);
        pState.setLeading(10.5f);
        cell.addElement(pState);

        Paragraph pPh = new Paragraph("Ph - " + compPhone, fBodyBold);
        pPh.setLeading(10.5f);
        cell.addElement(pPh);

        Paragraph pGst = new Paragraph("GSTIN : " + compGstin, fBody);
        pGst.setLeading(10.5f);
        cell.addElement(pGst);

        if (includeFssai) {
            Paragraph pFssai = new Paragraph("FSSAI No : " + compFssai, fBody);
            pFssai.setLeading(10.5f);
            cell.addElement(pFssai);
        }
        return cell;
    }

    private static PdfPTable buildFooterTable(
            Purchase purchase,
            CompanySettings company,
            Supplier supplier,
            String supName,
            Font fHeadBold,
            Font fFootBold,
            Font fFootSmall,
            Font fFootBig
    ) {
        PdfPTable sigTbl = new PdfPTable(new float[]{34f, 33f, 33f});
        sigTbl.setWidthPercentage(100);

        // Left: Supplier Signature + Address
        PdfPCell cLeft = new PdfPCell();
        cLeft.setBorder(Rectangle.TOP);
        cLeft.setBorderWidthTop(0.8f);
        cLeft.setBorderColor(Color.BLACK);
        cLeft.setPaddingTop(4f);
        cLeft.setPaddingBottom(2f);
        cLeft.setPaddingLeft(0f);
        cLeft.setPaddingRight(4f);

        Paragraph pFor = new Paragraph("For " + supName, fHeadBold);
        pFor.setLeading(10.5f);
        cLeft.addElement(pFor);

        Paragraph pAuth = new Paragraph("Authorized Signatory", fHeadBold);
        pAuth.setSpacingBefore(22f);
        pAuth.setLeading(10.5f);
        cLeft.addElement(pAuth);

        if (supplier != null) {
            if (!nz(supplier.getAddress()).isEmpty()) {
                Paragraph pSupAddr = new Paragraph(nz(supplier.getAddress()), fFootSmall);
                pSupAddr.setLeading(9f);
                cLeft.addElement(pSupAddr);
            }
            String contact = joinParts(" | ",
                    !nz(supplier.getMobile()).isEmpty() ? "Ph: " + nz(supplier.getMobile()) : "",
                    !nz(supplier.getGstin()).isEmpty() ? "GSTIN: " + nz(supplier.getGstin()) : "");
            if (!contact.isEmpty()) {
                Paragraph pCon = new Paragraph(contact, fFootSmall);
                pCon.setLeading(9f);
                cLeft.addElement(pCon);
            }
        }

        // Center: Jurisdiction / Payment Info / Remarks
        String city = !nz(company.getCity()).isEmpty() ? nz(company.getCity()) : "Madurai";
        PdfPCell cMid = new PdfPCell();
        cMid.setBorder(Rectangle.TOP);
        cMid.setBorderWidthTop(0.8f);
        cMid.setBorderColor(Color.BLACK);
        cMid.setPaddingTop(4f);
        cMid.setPaddingBottom(2f);
        cMid.setPaddingLeft(4f);
        cMid.setPaddingRight(4f);

        Paragraph pJur = new Paragraph("Subject to " + city + " Jurisdiction", fFootBold);
        pJur.setAlignment(Element.ALIGN_CENTER);
        pJur.setLeading(10.5f);
        cMid.addElement(pJur);

        String paySummary = "Paid: Rs." + dec2(purchase.getPaidAmount()) + "  |  Due: Rs." + dec2(purchase.getBalanceAmount());
        Paragraph pPay = new Paragraph(paySummary, fFootBold);
        pPay.setAlignment(Element.ALIGN_CENTER);
        pPay.setSpacingBefore(8f);
        pPay.setLeading(10.5f);
        cMid.addElement(pPay);

        String noteLine = !nz(purchase.getNotes()).isEmpty()
                ? nz(purchase.getNotes())
                : "Goods Received in Good Condition";
        Paragraph pNote = new Paragraph(noteLine, fFootBig);
        pNote.setAlignment(Element.ALIGN_CENTER);
        pNote.setSpacingBefore(12f);
        pNote.setLeading(11.5f);
        cMid.addElement(pNote);

        // Right: Acknowledgment
        PdfPCell cRight = new PdfPCell();
        cRight.setBorder(Rectangle.TOP);
        cRight.setBorderWidthTop(0.8f);
        cRight.setBorderColor(Color.BLACK);
        cRight.setPaddingTop(4f);
        cRight.setPaddingBottom(2f);
        cRight.setPaddingLeft(8f);
        cRight.setPaddingRight(0f);

        Paragraph pAck = new Paragraph("Acknowledgment", fHeadBold);
        pAck.setAlignment(Element.ALIGN_CENTER);
        pAck.setLeading(10.5f);
        cRight.addElement(pAck);

        Paragraph pUnl = new Paragraph("Lorry Unloading Date:", fFootBold);
        pUnl.setSpacingBefore(10f);
        pUnl.setLeading(10.5f);
        cRight.addElement(pUnl);

        Paragraph pTime = new Paragraph("Time:", fFootBold);
        pTime.setSpacingBefore(8f);
        pTime.setLeading(10.5f);
        cRight.addElement(pTime);

        Paragraph pCustSig = new Paragraph("Customer Signature With Seal", fFootBold);
        pCustSig.setSpacingBefore(10f);
        pCustSig.setLeading(10.5f);
        cRight.addElement(pCustSig);

        sigTbl.addCell(cLeft);
        sigTbl.addCell(cMid);
        sigTbl.addCell(cRight);

        return sigTbl;
    }

    private static void addKvRow(PdfPTable tbl, String key, String val, Font fLbl, Font fVal) {
        PdfPCell c1 = new PdfPCell(new Phrase(key, fLbl));
        c1.setBorder(Rectangle.NO_BORDER);
        c1.setPadding(1f);
        c1.setPaddingLeft(0f);

        PdfPCell c2 = new PdfPCell(new Phrase(":", fLbl));
        c2.setBorder(Rectangle.NO_BORDER);
        c2.setHorizontalAlignment(Element.ALIGN_CENTER);
        c2.setPadding(1f);

        PdfPCell c3 = new PdfPCell(new Phrase(val == null ? "" : val, fVal));
        c3.setBorder(Rectangle.NO_BORDER);
        c3.setPadding(1f);
        c3.setPaddingRight(0f);

        tbl.addCell(c1);
        tbl.addCell(c2);
        tbl.addCell(c3);
    }

    private static PdfPCell itemCell(String txt, Font font, int align) {
        PdfPCell c = new PdfPCell(new Phrase(txt == null ? "" : txt, font));
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_TOP);
        c.setBorder(Rectangle.NO_BORDER);
        c.setPaddingTop(3.5f);
        c.setPaddingBottom(3.5f);
        c.setPaddingLeft(2f);
        c.setPaddingRight(2f);
        return c;
    }

    private static PdfPCell grandTotalCell(String txt, Font font, int align) {
        PdfPCell c = new PdfPCell(new Phrase(txt == null ? "" : txt, font));
        c.setHorizontalAlignment(align);
        c.setVerticalAlignment(Element.ALIGN_MIDDLE);
        c.setBorder(Rectangle.TOP | Rectangle.BOTTOM);
        c.setBorderWidthTop(0.8f);
        c.setBorderWidthBottom(0.8f);
        c.setBorderColor(Color.BLACK);
        c.setPaddingTop(4f);
        c.setPaddingBottom(4f);
        c.setPaddingLeft(2f);
        c.setPaddingRight(2f);
        return c;
    }

    private static void addSummaryRow(PdfPTable tbl, String label, String value, Font font) {
        PdfPCell c1 = new PdfPCell(new Phrase("", font));
        c1.setBorder(Rectangle.NO_BORDER);
        c1.setPadding(1.5f);

        PdfPCell c2 = new PdfPCell(new Phrase(label, font));
        c2.setBorder(Rectangle.NO_BORDER);
        c2.setHorizontalAlignment(Element.ALIGN_LEFT);
        c2.setPadding(1.5f);

        PdfPCell c3 = new PdfPCell(new Phrase(value, font));
        c3.setBorder(Rectangle.NO_BORDER);
        c3.setHorizontalAlignment(Element.ALIGN_RIGHT);
        c3.setPadding(1.5f);
        c3.setPaddingRight(2f);

        tbl.addCell(c1);
        tbl.addCell(c2);
        tbl.addCell(c3);
    }

    private static PdfPCell stripCell(String txt, Font font, int align) {
        PdfPCell c = new PdfPCell(new Phrase(txt, font));
        c.setBorder(Rectangle.NO_BORDER);
        c.setHorizontalAlignment(align);
        c.setPaddingTop(4f);
        c.setPaddingBottom(4f);
        c.setPaddingLeft(0f);
        c.setPaddingRight(0f);
        return c;
    }

    /**
     * Renders repeating top header, bottom signature/acknowledgment footer, and "Page X of Y" on every page.
     */
    private static class InvoicePageEventHelper extends PdfPageEventHelper {
        private final PdfPTable headerTable;
        private final PdfPTable footerTable;
        private final Font pageFont;
        private PdfTemplate totalPagesTemplate;
        private BaseFont baseFont;

        InvoicePageEventHelper(PdfPTable headerTable, PdfPTable footerTable, Font pageFont) {
            this.headerTable = headerTable;
            this.footerTable = footerTable;
            this.pageFont = pageFont;
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            totalPagesTemplate = writer.getDirectContent().createTemplate(24, 12);
            baseFont = pageFont.getCalculatedBaseFont(false);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();

            // Draw repeating header at top
            float headerTopY = document.getPageSize().getTop() - 16f;
            headerTable.writeSelectedRows(0, -1, document.leftMargin(), headerTopY, cb);

            // Draw repeating footer above Page X of Y
            float footerTopY = 22f + footerTable.getTotalHeight();
            footerTable.writeSelectedRows(0, -1, document.leftMargin(), footerTopY, cb);

            // Draw "Page X of Y" centered at bottom
            String text = "Page " + writer.getPageNumber() + " of ";
            float textWidth = baseFont.getWidthPoint(text, 8f);
            float totalWidth = textWidth + 12f;
            float startX = (document.getPageSize().getWidth() - totalWidth) / 2f;
            float y = 10f;

            cb.beginText();
            cb.setFontAndSize(baseFont, 8f);
            cb.setTextMatrix(startX, y);
            cb.showText(text);
            cb.endText();

            cb.addTemplate(totalPagesTemplate, startX + textWidth, y);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            totalPagesTemplate.beginText();
            totalPagesTemplate.setFontAndSize(baseFont, 8f);
            totalPagesTemplate.setTextMatrix(0, 0);
            totalPagesTemplate.showText(String.valueOf(writer.getPageNumber() - 1));
            totalPagesTemplate.endText();
        }
    }

    private static void openInViewer(File file) throws Exception {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            Desktop.getDesktop().open(file);
        }
    }

    private static String dec2(double v) {
        return DEC_2.format(v);
    }

    private static String plain2(double v) {
        return PLAIN_2.format(v);
    }

    private static String fmtDate(String iso) {
        String s = nz(iso);
        if (s.isEmpty()) return "";
        try {
            return LocalDate.parse(s.substring(0, 10)).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));
        } catch (Exception e) {
            return s;
        }
    }

    private static String fmtTime(String createdAt) {
        String s = nz(createdAt);
        if (!s.isEmpty()) {
            try {
                if (s.length() >= 19) {
                    String norm = s.replace(' ', 'T').substring(0, 19);
                    return LocalDateTime.parse(norm).format(DateTimeFormatter.ofPattern("HH:mm:ss"));
                }
            } catch (Exception ignored) {}
        }
        return LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
    }

    private static String firstSegment(String addr) {
        String s = nz(addr);
        int comma = s.indexOf(',');
        return comma > 0 ? s.substring(0, comma).trim() : s;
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
