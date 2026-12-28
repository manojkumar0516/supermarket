package com.cooldrinks.erp.service;

import com.cooldrinks.erp.model.*;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.repository.ProductRepository;
import com.cooldrinks.erp.repository.SalesRepository;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import com.cooldrinks.erp.config.AppConfig;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextInputDialog;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.io.File;
import java.io.FileOutputStream;
import java.util.*;

public class PrintService {
    private static final Logger logger = LoggerFactory.getLogger(PrintService.class);
    private final SettingsRepository settingsRepository = new SettingsRepository();
    private final CustomerRepository customerRepository = new CustomerRepository();
    private final ProductRepository productRepository = new ProductRepository();
    private final SalesRepository salesRepository = new SalesRepository();

    public void ensureSaleItemsLoaded(Sale sale) {
        if (sale == null) return;
        if (sale.getItems() == null || sale.getItems().isEmpty()) {
            if (sale.getId() > 0) {
                List<SaleItem> items = salesRepository.findSaleItemsBySaleId(sale.getId());
                sale.setItems(items);
            } else if (sale.getInvoiceNo() != null && !sale.getInvoiceNo().trim().isEmpty()) {
                salesRepository.getSaleByInvoiceNo(sale.getInvoiceNo()).ifPresent(s -> {
                    if (s.getItems() != null && !s.getItems().isEmpty()) {
                        sale.setItems(s.getItems());
                    }
                });
            }
        }
    }

    public String generateInvoiceHtml(Sale sale) {
        ensureSaleItemsLoaded(sale);
        CompanySettings company = settingsRepository.getCompanySettings();
        Customer customer = null;
        if (sale.getCustomerId() > 0) {
            customer = customerRepository.findById(sale.getCustomerId()).orElse(null);
        }

        // Customer details extraction
        String custName = sale.getCustomerName() != null ? sale.getCustomerName().toUpperCase() : "COUNTER CUSTOMER";
        String custAddress = "";
        String custCityPin = "";
        String custPhone = "";
        String custGst = sale.getCustomerGstin() != null ? sale.getCustomerGstin().toUpperCase() : "";

        if (customer != null) {
            if (customer.getBusinessName() != null && !customer.getBusinessName().trim().isEmpty()) {
                custName = customer.getBusinessName().toUpperCase();
            } else if (customer.getName() != null && !customer.getName().trim().isEmpty()) {
                custName = customer.getName().toUpperCase();
            }
            if (customer.getAddress() != null) custAddress = customer.getAddress().toUpperCase();
            if (customer.getArea() != null && !customer.getArea().isEmpty()) {
                if (!custAddress.isEmpty()) custAddress += ", " + customer.getArea().toUpperCase();
                else custAddress = customer.getArea().toUpperCase();
            }
            
            StringBuilder cityPin = new StringBuilder();
            if (customer.getCity() != null) cityPin.append(customer.getCity().toUpperCase());
            if (customer.getPin() != null && !customer.getPin().isEmpty()) {
                if (cityPin.length() > 0) cityPin.append(" ");
                cityPin.append(customer.getPin());
            }
            custCityPin = cityPin.toString();

            if (customer.getMobile() != null) custPhone = customer.getMobile();
            if ((custGst == null || custGst.isEmpty()) && customer.getGstin() != null) {
                custGst = customer.getGstin().toUpperCase();
            }
        }

        // Build item rows and calculate Box / Pcs totals & GST summary breakdown
        StringBuilder itemRowsHtml = new StringBuilder();
        int sNo = 1;
        int totalBoxes = 0;
        int totalPcs = 0;
        int totalItemCount = sale.getItems() != null ? sale.getItems().size() : 0;

        // Group GST rates for summary
        Map<Double, GstTaxSummary> gstMap = new LinkedHashMap<>();

        if (sale.getItems() != null) {
            for (SaleItem item : sale.getItems()) {
                Product product = null;
                if (item.getProductId() > 0) {
                    product = productRepository.findById(item.getProductId()).orElse(null);
                }

                String hsn = item.getHsn();
                if (hsn == null || hsn.trim().isEmpty()) {
                    hsn = product != null && product.getHsnCode() != null ? product.getHsnCode() : "22021010";
                }

                double mrpVal = (product != null && product.getMrp() > 0) ? product.getMrp() : item.getRate();

                // Quantity breakdown into BOX / PCS
                String boxStr = "";
                String pcsStr = "";
                String unitStr = item.getUnit() != null ? item.getUnit().toUpperCase() : "";

                if (unitStr.contains("BOX") || unitStr.contains("CASE")) {
                    boxStr = String.valueOf(item.getQty());
                    totalBoxes += item.getQty();
                } else if (unitStr.contains("PCS") || unitStr.contains("BTL") || unitStr.contains("BOTTLE") || unitStr.contains("NO")) {
                    if (product != null && product.getPackSize() > 1) {
                        int boxes = item.getQty() / product.getPackSize();
                        int pcs = item.getQty() % product.getPackSize();
                        boxStr = boxes > 0 ? String.valueOf(boxes) : "";
                        pcsStr = pcs > 0 ? String.valueOf(pcs) : (boxes == 0 ? "0" : "");
                        totalBoxes += boxes;
                        totalPcs += pcs;
                    } else {
                        pcsStr = String.valueOf(item.getQty());
                        totalPcs += item.getQty();
                    }
                } else {
                    if (product != null && product.getPackSize() > 1) {
                        int boxes = item.getQty() / product.getPackSize();
                        int pcs = item.getQty() % product.getPackSize();
                        boxStr = boxes > 0 ? String.valueOf(boxes) : "";
                        pcsStr = pcs > 0 ? String.valueOf(pcs) : (boxes == 0 ? "0" : "");
                        totalBoxes += boxes;
                        totalPcs += pcs;
                    } else {
                        pcsStr = String.valueOf(item.getQty());
                        totalPcs += item.getQty();
                    }
                }

                double discountPercent = item.getDiscount();
                double gstRate = item.getGstPercent();

                final String finalHsn = hsn;
                GstTaxSummary summary = gstMap.computeIfAbsent(gstRate, k -> new GstTaxSummary(finalHsn, k));
                summary.taxableAmount += item.getTaxableAmount();
                summary.cgstAmount += item.getCgst();
                summary.sgstAmount += item.getSgst();

                String itemTitle = item.getProductName() != null ? item.getProductName().toUpperCase() : (product != null && product.getName() != null ? product.getName().toUpperCase() : "ITEM");
                double itemAmountWithoutGst = item.getTaxableAmount() > 0 ? item.getTaxableAmount() : (item.getQty() * item.getRate() - (item.getQty() * item.getRate() * (discountPercent / 100.0)));

                itemRowsHtml.append(String.format("""
                    <tr class="item-row">
                        <td style="text-align: center; border-right: 1px solid #000; padding: 4px 2px;">%d</td>
                        <td style="text-align: center; border-right: 1px solid #000; padding: 4px 2px;">%s</td>
                        <td style="text-align: left; border-right: 1px solid #000; padding: 4px 6px; font-weight: bold;">%s</td>
                        <td style="text-align: right; border-right: 1px solid #000; padding: 4px 4px;">%.2f</td>
                        <td style="text-align: center; border-right: 1px solid #000; padding: 4px 2px;">%s</td>
                        <td style="text-align: center; border-right: 1px solid #000; padding: 4px 2px;">%s</td>
                        <td style="text-align: right; border-right: 1px solid #000; padding: 4px 4px;">%.2f</td>
                        <td style="text-align: center; border-right: 1px solid #000; padding: 4px 2px;">%.1f</td>
                        <td style="text-align: center; border-right: 1px solid #000; padding: 4px 2px;">%.0f%%</td>
                        <td style="text-align: right; padding: 4px 6px; font-weight: bold;">%.2f</td>
                    </tr>
                """, sNo++, hsn, itemTitle, mrpVal, boxStr, pcsStr,
                     item.getRate(), discountPercent, gstRate, itemAmountWithoutGst));
            }
        }

        // Fill empty rows to make vertical lines go all the way down (min 12 rows)
        int minRows = 12;
        int emptyRowsCount = Math.max(0, minRows - totalItemCount);
        for (int i = 0; i < emptyRowsCount; i++) {
            itemRowsHtml.append("""
                <tr class="item-row filler-row">
                    <td style="border-right: 1px solid #000;">&nbsp;</td>
                    <td style="border-right: 1px solid #000;">&nbsp;</td>
                    <td style="border-right: 1px solid #000;">&nbsp;</td>
                    <td style="border-right: 1px solid #000;">&nbsp;</td>
                    <td style="border-right: 1px solid #000;">&nbsp;</td>
                    <td style="border-right: 1px solid #000;">&nbsp;</td>
                    <td style="border-right: 1px solid #000;">&nbsp;</td>
                    <td style="border-right: 1px solid #000;">&nbsp;</td>
                    <td style="border-right: 1px solid #000;">&nbsp;</td>
                    <td>&nbsp;</td>
                </tr>
            """);
        }

        double calcSubtotal = 0.0;
        double calcCgst = 0.0;
        double calcSgst = 0.0;
        double calcIgst = 0.0;

        if (sale.getItems() != null) {
            for (SaleItem item : sale.getItems()) {
                calcSubtotal += item.getTaxableAmount();
                calcCgst += item.getCgst();
                calcSgst += item.getSgst();
                calcIgst += item.getIgst();
            }
        }
        if (sale.getSubtotal() > 0) calcSubtotal = sale.getSubtotal();
        if (sale.getCgst() > 0) calcCgst = sale.getCgst();
        if (sale.getSgst() > 0) calcSgst = sale.getSgst();
        if (sale.getIgst() > 0) calcIgst = sale.getIgst();

        double totalTaxableAndTax = calcSubtotal + calcCgst + calcSgst + calcIgst;
        double grandTotal = sale.getGrandTotal() > 0 ? sale.getGrandTotal() : Math.round(totalTaxableAndTax);
        double roundOff = sale.getRoundOff() != 0 ? sale.getRoundOff() : (grandTotal - totalTaxableAndTax);

        StringBuilder summaryRowsHtml = new StringBuilder();

        summaryRowsHtml.append(String.format("""
            <tr class="summary-row" style="border-top: 1.5px solid #000;">
                <td colspan="4" style="border-right: 1px solid #000; padding: 4px 8px; text-align: right; font-weight: bold;">TOTAL QTY:</td>
                <td style="border-right: 1px solid #000; padding: 4px 2px; text-align: center; font-weight: bold;">%s</td>
                <td style="border-right: 1px solid #000; padding: 4px 2px; text-align: center; font-weight: bold;">%s</td>
                <td colspan="3" style="border-right: 1px solid #000; padding: 4px 8px; text-align: right; font-weight: bold;">SUBTOTAL / TAXABLE VALUE:</td>
                <td style="padding: 4px 6px; text-align: right; font-weight: bold;">%.2f</td>
            </tr>
        """, totalBoxes > 0 ? String.valueOf(totalBoxes) : "", totalPcs > 0 ? String.valueOf(totalPcs) : "", calcSubtotal));

        if (calcCgst > 0.001) {
            summaryRowsHtml.append(String.format("""
                <tr class="summary-row" style="font-style: italic;">
                    <td colspan="9" style="border-right: 1px solid #000; padding: 3px 8px; text-align: right; font-weight: bold;">OUTPUT CGST:</td>
                    <td style="padding: 3px 6px; text-align: right; font-weight: bold;">%.2f</td>
                </tr>
            """, calcCgst));
        }

        if (calcSgst > 0.001) {
            summaryRowsHtml.append(String.format("""
                <tr class="summary-row" style="font-style: italic;">
                    <td colspan="9" style="border-right: 1px solid #000; padding: 3px 8px; text-align: right; font-weight: bold;">OUTPUT SGST:</td>
                    <td style="padding: 3px 6px; text-align: right; font-weight: bold;">%.2f</td>
                </tr>
            """, calcSgst));
        }

        if (calcIgst > 0.001) {
            summaryRowsHtml.append(String.format("""
                <tr class="summary-row" style="font-style: italic;">
                    <td colspan="9" style="border-right: 1px solid #000; padding: 3px 8px; text-align: right; font-weight: bold;">OUTPUT IGST:</td>
                    <td style="padding: 3px 6px; text-align: right; font-weight: bold;">%.2f</td>
                </tr>
            """, calcIgst));
        }

        if (Math.abs(roundOff) >= 0.005) {
            summaryRowsHtml.append(String.format("""
                <tr class="summary-row" style="font-style: italic;">
                    <td colspan="9" style="border-right: 1px solid #000; padding: 3px 8px; text-align: right; font-weight: bold;">ROUND OFF:</td>
                    <td style="padding: 3px 6px; text-align: right; font-weight: bold;">%.2f</td>
                </tr>
            """, roundOff));
        }

        summaryRowsHtml.append(String.format("""
            <tr class="summary-row" style="font-size: 13px; background-color: #f8fafc; border-top: 1.5px solid #000;">
                <td colspan="9" style="border-right: 1px solid #000; padding: 5px 8px; text-align: right; font-weight: 900;">GRAND TOTAL (₹):</td>
                <td style="padding: 5px 6px; text-align: right; font-weight: 900; font-size: 14px;">%.2f</td>
            </tr>
        """, grandTotal));

        String pointsLine = loyaltyLine(sale);
        if (sale.getPointsValue() > 0.005) {
            summaryRowsHtml.append(String.format("""
                <tr class="summary-row">
                    <td colspan="9" style="border-right: 1px solid #000; padding: 3px 8px; text-align: right; font-weight: bold;">PAID BY POINTS (%d pts):</td>
                    <td style="padding: 3px 6px; text-align: right; font-weight: bold;">-%.2f</td>
                </tr>
            """, sale.getPointsRedeemed(), sale.getPointsValue()));
        }
        if (pointsLine != null) {
            summaryRowsHtml.append(String.format("""
                <tr class="summary-row">
                    <td colspan="10" style="padding: 3px 8px; text-align: center; font-weight: bold;">%s</td>
                </tr>
            """, pointsLine));
        }

        String companyName = company.getCompanyName() != null ? company.getCompanyName().toUpperCase() : "ANNACHI SUPERMARKET";
        String companyAddress = company.getAddress() != null ? company.getAddress().toUpperCase() : "";
        if (company.getCity() != null && !company.getCity().isEmpty()) {
            if (!companyAddress.isEmpty()) companyAddress += ", ";
            companyAddress += company.getCity().toUpperCase();
        }
        if (company.getPinCode() != null && !company.getPinCode().isEmpty()) {
            companyAddress += "-" + company.getPinCode();
        }

        String companyPhone = company.getPhone() != null ? company.getPhone() : "";
        String companyGst = company.getGstin() != null ? company.getGstin() : "";

        String html = String.format("""
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="UTF-8">
                <title>TAX INVOICE - %s</title>
                <style>
                    @page {
                        size: A5 landscape;
                        margin: 5mm;
                    }
                    * {
                        box-sizing: border-box;
                    }
                    body {
                        font-family: Arial, Helvetica, sans-serif;
                        margin: 0;
                        padding: 10px;
                        background: #ffffff;
                        color: #000000;
                        font-size: 11px;
                    }
                    .invoice-card {
                        background: #ffffff;
                        width: 100%%;
                        max-width: 820px;
                        margin: 0 auto;
                        border: 1.5px solid #000000;
                    }
                    .header-table {
                        width: 100%%;
                        border-collapse: collapse;
                        border-bottom: 1.5px solid #000000;
                    }
                    .company-name {
                        font-size: 20px;
                        font-weight: 900;
                        text-transform: uppercase;
                        letter-spacing: 0.5px;
                        color: #000000;
                    }
                    .company-address {
                        font-size: 10px;
                        font-weight: bold;
                        text-transform: uppercase;
                        margin-top: 3px;
                        color: #000000;
                    }
                    .company-contact {
                        font-size: 10px;
                        font-weight: bold;
                        margin-top: 2px;
                        color: #000000;
                    }
                    .badge-original {
                        border: 1.5px solid #000000;
                        padding: 2px 6px;
                        font-size: 9px;
                        font-weight: 900;
                        text-transform: uppercase;
                        display: inline-block;
                        margin-right: 4px;
                    }
                    .badge-invoice {
                        border: 1.5px solid #000000;
                        background-color: #000000;
                        color: #ffffff;
                        padding: 2px 6px;
                        font-size: 9px;
                        font-weight: 900;
                        text-transform: uppercase;
                        display: inline-block;
                    }
                    .bill-info-table {
                        width: 100%%;
                        border-collapse: collapse;
                        border-bottom: 1.5px solid #000000;
                    }
                    .items-table {
                        width: 100%%;
                        border-collapse: collapse;
                        table-layout: fixed;
                    }
                    .items-table th {
                        font-size: 10px;
                        font-weight: 900;
                        text-transform: uppercase;
                        background: #ffffff;
                        color: #000000;
                        border-bottom: 1.5px solid #000000;
                    }
                    .items-table td {
                        font-size: 11px;
                        color: #000000;
                        height: 22px;
                    }
                    .filler-row td {
                        height: 22px;
                    }
                    .summary-row td {
                        font-weight: 900;
                        font-size: 11px;
                        border-top: 1.5px solid #000000;
                        border-bottom: 1.5px solid #000000;
                    }
                    @media print {
                        body { background: #ffffff; padding: 0; }
                        .invoice-card { border: 1.5px solid #000000; box-shadow: none; width: 100%%; max-width: 100%%; }
                    }
                </style>
            </head>
            <body>
                <div class="invoice-card">
                    <!-- HEADER SECTION -->
                    <table class="header-table">
                        <tr>
                            <td style="padding: 8px 10px; vertical-align: top;">
                                <div class="company-name">%s</div>
                                <div class="company-address">%s</div>
                                <div class="company-contact">PH: %s | GST: %s</div>
                            </td>
                            <td style="padding: 8px 10px; vertical-align: top; text-align: right; width: 200px;">
                                <span class="badge-original">ORIGINAL COPY</span>
                                <span class="badge-invoice">TAX INVOICE</span>
                            </td>
                        </tr>
                    </table>

                    <!-- BILL TO & BILL DETAILS SECTION -->
                    <table class="bill-info-table">
                        <tr>
                            <td style="width: 55%%; padding: 8px 10px; vertical-align: top; border-right: 1.5px solid #000000;">
                                <div style="font-size: 9px; font-weight: bold; color: #333333; text-transform: uppercase;">BILL TO:</div>
                                <div style="font-size: 14px; font-weight: 900; text-transform: uppercase; color: #000000; margin-top: 2px;">%s</div>
                                %s
                                %s
                                %s
                                %s
                            </td>
                            <td style="width: 45%%; padding: 8px 10px; vertical-align: top;">
                                <table style="width: 100%%; border-collapse: collapse;">
                                    <tr>
                                        <td style="font-size: 13px; font-weight: 900; color: #000000; padding: 2px 0;">BILL NO:</td>
                                        <td style="font-size: 14px; font-weight: 900; color: #000000; padding: 2px 0;">%s</td>
                                    </tr>
                                    <tr>
                                        <td style="font-size: 12px; font-weight: 900; color: #000000; padding: 2px 0;">DATE:</td>
                                        <td style="font-size: 12px; font-weight: 900; color: #000000; padding: 2px 0;">%s</td>
                                    </tr>
                                    %s
                                </table>
                            </td>
                        </tr>
                    </table>

                    <!-- ITEMS TABLE -->
                    <table class="items-table">
                        <thead>
                            <tr>
                                <th style="width: 4%%; border-right: 1px solid #000; padding: 6px 2px; text-align: center;">#</th>
                                <th style="width: 11%%; border-right: 1px solid #000; padding: 6px 4px; text-align: center;">HSN</th>
                                <th style="width: 33%%; border-right: 1px solid #000; padding: 6px 6px; text-align: left;">ITEM NAME</th>
                                <th style="width: 9%%; border-right: 1px solid #000; padding: 6px 4px; text-align: right;">MRP</th>
                                <th style="width: 6%%; border-right: 1px solid #000; padding: 6px 2px; text-align: center;">BOX</th>
                                <th style="width: 6%%; border-right: 1px solid #000; padding: 6px 2px; text-align: center;">PCS</th>
                                <th style="width: 9%%; border-right: 1px solid #000; padding: 6px 4px; text-align: right;">RATE</th>
                                <th style="width: 5%%; border-right: 1px solid #000; padding: 6px 2px; text-align: center;">D%%</th>
                                <th style="width: 6%%; border-right: 1px solid #000; padding: 6px 2px; text-align: center;">GST%%</th>
                                <th style="width: 11%%; padding: 6px 6px; text-align: right;">AMOUNT</th>
                            </tr>
                        </thead>
                        <tbody>
                            %s
                        </tbody>
                        <tfoot>
                            %s
                        </tfoot>
                    </table>

                    <!-- CONTAINER & SUMMARY SECTION -->
                    <div style="padding: 8px 10px; border-top: 1px solid #000000;">
                        %s

                        <div style="margin-top: 6px; font-size: 11px; font-weight: bold;">
                            AMOUNT IN WORDS: <span style="font-weight: normal; text-transform: uppercase;">%s</span>
                        </div>

                        <!-- SIGNATURE BLOCK -->
                        <table style="width: 100%%; margin-top: 10px; border-collapse: collapse;">
                            <tr>
                                <td style="width: 50%%; vertical-align: bottom;">
                                </td>
                                <td style="width: 50%%; vertical-align: bottom; text-align: right; padding-top: 25px;">
                                    <div style="font-size: 11px; font-weight: bold;">For %s</div>
                                    <br/><br/>
                                    <div style="font-size: 10px; font-weight: bold; border-top: 1px dashed #000; display: inline-block; padding-top: 2px; width: 140px; text-align: center;">Authorized Signatory</div>
                                </td>
                            </tr>
                        </table>
                    </div>
                </div>
            </body>
            </html>
        """,
        sale.getInvoiceNo(),
        companyName,
        companyAddress.isEmpty() ? "VIRUDHUNAGAR, TAMIL NADU - 626001" : companyAddress,
        companyPhone,
        companyGst,
        custName,
        !custAddress.isEmpty() ? "<div style=\"font-size: 10px; font-weight: bold; text-transform: uppercase; color: #000000; margin-top: 2px;\">" + custAddress + "</div>" : "",
        !custCityPin.isEmpty() ? "<div style=\"font-size: 10px; font-weight: bold; text-transform: uppercase; color: #000000;\">" + custCityPin + "</div>" : "",
        !custPhone.isEmpty() ? "<div style=\"font-size: 10px; font-weight: bold; color: #000000; margin-top: 3px;\">PH: " + custPhone + "</div>" : "",
        !custGst.isEmpty() ? "<div style=\"font-size: 10px; font-weight: bold; color: #000000;\">GST: " + custGst + "</div>" : "",
        sale.getInvoiceNo(),
        FormatUtils.formatDate(sale.getInvoiceDate()),
        sale.getPaymentType() != null ? "<tr><td style=\"font-size: 11px; font-weight: bold; color: #000; padding: 2px 0;\">PAYMENT MODE:</td><td style=\"font-size: 11px; font-weight: bold; color: #000; padding: 2px 0;\">" + sale.getPaymentType() + "</td></tr>" : "",
        itemRowsHtml.toString(),
        summaryRowsHtml.toString(),
        (sale.getBottlesIssued() > 0 || sale.getBottlesReturned() > 0 || sale.getCratesIssued() > 0 || sale.getCratesReturned() > 0)
            ? String.format("<div style=\"font-size: 10px; font-weight: bold; background: #ffffff; border: 1px solid #000; padding: 4px 8px; margin-bottom: 6px;\">CONTAINER STATUS: Issued Bottles: %d | Returned Bottles: %d | Issued Crates: %d | Returned Crates: %d</div>",
                sale.getBottlesIssued(), sale.getBottlesReturned(), sale.getCratesIssued(), sale.getCratesReturned()) : "",
        FormatUtils.convertAmountToWords(grandTotal),
        companyName);

        return html;
    }

    /** Bill PDF in the shop's bill format (same as the printed bill). Used by Export PDF and WhatsApp. */
    public boolean generateInvoicePdf(Sale sale, File destinationFile) {
        ensureSaleItemsLoaded(sale);
        return ReceiptPrinter.savePdf(sale, destinationFile);
    }

    /** Full-page A4 GST tax invoice PDF (when "A4 Tax Invoice" is chosen). */
    public boolean generateA4InvoicePdf(Sale sale, File destinationFile) {
        ensureSaleItemsLoaded(sale);
        CompanySettings company = settingsRepository.getCompanySettings();
        Customer customer = null;
        if (sale.getCustomerId() > 0) {
            customer = customerRepository.findById(sale.getCustomerId()).orElse(null);
        }

        String companyName = company.getCompanyName() != null ? company.getCompanyName().toUpperCase() : "ANNACHI SUPERMARKET";
        String companyAddress = company.getAddress() != null ? company.getAddress().toUpperCase() : "";
        String companyPhone = company.getPhone() != null ? company.getPhone() : "";
        String companyGst = company.getGstin() != null ? company.getGstin() : "";

        String custName = sale.getCustomerName() != null ? sale.getCustomerName().toUpperCase() : "COUNTER CUSTOMER";
        String custAddress = "";
        String custPhone = "";
        String custGst = sale.getCustomerGstin() != null ? sale.getCustomerGstin().toUpperCase() : "";

        if (customer != null) {
            if (customer.getBusinessName() != null && !customer.getBusinessName().trim().isEmpty()) {
                custName = customer.getBusinessName().toUpperCase();
            } else if (customer.getName() != null && !customer.getName().trim().isEmpty()) {
                custName = customer.getName().toUpperCase();
            }
            if (customer.getAddress() != null) custAddress = customer.getAddress().toUpperCase();
            if (customer.getMobile() != null) custPhone = customer.getMobile();
            if ((custGst == null || custGst.isEmpty()) && customer.getGstin() != null) {
                custGst = customer.getGstin().toUpperCase();
            }
        }

        Document document = new Document(PageSize.A5.rotate(), 15, 15, 15, 15);
        try {
            PdfWriter.getInstance(document, new FileOutputStream(destinationFile));
            document.open();

            Font titleFont = new Font(Font.HELVETICA, 13, Font.BOLD, Color.BLACK);
            Font subTitleFont = new Font(Font.HELVETICA, 8, Font.NORMAL, Color.BLACK);
            Font boldFont = new Font(Font.HELVETICA, 9, Font.BOLD, Color.BLACK);
            Font regularFont = new Font(Font.HELVETICA, 8, Font.NORMAL, Color.BLACK);
            Font headerCellFont = new Font(Font.HELVETICA, 8, Font.BOLD, Color.BLACK);

            // Header Table (Company Details & Tax Invoice Badge)
            PdfPTable headerTable = new PdfPTable(2);
            headerTable.setWidthPercentage(100);
            headerTable.setWidths(new float[]{70, 30});

            PdfPCell cellLeft = new PdfPCell();
            cellLeft.setBorder(PdfPCell.NO_BORDER);
            cellLeft.addElement(new Paragraph(companyName, titleFont));
            cellLeft.addElement(new Paragraph(companyAddress, subTitleFont));
            cellLeft.addElement(new Paragraph("PH: " + companyPhone + " | GST: " + companyGst, subTitleFont));
            headerTable.addCell(cellLeft);

            PdfPCell cellRight = new PdfPCell();
            cellRight.setBorder(PdfPCell.NO_BORDER);
            Paragraph badge = new Paragraph("ORIGINAL COPY  TAX INVOICE", boldFont);
            badge.setAlignment(Element.ALIGN_RIGHT);
            cellRight.addElement(badge);
            headerTable.addCell(cellRight);

            document.add(headerTable);

            // Bill To & Bill Info Table
            PdfPTable infoTable = new PdfPTable(2);
            infoTable.setWidthPercentage(100);
            infoTable.setSpacingBefore(6);
            infoTable.setWidths(new float[]{55, 45});

            PdfPCell billToCell = new PdfPCell();
            billToCell.setPadding(5);
            billToCell.addElement(new Paragraph("BILL TO:", subTitleFont));
            billToCell.addElement(new Paragraph(custName, boldFont));
            if (!custAddress.isEmpty()) billToCell.addElement(new Paragraph(custAddress, regularFont));
            if (!custPhone.isEmpty()) billToCell.addElement(new Paragraph("PH: " + custPhone, regularFont));
            if (!custGst.isEmpty()) billToCell.addElement(new Paragraph("GST: " + custGst, regularFont));
            infoTable.addCell(billToCell);

            PdfPCell billMetaCell = new PdfPCell();
            billMetaCell.setPadding(5);
            billMetaCell.addElement(new Paragraph("BILL NO: " + sale.getInvoiceNo(), boldFont));
            billMetaCell.addElement(new Paragraph("DATE: " + FormatUtils.formatDate(sale.getInvoiceDate()), boldFont));
            if (sale.getPaymentType() != null) billMetaCell.addElement(new Paragraph("PAYMENT MODE: " + sale.getPaymentType(), regularFont));
            infoTable.addCell(billMetaCell);

            document.add(infoTable);

            // Item Table (10 columns: #, HSN, ITEM NAME, MRP, BOX, PCS, RATE, D%, GST%, AMOUNT)
            PdfPTable itemTable = new PdfPTable(10);
            itemTable.setWidthPercentage(100);
            itemTable.setSpacingBefore(6);
            itemTable.setWidths(new float[]{4, 11, 33, 9, 6, 6, 9, 5, 6, 11});

            String[] headers = {"#", "HSN", "ITEM NAME", "MRP", "BOX", "PCS", "RATE", "D%", "GST%", "AMOUNT"};
            for (String h : headers) {
                PdfPCell cell = new PdfPCell(new Phrase(h, headerCellFont));
                cell.setHorizontalAlignment(Element.ALIGN_CENTER);
                cell.setPadding(4);
                itemTable.addCell(cell);
            }

            int sNo = 1;
            int totalBoxes = 0;
            int totalPcs = 0;

            if (sale.getItems() != null) {
                for (SaleItem item : sale.getItems()) {
                    Product product = item.getProductId() > 0 ? productRepository.findById(item.getProductId()).orElse(null) : null;
                    String hsn = item.getHsn() != null ? item.getHsn() : (product != null && product.getHsnCode() != null ? product.getHsnCode() : "22021010");
                    double mrpVal = (product != null && product.getMrp() > 0) ? product.getMrp() : item.getRate();

                    String boxStr = "";
                    String pcsStr = "";
                    String unitStr = item.getUnit() != null ? item.getUnit().toUpperCase() : "";

                    if (unitStr.contains("BOX") || unitStr.contains("CASE")) {
                        boxStr = String.valueOf(item.getQty());
                        totalBoxes += item.getQty();
                    } else if (product != null && product.getPackSize() > 1) {
                        int boxes = item.getQty() / product.getPackSize();
                        int pcs = item.getQty() % product.getPackSize();
                        boxStr = boxes > 0 ? String.valueOf(boxes) : "";
                        pcsStr = pcs > 0 ? String.valueOf(pcs) : (boxes == 0 ? "0" : "");
                        totalBoxes += boxes;
                        totalPcs += pcs;
                    } else {
                        pcsStr = String.valueOf(item.getQty());
                        totalPcs += item.getQty();
                    }

                    String itemTitle = item.getProductName() != null ? item.getProductName().toUpperCase() : (product != null && product.getName() != null ? product.getName().toUpperCase() : "ITEM");
                    double itemAmountWithoutGst = item.getTaxableAmount() > 0 ? item.getTaxableAmount() : (item.getQty() * item.getRate() - (item.getQty() * item.getRate() * (item.getDiscount() / 100.0)));
                    itemTable.addCell(new PdfPCell(new Phrase(String.valueOf(sNo++), regularFont)));
                    itemTable.addCell(new PdfPCell(new Phrase(hsn, regularFont)));
                    itemTable.addCell(new PdfPCell(new Phrase(itemTitle, boldFont)));
                    itemTable.addCell(new PdfPCell(new Phrase(String.format("%.2f", mrpVal), regularFont)));
                    itemTable.addCell(new PdfPCell(new Phrase(boxStr, regularFont)));
                    itemTable.addCell(new PdfPCell(new Phrase(pcsStr, regularFont)));
                    itemTable.addCell(new PdfPCell(new Phrase(String.format("%.2f", item.getRate()), regularFont)));
                    itemTable.addCell(new PdfPCell(new Phrase(String.format("%.1f", item.getDiscount()), regularFont)));
                    itemTable.addCell(new PdfPCell(new Phrase(String.format("%.0f%%", item.getGstPercent()), regularFont)));
                    itemTable.addCell(new PdfPCell(new Phrase(String.format("%.2f", itemAmountWithoutGst), boldFont)));
                }
            }

            double pdfSubtotal = 0.0;
            double pdfCgst = 0.0;
            double pdfSgst = 0.0;
            double pdfIgst = 0.0;

            if (sale.getItems() != null) {
                for (SaleItem item : sale.getItems()) {
                    pdfSubtotal += item.getTaxableAmount();
                    pdfCgst += item.getCgst();
                    pdfSgst += item.getSgst();
                    pdfIgst += item.getIgst();
                }
            }
            if (sale.getSubtotal() > 0) pdfSubtotal = sale.getSubtotal();
            if (sale.getCgst() > 0) pdfCgst = sale.getCgst();
            if (sale.getSgst() > 0) pdfSgst = sale.getSgst();
            if (sale.getIgst() > 0) pdfIgst = sale.getIgst();

            double pdfRawTotal = pdfSubtotal + pdfCgst + pdfSgst + pdfIgst;
            double pdfGrandTotal = sale.getGrandTotal() > 0 ? sale.getGrandTotal() : Math.round(pdfRawTotal);
            double pdfRoundOff = sale.getRoundOff() != 0 ? sale.getRoundOff() : (pdfGrandTotal - pdfRawTotal);

            // 1. Subtotal / Taxable Row
            PdfPCell totalLblCell = new PdfPCell(new Phrase("TOTAL QTY:", boldFont));
            totalLblCell.setColspan(4);
            totalLblCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            itemTable.addCell(totalLblCell);
            itemTable.addCell(new PdfPCell(new Phrase(totalBoxes > 0 ? String.valueOf(totalBoxes) : "", boldFont)));
            itemTable.addCell(new PdfPCell(new Phrase(totalPcs > 0 ? String.valueOf(totalPcs) : "", boldFont)));

            PdfPCell taxLblCell = new PdfPCell(new Phrase("SUBTOTAL / TAXABLE VALUE:", boldFont));
            taxLblCell.setColspan(3);
            taxLblCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            itemTable.addCell(taxLblCell);
            itemTable.addCell(new PdfPCell(new Phrase(FormatUtils.formatCurrency(pdfSubtotal), boldFont)));

            // 2. OUTPUT CGST Row
            if (pdfCgst > 0.001) {
                PdfPCell cgstLbl = new PdfPCell(new Phrase("OUTPUT CGST:", boldFont));
                cgstLbl.setColspan(9);
                cgstLbl.setHorizontalAlignment(Element.ALIGN_RIGHT);
                itemTable.addCell(cgstLbl);
                itemTable.addCell(new PdfPCell(new Phrase(FormatUtils.formatCurrency(pdfCgst), boldFont)));
            }

            // 3. OUTPUT SGST Row
            if (pdfSgst > 0.001) {
                PdfPCell sgstLbl = new PdfPCell(new Phrase("OUTPUT SGST:", boldFont));
                sgstLbl.setColspan(9);
                sgstLbl.setHorizontalAlignment(Element.ALIGN_RIGHT);
                itemTable.addCell(sgstLbl);
                itemTable.addCell(new PdfPCell(new Phrase(FormatUtils.formatCurrency(pdfSgst), boldFont)));
            }

            // 4. OUTPUT IGST Row
            if (pdfIgst > 0.001) {
                PdfPCell igstLbl = new PdfPCell(new Phrase("OUTPUT IGST:", boldFont));
                igstLbl.setColspan(9);
                igstLbl.setHorizontalAlignment(Element.ALIGN_RIGHT);
                itemTable.addCell(igstLbl);
                itemTable.addCell(new PdfPCell(new Phrase(FormatUtils.formatCurrency(pdfIgst), boldFont)));
            }

            // 5. ROUND OFF Row
            if (Math.abs(pdfRoundOff) >= 0.005) {
                PdfPCell roundLbl = new PdfPCell(new Phrase("ROUND OFF:", boldFont));
                roundLbl.setColspan(9);
                roundLbl.setHorizontalAlignment(Element.ALIGN_RIGHT);
                itemTable.addCell(roundLbl);
                itemTable.addCell(new PdfPCell(new Phrase(FormatUtils.formatCurrency(pdfRoundOff), boldFont)));
            }

            // 6. GRAND TOTAL Row
            PdfPCell grandLbl = new PdfPCell(new Phrase("GRAND TOTAL:", titleFont));
            grandLbl.setColspan(9);
            grandLbl.setHorizontalAlignment(Element.ALIGN_RIGHT);
            itemTable.addCell(grandLbl);
            itemTable.addCell(new PdfPCell(new Phrase(FormatUtils.formatCurrency(pdfGrandTotal), titleFont)));

            document.add(itemTable);

            String pdfPoints = loyaltyLine(sale);
            if (sale.getPointsValue() > 0.005) {
                document.add(new Paragraph("PAID BY POINTS (" + sale.getPointsRedeemed() + " pts): -" + FormatUtils.formatCurrency(sale.getPointsValue()), boldFont));
            }
            if (pdfPoints != null) {
                document.add(new Paragraph(pdfPoints, boldFont));
            }

            // Amount in words & Signatures
            Paragraph wordsPara = new Paragraph("AMOUNT IN WORDS: " + FormatUtils.convertAmountToWords(pdfGrandTotal).toUpperCase(), boldFont);
            wordsPara.setSpacingBefore(6);
            document.add(wordsPara);

            Paragraph signPara = new Paragraph("For " + companyName + "\n\nAuthorized Signatory", boldFont);
            signPara.setAlignment(Element.ALIGN_RIGHT);
            signPara.setSpacingBefore(10);
            document.add(signPara);

            document.close();
            logger.info("Successfully generated invoice PDF at {}", destinationFile.getAbsolutePath());
            return true;
        } catch (Exception e) {
            logger.error("Error generating invoice PDF", e);
            if (document.isOpen()) document.close();
            return false;
        }
    }

    /** "Points earned: 5 | Points used: 100 | Balance: 230 points", or null when the bill has no points. */
    private String loyaltyLine(Sale sale) {
        if (sale.getPointsEarned() <= 0 && sale.getPointsRedeemed() <= 0) return null;
        StringBuilder b = new StringBuilder();
        b.append("Points earned: ").append(sale.getPointsEarned());
        if (sale.getPointsRedeemed() > 0) b.append(" | Points used: ").append(sale.getPointsRedeemed());
        b.append(" | Balance: ").append(LoyaltyService.getBalance(sale.getCustomerId())).append(" points");
        return b.toString();
    }

    @SuppressWarnings("unused")
    private static class GstTaxSummary {
        String hsn;
        double rate;
        double taxableAmount;
        double cgstAmount;
        double sgstAmount;

        GstTaxSummary(String hsn, double rate) {
            this.hsn = hsn;
            this.rate = rate;
        }
    }

    public String generateCustomerStatementHtml(com.cooldrinks.erp.model.Customer customer, java.util.List<com.cooldrinks.erp.model.LedgerEntry> ledger) {
        CompanySettings company = settingsRepository.getCompanySettings();

        StringBuilder rows = new StringBuilder();
        int sNo = 1;
        double totalDebit = 0.0;
        double totalCredit = 0.0;
        for (com.cooldrinks.erp.model.LedgerEntry entry : ledger) {
            totalDebit += entry.getDebit();
            totalCredit += entry.getCredit();
            rows.append(String.format("""
                <tr>
                    <td style="text-align: center; border-right: 1px solid #000; border-bottom: 1px solid #000; padding: 5px;">%d</td>
                    <td style="border-right: 1px solid #000; border-bottom: 1px solid #000; padding: 5px;">%s</td>
                    <td style="border-right: 1px solid #000; border-bottom: 1px solid #000; padding: 5px;">%s</td>
                    <td style="text-align: center; border-right: 1px solid #000; border-bottom: 1px solid #000; padding: 5px;">%s</td>
                    <td style="text-align: right; border-right: 1px solid #000; border-bottom: 1px solid #000; padding: 5px;">%s</td>
                    <td style="text-align: right; border-right: 1px solid #000; border-bottom: 1px solid #000; padding: 5px;">%s</td>
                    <td style="text-align: right; border-bottom: 1px solid #000; padding: 5px; font-weight: bold;">%s</td>
                </tr>
            """, sNo++,
                 FormatUtils.formatDate(entry.getDate()),
                 entry.getParticular(),
                 entry.getVoucherNo() != null ? entry.getVoucherNo() : "-",
                 entry.getDebit() > 0 ? FormatUtils.formatCurrency(entry.getDebit()) : "-",
                 entry.getCredit() > 0 ? FormatUtils.formatCurrency(entry.getCredit()) : "-",
                 FormatUtils.formatCurrency(entry.getBalance())));
        }

        String companyName = company.getCompanyName() != null ? company.getCompanyName().toUpperCase() : "ANNACHI SUPERMARKET";

        return String.format("""
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="UTF-8">
                <title>Customer Statement - %s</title>
                <style>
                    body { font-family: Arial, sans-serif; margin: 15px; color: #000; font-size: 11px; }
                    .header-table { width: 100%%; border-bottom: 1.5px solid #000; padding-bottom: 8px; margin-bottom: 12px; }
                    .company-title { font-size: 20px; font-weight: 900; text-transform: uppercase; }
                    .box { border: 1px solid #000; padding: 8px; margin-bottom: 12px; }
                    .items-table { width: 100%%; border-collapse: collapse; border: 1px solid #000; margin-bottom: 12px; }
                    .items-table th { background: #f1f5f9; border-right: 1px solid #000; border-bottom: 1px solid #000; padding: 6px; text-align: left; font-weight: 900; }
                    .summary-box { border: 1.5px solid #000; padding: 8px; font-size: 12px; font-weight: bold; margin-bottom: 12px; }
                </style>
            </head>
            <body>
                <table class="header-table">
                    <tr>
                        <td width="60%%">
                            <div class="company-title">%s</div>
                            <div>%s, %s | Phone: %s</div>
                        </td>
                        <td width="40%%" style="text-align: right;">
                            <div style="font-size: 14px; font-weight: 900; border: 1px solid #000; padding: 4px 8px; display: inline-block;">STATEMENT OF ACCOUNT</div>
                            <div style="margin-top: 6px;">Date: <b>%s</b></div>
                        </td>
                    </tr>
                </table>

                <div class="box">
                    <b style="font-size: 13px; text-transform: uppercase;">%s</b> (%s)<br/>
                    <div><b>Mobile:</b> %s | <b>GSTIN:</b> %s</div>
                    <div><b>Address:</b> %s</div>
                </div>

                <div class="summary-box">
                    Total Debit: %s &nbsp;&nbsp;|&nbsp;&nbsp; Total Credit: %s &nbsp;&nbsp;|&nbsp;&nbsp; Outstanding: %s
                </div>

                <table class="items-table">
                    <thead>
                        <tr>
                            <th width="5%%" style="text-align: center;">#</th>
                            <th width="15%%">Date</th>
                            <th width="35%%">Particulars</th>
                            <th width="15%%" style="text-align: center;">Voucher No</th>
                            <th width="10%%" style="text-align: right;">Debit (₹)</th>
                            <th width="10%%" style="text-align: right;">Credit (₹)</th>
                            <th width="10%%" style="text-align: right;">Balance (₹)</th>
                        </tr>
                    </thead>
                    <tbody>
                        %s
                    </tbody>
                </table>
            </body>
            </html>
        """,
        customer.getName(),
        companyName,
        company.getCity() != null ? company.getCity() : "", company.getState() != null ? company.getState() : "", company.getPhone() != null ? company.getPhone() : "-",
        FormatUtils.formatDate(java.time.LocalDate.now().toString()),
        customer.getName().toUpperCase(),
        customer.getBusinessName() != null ? customer.getBusinessName().toUpperCase() : "RETAILER",
        customer.getMobile() != null ? customer.getMobile() : "-", customer.getGstin() != null ? customer.getGstin() : "N/A",
        customer.getAddress() != null ? customer.getAddress() : "-",
        FormatUtils.formatCurrency(totalDebit),
        FormatUtils.formatCurrency(totalCredit),
        FormatUtils.formatCurrency(customer.getOutstanding()),
        rows.toString());
    }

    /** WhatsApp message: the same bill as text (follows Bill Language), with the bill PDF attached separately. */
    public String generateWhatsAppMessage(Sale sale) {
        ensureSaleItemsLoaded(sale);
        boolean tamil = ReceiptPrinter.isBillTamil();
        return ReceiptPrinter.textBill(sale, settingsRepository.getCompanySettings(), tamil)
                + "\n" + (tamil ? "📄 பில் PDF கீழே இணைக்கப்பட்டுள்ளது" : "📄 Bill PDF attached below");
    }

    public void sendWhatsApp(Sale sale, String overrideMobile) {
        Customer customer = null;
        if (sale.getCustomerId() > 0) {
            customer = customerRepository.findById(sale.getCustomerId()).orElse(null);
        }

        String mobile = overrideMobile != null && !overrideMobile.trim().isEmpty()
                ? overrideMobile.trim()
                : (customer != null && customer.getMobile() != null ? customer.getMobile().trim() : "");

        mobile = mobile.replaceAll("[^0-9]", "");
        if (mobile.startsWith("91") && mobile.length() == 12) {
            mobile = mobile.substring(2);
        }
        if (mobile.startsWith("0") && mobile.length() == 11) {
            mobile = mobile.substring(1);
        }

        if (mobile.length() != 10) {
            TextInputDialog dialog = new TextInputDialog(mobile);
            dialog.setTitle("WhatsApp Customer Mobile");
            dialog.setHeaderText("Enter Customer Mobile Number for WhatsApp:");
            dialog.setContentText("10-digit Mobile Number:");
            Optional<String> result = dialog.showAndWait();
            if (result.isPresent() && !result.get().trim().isEmpty()) {
                sendWhatsApp(sale, result.get().trim());
            }
            return;
        }

        // 1. Automatically generate PDF for WhatsApp sharing (PDF format only — no text bill dump)
        File pdfFile = getOrGenerateInvoicePdf(sale);
        if (pdfFile == null || !pdfFile.exists()) {
            AlertUtils.showError("WhatsApp PDF Error", "Could not generate the bill PDF.");
            return;
        }
        copyFileToClipboard(pdfFile);

        final String targetMobile = mobile;
        final File targetPdf = pdfFile;
        com.cooldrinks.erp.ui.components.Notification.info(
                "Opening WhatsApp & auto-attaching PDF for +91 " + targetMobile + "... Please don't click for 3s.");

        // 2. Open WhatsApp Desktop directly and auto-attach + send PDF on a background thread
        Thread waThread = new Thread(() -> {
            boolean opened = openWhatsAppChat(targetMobile);
            if (!opened) {
                showWhatsAppPdfInstructions(targetPdf, targetMobile);
                return;
            }
            try {
                boolean isMac = System.getProperty("os.name", "").toLowerCase().contains("mac");
                Thread.sleep(isMac ? 2600 : 2400);
                java.awt.Robot robot = new java.awt.Robot();
                robot.setAutoDelay(60);
                int modKey = isMac ? java.awt.event.KeyEvent.VK_META : java.awt.event.KeyEvent.VK_CONTROL;
                robot.keyPress(modKey);
                robot.keyPress(java.awt.event.KeyEvent.VK_V);
                robot.keyRelease(java.awt.event.KeyEvent.VK_V);
                robot.keyRelease(modKey);
                Thread.sleep(1300);
                robot.keyPress(java.awt.event.KeyEvent.VK_ENTER);
                robot.keyRelease(java.awt.event.KeyEvent.VK_ENTER);
                javafx.application.Platform.runLater(() ->
                        com.cooldrinks.erp.ui.components.Notification.success(
                                "PDF bill auto-sent to +91 " + targetMobile + " via WhatsApp."));
            } catch (Throwable t) {
                logger.warn("Auto-paste/send unavailable ({}), falling back to manual paste prompt.", t.getMessage());
                showWhatsAppPdfInstructions(targetPdf, targetMobile);
            }
        }, "whatsapp-auto-send");
        waThread.setDaemon(true);
        waThread.start();
    }

    private boolean openWhatsAppChat(String mobile) {
        String[] uris = {
                "whatsapp://send?phone=91" + mobile,
                "https://api.whatsapp.com/send?phone=91" + mobile
        };
        for (String uri : uris) {
            try {
                if (java.awt.Desktop.isDesktopSupported()
                        && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                    java.awt.Desktop.getDesktop().browse(new java.net.URI(uri));
                    return true;
                }
            } catch (Exception e) {
                logger.debug("WhatsApp URI {} failed: {}", uri, e.getMessage());
            }
        }
        try {
            new ProcessBuilder("cmd", "/c", "start", "", uris[0]).start();
            return true;
        } catch (Exception e) {
            logger.error("Error launching WhatsApp Desktop", e);
            return false;
        }
    }

    public File getOrGenerateInvoicePdf(Sale sale) {
        if (sale == null) return null;
        ensureSaleItemsLoaded(sale);
        try {
            File invoicesDir = new File(AppConfig.getExportDirectory(), "invoices");
            if (!invoicesDir.exists()) {
                invoicesDir.mkdirs();
            }
            String safeInv = (sale.getInvoiceNo() != null ? sale.getInvoiceNo() : "Bill_" + System.currentTimeMillis())
                    .replaceAll("[^a-zA-Z0-9.-]", "_");
            File pdfFile = new File(invoicesDir, "Invoice_" + safeInv + ".pdf");
            boolean ok = generateInvoicePdf(sale, pdfFile);
            if (ok && pdfFile.exists()) {
                return pdfFile;
            }
        } catch (Exception e) {
            logger.error("Error generating PDF for WhatsApp sharing", e);
        }
        return null;
    }

    public static boolean copyFileToClipboard(File file) {
        if (file == null || !file.exists()) return false;
        try {
            // JavaFX Clipboard
            javafx.application.Platform.runLater(() -> {
                try {
                    javafx.scene.input.Clipboard cb = javafx.scene.input.Clipboard.getSystemClipboard();
                    javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
                    content.putFiles(java.util.Collections.singletonList(file));
                    cb.setContent(content);
                } catch (Throwable t) {
                    logger.warn("JavaFX clipboard copy failed: {}", t.getMessage());
                }
            });

            // AWT Native Windows Clipboard
            java.util.List<File> files = java.util.Collections.singletonList(file);
            java.awt.datatransfer.Transferable transferable = new java.awt.datatransfer.Transferable() {
                @Override
                public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() {
                    return new java.awt.datatransfer.DataFlavor[]{java.awt.datatransfer.DataFlavor.javaFileListFlavor};
                }
                @Override
                public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor flavor) {
                    return java.awt.datatransfer.DataFlavor.javaFileListFlavor.equals(flavor);
                }
                @Override
                public Object getTransferData(java.awt.datatransfer.DataFlavor flavor) {
                    return files;
                }
            };
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(transferable, null);
            return true;
        } catch (Throwable t) {
            logger.error("Failed to copy PDF file to clipboard", t);
            return false;
        }
    }

    private void showWhatsAppPdfInstructions(File pdfFile, String mobile) {
        javafx.application.Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("WhatsApp PDF Invoice");
            alert.setHeaderText("📄 PDF Invoice Generated & Copied to Clipboard!");

            boolean isMac = System.getProperty("os.name", "").toLowerCase().contains("mac");
            String pasteKey = isMac ? "Cmd + V" : "Ctrl + V";
            String fileName = pdfFile != null ? pdfFile.getName() : "Invoice.pdf";
            String msg = "WhatsApp chat with +91 " + mobile + " has been opened (PDF only mode).\n\n"
                    + "📋 The PDF invoice (" + fileName + ") is already COPIED to your Clipboard!\n\n"
                    + "👉 In WhatsApp, simply press " + pasteKey + " (Paste) to attach and send the PDF!";
            alert.setContentText(msg);

            ButtonType btnCopyAgain = new ButtonType("📋 Copy PDF Again");
            ButtonType btnOpenFolder = new ButtonType("📂 Open File Location");
            ButtonType btnOk = new ButtonType("OK", ButtonBar.ButtonData.OK_DONE);

            alert.getButtonTypes().setAll(btnCopyAgain, btnOpenFolder, btnOk);

            Optional<ButtonType> choice = alert.showAndWait();
            if (choice.isPresent()) {
                if (choice.get() == btnCopyAgain && pdfFile != null) {
                    copyFileToClipboard(pdfFile);
                    AlertUtils.showSuccess("Copied", "PDF invoice copied to clipboard again. Press " + pasteKey + " in WhatsApp!");
                } else if (choice.get() == btnOpenFolder && pdfFile != null) {
                    try {
                        if (isMac) {
                            new ProcessBuilder("open", "-R", pdfFile.getAbsolutePath()).start();
                        } else {
                            new ProcessBuilder("explorer.exe", "/select," + pdfFile.getAbsolutePath()).start();
                        }
                    } catch (Exception ex) {
                        logger.error("Could not open file location", ex);
                    }
                }
            }
        });
    }
}
