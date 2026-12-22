package com.cooldrinks.erp.service;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.CompanySettings;
import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.model.SaleItem;
import com.cooldrinks.erp.utils.FormatUtils;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import javax.print.DocFlavor;
import javax.print.DocPrintJob;
import javax.print.PrintService;
import javax.print.SimpleDoc;
import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.text.AttributedCharacterIterator;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Draws receipts directly with crisp vector Java2D primitives (text outlines, grid lines, and QR modules)
 * so thermal printer drivers (TVS RP, Epson, etc.) never blur or halftone-dither text like GDI bitmaps,
 * and can also emit exact 203 DPI ESC/POS raster (GS v 0) bytes for direct thermal queues.
 */
final class VectorReceiptRenderer {
    private static final Logger logger = LoggerFactory.getLogger(VectorReceiptRenderer.class);

    private static Font tamilRegularFont;
    private static Font tamilBoldFont;
    private static String latinFontFamily;
    private static boolean fontsLoaded = false;

    private VectorReceiptRenderer() {}

    private static synchronized void ensureFonts() {
        if (fontsLoaded) return;
        fontsLoaded = true;
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        tamilRegularFont = loadFontResource(ge, "/fonts/NotoSansTamil-Regular.ttf", Font.PLAIN);
        tamilBoldFont = loadFontResource(ge, "/fonts/NotoSansTamil-Bold.ttf", Font.BOLD);

        java.util.Set<String> available = new java.util.HashSet<>(List.of(ge.getAvailableFontFamilyNames()));
        for (String candidate : List.of("Segoe UI", "Arial", "Helvetica Neue", "Liberation Sans", Font.SANS_SERIF)) {
            if (available.contains(candidate)) {
                Font test = new Font(candidate, Font.BOLD, 10);
                if (test.canDisplay('A') && test.canDisplay('\u20B9')) {
                    latinFontFamily = candidate;
                    break;
                }
            }
        }
        if (latinFontFamily == null) {
            latinFontFamily = Font.SANS_SERIF;
        }
    }

    private static Font loadFontResource(GraphicsEnvironment ge, String path, int fallbackStyle) {
        try (InputStream in = VectorReceiptRenderer.class.getResourceAsStream(path)) {
            if (in != null) {
                Font f = Font.createFont(Font.TRUETYPE_FONT, in);
                ge.registerFont(f);
                return f;
            }
        } catch (Exception e) {
            logger.warn("Could not load thermal font resource {}", path, e);
        }
        return new Font(Font.SANS_SERIF, fallbackStyle, 10);
    }

    static double measureHeight(Sale sale, CompanySettings company, double widthPt, ReceiptPrinter.BillLanguage lang) {
        BufferedImage dummy = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = dummy.createGraphics();
        try {
            return drawInternal(g2d, sale, company, widthPt, lang, true);
        } finally {
            g2d.dispose();
        }
    }

    static double render(Graphics2D g2d, Sale sale, CompanySettings company, double widthPt, ReceiptPrinter.BillLanguage lang) {
        return drawInternal(g2d, sale, company, widthPt, lang, false);
    }

    /** Prints exact 203 DPI ESC/POS raster (GS v 0) bytes centered cleanly on 58mm (384 dot) or 80mm (576 dot) thermal heads. */
    static boolean printEscPosDirect(PrintService service, Sale sale, CompanySettings company,
                                     double widthPt, ReceiptPrinter.BillLanguage lang) throws Exception {
        boolean is58 = company != null && company.getReceiptWidthMm() == 58;
        int headDotsW = is58 ? 384 : 576;     // Full 203 DPI physical head width
        int contentDotsW = is58 ? 360 : 528;  // Balanced symmetric side margins (12 dots on 58mm, 24 dots on 80mm)
        int leftPadDots = (headDotsW - contentDotsW) / 2;
        double scale = contentDotsW / widthPt;
        double hPt = measureHeight(sale, company, widthPt, lang);
        int targetDotsH = Math.max(64, (int) Math.ceil((hPt + 6) * scale));

        BufferedImage img = new BufferedImage(headDotsW, targetDotsH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2d = img.createGraphics();
        try {
            g2d.setColor(Color.WHITE);
            g2d.fillRect(0, 0, headDotsW, targetDotsH);
            g2d.translate(leftPadDots, 0);
            g2d.scale(scale, scale);
            drawInternal(g2d, sale, company, widthPt, lang, false);
        } finally {
            g2d.dispose();
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        // Initialize printer (ESC @) + left margin 0 so full headDotsW raster prints dead center
        out.write(new byte[]{0x1B, 0x40});
        out.write(new byte[]{0x1D, 0x4C, 0x00, 0x00});

        int bytesPerRow = (headDotsW + 7) / 8;
        int chunkMaxRows = 256;
        for (int startY = 0; startY < targetDotsH; startY += chunkMaxRows) {
            int chunkH = Math.min(chunkMaxRows, targetDotsH - startY);
            // GS v 0 m xL xH yL yH
            out.write(0x1D);
            out.write(0x76);
            out.write(0x30);
            out.write(0x00);
            out.write(bytesPerRow & 0xFF);
            out.write((bytesPerRow >> 8) & 0xFF);
            out.write(chunkH & 0xFF);
            out.write((chunkH >> 8) & 0xFF);

            for (int y = 0; y < chunkH; y++) {
                int py = startY + y;
                for (int bx = 0; bx < bytesPerRow; bx++) {
                    int b = 0;
                    for (int bit = 0; bit < 8; bit++) {
                        int px = bx * 8 + bit;
                        if (px < headDotsW) {
                            int rgb = img.getRGB(px, py);
                            int r = (rgb >> 16) & 0xFF;
                            int g = (rgb >> 8) & 0xFF;
                            int bl = rgb & 0xFF;
                            int lum = (r * 299 + g * 587 + bl * 114) / 1000;
                            if (lum < 195) {
                                b |= (1 << (7 - bit));
                            }
                        }
                    }
                    out.write(b);
                }
            }
        }

        // Feed & partial cut: ESC d 4 + GS V 66 20
        out.write(new byte[]{0x1B, 0x64, 0x04});
        out.write(new byte[]{0x1D, 0x56, 0x42, 0x14});

        byte[] payload = out.toByteArray();
        DocPrintJob job = service.createPrintJob();
        SimpleDoc doc = new SimpleDoc(payload, DocFlavor.BYTE_ARRAY.AUTOSENSE, null);
        job.print(doc, null);
        return true;
    }

    private static double drawInternal(Graphics2D g2d, Sale sale, CompanySettings company,
                                       double widthPt, ReceiptPrinter.BillLanguage lang, boolean dryRun) {
        ensureFonts();
        g2d.setColor(Color.BLACK);
        // Disable antialiasing so thermal drivers and 203 DPI rasterizers produce razor-sharp 1-bit edges without halftone blur.
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g2d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);

        boolean narrow = widthPt < 150;
        double padX = 2.0;
        double contentW = Math.max(90, widthPt - padX * 2);
        double x0 = padX;
        double y = 2.0;
        double base = narrow ? 7.0 : 7.8;

        ReceiptPrinter.Words w = ReceiptPrinter.Words.of(lang);
        FontRenderContext frc = g2d.getFontRenderContext();

        // ---- Logo (only when With Logo is enabled in Settings / Billing) ----
        if (company != null && company.isPrintLogo()) {
            BufferedImage logo = loadBillLogo(company);
            if (logo != null && logo.getWidth() > 0 && logo.getHeight() > 0) {
                double maxSz = narrow ? 34 : 42;
                double sc = Math.min(maxSz / logo.getWidth(), maxSz / logo.getHeight());
                double lw = logo.getWidth() * sc;
                double lh = logo.getHeight() * sc;
                if (!dryRun) {
                    AffineTransform at = new AffineTransform();
                    at.translate(x0 + (contentW - lw) / 2.0, y);
                    at.scale(sc, sc);
                    g2d.drawRenderedImage(logo, at);
                }
                y += lh + 2;
            }
        }

        // ---- Shop Header ----
        y = drawWrappedText(g2d, frc, ReceiptPrinter.shopDisplayName(company, lang),
                (float) (base + 3.5), true, x0, y, contentW, Align.CENTER, dryRun);
        y += 1.0;

        String place = ReceiptPrinter.joinNonEmpty("  |  ",
                ReceiptPrinter.joinNonEmpty(", ", company != null ? company.getAddress() : "", company != null ? company.getCity() : ""),
                company != null ? company.getPhone() : "");
        if (!place.isEmpty()) {
            y = drawWrappedText(g2d, frc, place, (float) base, false, x0, y, contentW, Align.CENTER, dryRun);
        }
        boolean gstShop = company != null && !ReceiptPrinter.nz(company.getGstin()).isEmpty();
        if (gstShop) {
            y = drawWrappedText(g2d, frc, "GSTIN: " + company.getGstin().trim(),
                    (float) (base - 0.8), false, x0, y, contentW, Align.CENTER, dryRun);
        }
        y += 2;

        // ---- Framed Box: Metadata + Items Table ----
        double boxTopY = y;
        double innerPad = 3.0;
        double innerX = x0 + 1.0;
        double innerW = contentW - 2.0;
        y += 3;

        // Metadata top: Bill No left, Date + Time right
        String dateText = w.date() + " " + ReceiptPrinter.billDate(sale.getInvoiceDate());
        String timeText = w.time() + " " + ReceiptPrinter.billTime(sale);
        double dtColW = Math.max(
                measureSingleLineWidth(frc, dateText, (float) (base - 0.3), false),
                measureSingleLineWidth(frc, timeText, (float) (base - 0.5), false)) + 4;
        double billNoW = Math.max(40, innerW - innerPad * 2 - dtColW - 4);

        double leftEndY = drawWrappedText(g2d, frc, w.billNo() + " " + ReceiptPrinter.nz(sale.getInvoiceNo()),
                (float) base, true, innerX + innerPad, y, billNoW, Align.LEFT, dryRun);
        double rightEndY = drawWrappedText(g2d, frc, dateText,
                (float) (base - 0.3), false, innerX + innerW - innerPad - dtColW, y, dtColW, Align.RIGHT, dryRun);
        rightEndY = drawWrappedText(g2d, frc, timeText,
                (float) (base - 0.5), false, innerX + innerW - innerPad - dtColW, rightEndY, dtColW, Align.RIGHT, dryRun);
        y = Math.max(leftEndY, rightEndY) + 1;

        String cust = ReceiptPrinter.customerDisplay(sale);
        if (!cust.isEmpty()) {
            y = drawWrappedText(g2d, frc, w.customer() + " " + cust,
                    (float) (base - 0.3), false, innerX + innerPad, y, innerW - innerPad * 2, Align.LEFT, dryRun);
        }
        if (sale.isWholesale()) {
            y = drawWrappedText(g2d, frc, w.wholesale(),
                    (float) (base - 0.3), true, innerX + innerPad, y, innerW - innerPad * 2, Align.CENTER, dryRun);
        }
        y += 3;
        drawHLine(g2d, x0, y, x0 + contentW, 1.0f, dryRun);

        // Table columns
        double snoW = narrow ? 18 : 22;
        double qtyW = narrow ? 18 : 22;
        double amtW = narrow ? 40 : 46;
        double itemW = Math.max(40, innerW - snoW - qtyW - amtW);

        double c1X = innerX;
        double c2X = c1X + snoW;
        double c3X = c2X + itemW;
        double c4X = c3X + qtyW;

        double tableTopY = y;
        // Header row
        double headerH = drawTableRow(g2d, frc, w.sno(), w.item(), w.qtyCol(), w.amount(), null,
                (float) (base - 0.3), true, c1X, snoW, c2X, itemW, c3X, qtyW, c4X, amtW, y, dryRun);
        y += headerH;
        drawHLine(g2d, x0, y, x0 + contentW, 1.0f, dryRun);

        double totalMrp = 0;
        List<SaleItem> items = sale.getItems() != null ? sale.getItems() : List.of();
        for (int i = 0; i < items.size(); i++) {
            SaleItem it = items.get(i);
            StringBuilder sub = new StringBuilder();
            if (it.getMrp() > it.getRate() + 0.005) sub.append("MRP ").append(money(it.getMrp())).append(" | ");
            sub.append(w.rate()).append(" ").append(money(it.getRate()));
            String qtyStr = it.getQty() + ("BOX".equalsIgnoreCase(it.getUnit()) ? " " + w.box() : "");

            double rowH = drawTableRow(g2d, frc,
                    (i + 1) + ".",
                    ReceiptPrinter.itemName(it, lang),
                    qtyStr,
                    money(it.getTotal()),
                    sub.toString(),
                    (float) base, false,
                    c1X, snoW, c2X, itemW, c3X, qtyW, c4X, amtW, y, dryRun);
            y += rowH;
            if (i < items.size() - 1) {
                drawHLine(g2d, x0, y, x0 + contentW, 0.7f, dryRun);
            }
            totalMrp += (it.getMrp() > 0 ? Math.max(it.getMrp(), it.getRate()) : it.getRate()) * it.getQty();
        }

        double boxBottomY = y;
        if (!dryRun) {
            Stroke oldStroke = g2d.getStroke();
            g2d.setStroke(new BasicStroke(1.0f));
            g2d.draw(new Rectangle2D.Double(x0, boxTopY, contentW, boxBottomY - boxTopY));
            g2d.draw(new Line2D.Double(c2X, tableTopY, c2X, boxBottomY));
            g2d.draw(new Line2D.Double(c3X, tableTopY, c3X, boxBottomY));
            g2d.draw(new Line2D.Double(c4X, tableTopY, c4X, boxBottomY));
            g2d.setStroke(oldStroke);
        }
        y += 3;

        // ---- Totals ----
        double grossTotal = sale.getGrandTotal();
        double pointsDisc = Math.max(0, sale.getPointsValue());
        double total = Math.max(0, Math.round((grossTotal - pointsDisc) * 100.0) / 100.0);
        double saved = Math.round((totalMrp - grossTotal) * 100.0) / 100.0;
        if (saved > 0.005) {
            y = drawLeftRight(g2d, frc, w.totalMrp(), money(totalMrp), (float) (base + 0.3), false, false, x0, y, contentW, dryRun);
            y = drawLeftRight(g2d, frc, w.discount(), money(saved), (float) (base + 0.3), false, true, x0, y, contentW, dryRun);
            y += 1.5;
            drawHLine(g2d, x0, y, x0 + contentW, 1.0f, dryRun);
            y += 2.5;
        }
        if (pointsDisc > 0.005) {
            y = drawLeftRight(g2d, frc, w.paidByPoints() + " (" + sale.getPointsRedeemed() + ")",
                    "-" + money(pointsDisc), (float) base, false, false, x0, y, contentW, dryRun);
        }
        y = drawLeftRight(g2d, frc, w.total(), money(total), (float) (base + 4.5), true, true, x0, y, contentW, dryRun);
        if (saved > 0.005) {
            y += 1;
            y = drawWrappedText(g2d, frc, w.saved() + " " + money(saved), (float) (base + 1.0), true, x0, y, contentW, Align.CENTER, dryRun);
        }
        y += 2;
        drawHLine(g2d, x0, y, x0 + contentW, 1.0f, dryRun);
        y += 3;

        // ---- Payment ----
        double moneyPaid = Math.max(0, sale.getPaidAmount() - sale.getPointsValue());
        double received = sale.getCashReceived() > 0 ? sale.getCashReceived() : moneyPaid;
        y = drawWrappedText(g2d, frc, w.payment() + " " + ReceiptPrinter.payModeName(sale.getPaymentType(), lang),
                (float) (base - 0.5), false, x0, y, contentW, Align.LEFT, dryRun);
        y = drawWrappedText(g2d, frc, w.received() + "  " + money(received),
                (float) (base - 0.5), false, x0, y, contentW, Align.LEFT, dryRun);
        double change = Math.round((received - moneyPaid) * 100.0) / 100.0;
        if (change > 0.005) {
            y = drawWrappedText(g2d, frc, w.change() + " " + money(change),
                    (float) (base - 0.5), false, x0, y, contentW, Align.LEFT, dryRun);
        }
        if (sale.getBalanceAmount() > 0.005) {
            y = drawLeftRight(g2d, frc, w.due(), money(sale.getBalanceAmount()), (float) base, true, true, x0, y, contentW, dryRun);
        }

        // ---- GST (always shown when items carry GST — included within MRP) ----
        double gst = sale.getCgst() + sale.getSgst() + sale.getIgst();
        if (gst > 0.005) {
            y += 2;
            drawHLine(g2d, x0, y, x0 + contentW, 0.7f, dryRun);
            y += 3;
            boolean taGst = lang != ReceiptPrinter.BillLanguage.EN;
            String gstTitle = taGst ? "GST விவரம் (MRP-க்குள் அடக்கம்)" : "GST Included in MRP";
            y = drawWrappedText(g2d, frc, gstTitle, (float) (base - 1.1), true, x0, y, contentW, Align.CENTER, dryRun);
            y = drawLeftRight(g2d, frc, w.taxable(), "₹" + FormatUtils.formatTwoDecimals(sale.getSubtotal()),
                    (float) (base - 1.2), false, false, x0, y, contentW, dryRun);
            y = drawLeftRight(g2d, frc, "CGST + SGST",
                    "₹" + FormatUtils.formatTwoDecimals(sale.getCgst()) + " + ₹" + FormatUtils.formatTwoDecimals(sale.getSgst()),
                    (float) (base - 1.2), false, false, x0, y, contentW, dryRun);
            y = drawLeftRight(g2d, frc, taGst ? "மொத்த GST (MRP-ல் சேர்த்தது)" : "Total GST (Within MRP)",
                    "₹" + FormatUtils.formatTwoDecimals(gst), (float) (base - 1.2), false, true, x0, y, contentW, dryRun);
        }

        // ---- Loyalty Points ----
        if (sale.getPointsEarned() > 0 || sale.getPointsRedeemed() > 0) {
            y += 2;
            drawHLine(g2d, x0, y, x0 + contentW, 0.7f, dryRun);
            y += 3;
            int balance = sale.getCustomerId() > 0 ? LoyaltyService.getBalance(sale.getCustomerId()) : sale.getPointsBalance();
            y = drawWrappedText(g2d, frc, w.points() + ": +" + sale.getPointsEarned() + "   |   " + w.balance() + ": " + balance,
                    (float) base, true, x0, y, contentW, Align.CENTER, dryRun);
        }

        // ---- QR Codes (100% Vector Modules) ----
        y += 3;
        drawHLine(g2d, x0, y, x0 + contentW, 1.0f, dryRun);
        y += 4;

        String shopPhoneDigits = ReceiptPrinter.nz(company != null ? company.getPhone() : "").replaceAll("\\D", "");
        if (shopPhoneDigits.isEmpty()) shopPhoneDigits = "91" + ReceiptPrinter.DEFAULT_WHATSAPP_NUMBER;
        else if (shopPhoneDigits.length() == 10) shopPhoneDigits = "91" + shopPhoneDigits;

        String upiPayload = ReceiptPrinter.buildUpiPayload(company, total);
        double colW = Math.floor(contentW / 2.0) - 2;
        double qrSize = Math.max(54, Math.round(contentW * 0.42));
        boolean ta = lang != ReceiptPrinter.BillLanguage.EN;

        double leftQrY = drawQrColumnVector(g2d, frc, "WhatsApp", "https://wa.me/" + shopPhoneDigits,
                ta ? "ஆர்டர் செய்ய ஸ்கேன் செய்யவும்" : "Scan to order on WhatsApp",
                (float) (base - 1.0), x0, y, colW, qrSize, dryRun);
        double rightQrY = drawQrColumnVector(g2d, frc, "UPI", upiPayload,
                ta ? "UPI மூலம் பணம் செலுத்த ஸ்கேன் செய்யவும்" : "Scan to pay by UPI",
                (float) (base - 1.0), x0 + colW + 4, y, colW, qrSize, dryRun);

        y = Math.max(leftQrY, rightQrY) + 2;
        drawHLine(g2d, x0, y, x0 + contentW, 1.0f, dryRun);
        y += 3;

        y = drawWrappedText(g2d, frc, w.thanks(), (float) (base + 0.5), true, x0, y, contentW, Align.CENTER, dryRun);
        return y + 4.0;
    }

    private static BufferedImage loadBillLogo(CompanySettings company) {
        if (company != null && company.getLogoPath() != null && !company.getLogoPath().isBlank()) {
            try {
                File f = new File(company.getLogoPath().trim());
                if (f.exists()) {
                    BufferedImage img = ImageIO.read(f);
                    if (img != null) return img;
                }
            } catch (Exception ignored) {}
        }
        for (String res : List.of("/images/annachi_logo_outline.png", "/images/annachi_logo.png")) {
            try (InputStream in = VectorReceiptRenderer.class.getResourceAsStream(res)) {
                if (in != null) {
                    BufferedImage img = ImageIO.read(in);
                    if (img != null) return img;
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private enum Align { LEFT, CENTER, RIGHT }

    private static double drawTableRow(Graphics2D g2d, FontRenderContext frc,
                                       String c1, String c2, String c3, String c4, String subline,
                                       float fontSize, boolean isHeader,
                                       double x1, double w1, double x2, double w2,
                                       double x3, double w3, double x4, double w4,
                                       double topY, boolean dryRun) {
        double pX = 2.0;
        double pY = 2.0;
        double y1 = drawWrappedText(g2d, frc, c1, isHeader ? fontSize : fontSize - 0.2f, isHeader, x1 + pX, topY + pY, Math.max(8, w1 - pX * 2), Align.CENTER, dryRun);
        double y2 = drawWrappedText(g2d, frc, c2, fontSize, true, x2 + pX, topY + pY, Math.max(12, w2 - pX * 2), Align.LEFT, dryRun);
        if (subline != null && !subline.isBlank()) {
            y2 = drawWrappedText(g2d, frc, subline, fontSize - 1.1f, false, x2 + pX, y2 + 0.5, Math.max(12, w2 - pX * 2), Align.LEFT, dryRun);
        }
        double y3 = drawWrappedText(g2d, frc, c3, isHeader ? fontSize : fontSize - 0.2f, isHeader, x3 + pX, topY + pY, Math.max(8, w3 - pX * 2), Align.CENTER, dryRun);
        double y4 = drawWrappedText(g2d, frc, c4, fontSize, true, x4 + pX, topY + pY, Math.max(12, w4 - pX * 2), Align.RIGHT, dryRun);
        double maxY = Math.max(Math.max(y1, y2), Math.max(y3, y4));
        return (maxY - topY) + pY;
    }

    private static double drawQrColumnVector(Graphics2D g2d, FontRenderContext frc,
                                             String title, String payload, String caption,
                                             float captionSize, double x, double y, double colW, double qrSize, boolean dryRun) {
        double cy = drawWrappedText(g2d, frc, title, captionSize + 0.8f, true, x, y, colW, Align.CENTER, dryRun);
        cy += 2;
        if (!dryRun) {
            try {
                Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
                hints.put(EncodeHintType.MARGIN, 2);
                BitMatrix m = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints);
                int mw = m.getWidth();
                int mh = m.getHeight();
                // Snap QR module size to exact integer device pixels/dots so thermal prints have zero fractional blur
                double deviceScale = Math.max(1.0, g2d.getTransform().getScaleX());
                int modPx = Math.max(1, (int) Math.floor((qrSize * deviceScale) / Math.max(1, mw)));
                double mod = modPx / deviceScale;
                double actualW = mod * mw;
                double actualH = mod * mh;
                double qx = Math.round((x + (colW - actualW) / 2.0) * deviceScale) / deviceScale;
                double qy = Math.round((cy + Math.max(0, (qrSize - actualH) / 2.0)) * deviceScale) / deviceScale;

                Object oldAa = g2d.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
                g2d.setColor(Color.WHITE);
                g2d.fill(new Rectangle2D.Double(qx, qy, actualW, actualH));
                g2d.setColor(Color.BLACK);
                for (int my = 0; my < mh; my++) {
                    for (int mx = 0; mx < mw; mx++) {
                        if (m.get(mx, my)) {
                            g2d.fill(new Rectangle2D.Double(qx + mx * mod, qy + my * mod, mod, mod));
                        }
                    }
                }
                if (oldAa != null) g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, oldAa);
            } catch (Exception e) {
                logger.warn("Vector QR draw failed", e);
            }
        }
        cy += qrSize + 2;
        cy = drawWrappedText(g2d, frc, caption, captionSize, false, x, cy, colW, Align.CENTER, dryRun);
        return cy;
    }

    private static double drawLeftRight(Graphics2D g2d, FontRenderContext frc, String left, String right,
                                        float fontSize, boolean boldLeft, boolean boldRight,
                                        double x, double y, double width, boolean dryRun) {
        double rw = measureSingleLineWidth(frc, right, fontSize, boldRight) + 4;
        double lw = Math.max(20, width - rw - 4);
        double ly = drawWrappedText(g2d, frc, left, fontSize, boldLeft, x, y, lw, Align.LEFT, dryRun);
        double ry = drawWrappedText(g2d, frc, right, fontSize, boldRight, x + width - rw, y, rw, Align.RIGHT, dryRun);
        return Math.max(ly, ry);
    }

    private static double drawWrappedText(Graphics2D g2d, FontRenderContext frc, String text,
                                          float fontSize, boolean bold, double x, double y,
                                          double maxWidth, Align align, boolean dryRun) {
        if (text == null || text.isEmpty()) return y;
        String[] paragraphs = text.split("\\n", -1);
        double curY = y;
        float wrapW = (float) Math.max(8.0, maxWidth);
        for (String para : paragraphs) {
            if (para.isEmpty()) {
                curY += fontSize * 0.9;
                continue;
            }
            AttributedString attr = buildAttributedString(para, fontSize, bold);
            AttributedCharacterIterator it = attr.getIterator();
            LineBreakMeasurer lbm = new LineBreakMeasurer(it, frc);
            while (lbm.getPosition() < it.getEndIndex()) {
                TextLayout layout = lbm.nextLayout(wrapW);
                curY += layout.getAscent();
                if (!dryRun) {
                    float drawX = (float) x;
                    if (align == Align.CENTER) {
                        drawX = (float) (x + (maxWidth - layout.getAdvance()) / 2.0);
                    } else if (align == Align.RIGHT) {
                        drawX = (float) (x + maxWidth - layout.getAdvance());
                    }
                    g2d.setColor(Color.BLACK);
                    layout.draw(g2d, drawX, (float) curY);
                }
                curY += layout.getDescent() + Math.max(0.8f, layout.getLeading());
            }
        }
        return curY;
    }

    private static double measureSingleLineWidth(FontRenderContext frc, String text, float fontSize, boolean bold) {
        if (text == null || text.isEmpty()) return 0;
        AttributedString attr = buildAttributedString(text, fontSize, bold);
        TextLayout layout = new TextLayout(attr.getIterator(), frc);
        return layout.getAdvance();
    }

    private static AttributedString buildAttributedString(String text, float fontSize, boolean bold) {
        AttributedString attr = new AttributedString(text);
        int style = bold ? Font.BOLD : Font.PLAIN;
        Font latin = new Font(latinFontFamily, style, Math.max(6, Math.round(fontSize))).deriveFont(fontSize);
        Font tamilBase = bold ? tamilBoldFont : tamilRegularFont;
        Font tamil = (tamilBase != null ? tamilBase : latin).deriveFont(style, fontSize);

        int n = text.length();
        int i = 0;
        while (i < n) {
            boolean isTa = isTamilChar(text.charAt(i));
            int j = i + 1;
            while (j < n && isTamilChar(text.charAt(j)) == isTa) {
                j++;
            }
            attr.addAttribute(TextAttribute.FONT, isTa ? tamil : latin, i, j);
            i = j;
        }
        return attr;
    }

    private static boolean isTamilChar(char ch) {
        return ch >= '\u0B80' && ch <= '\u0BFF';
    }

    private static void drawHLine(Graphics2D g2d, double x1, double y, double x2, float thickness, boolean dryRun) {
        if (dryRun) return;
        Stroke old = g2d.getStroke();
        g2d.setColor(Color.BLACK);
        g2d.setStroke(new BasicStroke(thickness));
        g2d.draw(new Line2D.Double(x1, y, x2, y));
        g2d.setStroke(old);
    }

    private static String money(double v) {
        return "₹" + FormatUtils.formatTwoDecimals(v);
    }
}
