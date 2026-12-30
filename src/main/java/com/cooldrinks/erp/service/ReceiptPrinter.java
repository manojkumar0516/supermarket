package com.cooldrinks.erp.service;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.CompanySettings;
import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.model.SaleItem;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.utils.FormatUtils;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.*;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.prefs.Preferences;

/**
 * Prints and exports narrow till receipts (58 mm or 80 mm) in the shop's clean
 * Tamil-first layout (Logo + Shop Name + Bill No/Date + Items + MRP/Discount + TOTAL + Payment),
 * with built-in A4-centered PDF export & viewing when no printer is connected.
 */
public class ReceiptPrinter {
    private static final Logger logger = LoggerFactory.getLogger(ReceiptPrinter.class);
    private static final double POINTS_PER_MM = 72.0 / 25.4;
    private static final float PDF_SCALE = 4f;
    public static final String PDF_PRINTER_OPTION = "Save & Open as PDF (No Printer)";

    public enum BillLanguage { TA, BILINGUAL, EN }

    /** Result of a print attempt, with a message the cashier can understand. */
    public record Result(boolean ok, String message) {}

    private static Preferences prefs() {
        return Preferences.userRoot().node("supermarket-pos");
    }

    public static BillLanguage getBillLanguage() {
        String v = prefs().get("billLanguage", "TA");
        return switch (v) {
            case "EN" -> BillLanguage.EN;
            case "BILINGUAL" -> BillLanguage.BILINGUAL;
            default -> BillLanguage.TA;
        };
    }

    public static void setBillLanguage(BillLanguage lang) {
        if (lang == null) lang = BillLanguage.TA;
        prefs().put("billLanguage", lang.name());
    }

    public static boolean isBillTamil() {
        return getBillLanguage() != BillLanguage.EN;
    }

    public static boolean isEscPosDirect() {
        return prefs().getBoolean("escposDirect", false);
    }

    public static void setEscPosDirect(boolean enabled) {
        prefs().putBoolean("escposDirect", enabled);
    }

    // ------------------------------------------------------------------ public API

    /** Prints to the saved receipt printer, or opens as PDF if No Printer mode / virtual printer is active. */
    public static Result print(Sale sale, Window owner, boolean askPrinter) {
        return print(sale, owner, askPrinter, getBillLanguage());
    }

    public static Result print(Sale sale, Window owner, boolean askPrinter, BillLanguage lang) {
        CompanySettings company = new SettingsRepository().getCompanySettings();
        String configured = company.getReceiptPrinter();
        if (PDF_PRINTER_OPTION.equals(configured)) {
            return openPdf(sale, owner, lang);
        }
        if (configured == null || configured.isBlank()) {
            Printer def = Printer.getDefaultPrinter();
            if (def == null || isVirtualPrinter(def.getName())) {
                return openPdf(sale, owner, lang);
            }
        }
        return printVectorOrEscPos(sale, company, lang, owner, askPrinter);
    }

    private static boolean isVirtualPrinter(String name) {
        if (name == null) return true;
        String n = name.toLowerCase();
        return n.contains("print to pdf") || n.contains("xps") || n.contains("onenote") || n.contains("fax");
    }

    /** Generates the bill PDF centered on an A4 page and opens it directly in the system PDF viewer. */
    public static Result openPdf(Sale sale, Window owner) {
        return openPdf(sale, owner, getBillLanguage());
    }

    public static Result openPdf(Sale sale, Window owner, BillLanguage lang) {
        try {
            File billsDir = new File(AppConfig.getReportsDirectory(), "bills");
            if (!billsDir.exists()) billsDir.mkdirs();
            String safeInv = nz(sale.getInvoiceNo()).replaceAll("[^a-zA-Z0-9.-]", "_");
            if (safeInv.isEmpty()) safeInv = "Receipt_" + System.currentTimeMillis();
            File pdfFile = new File(billsDir, "Bill_" + safeInv + ".pdf");
            if (!savePdf(sale, pdfFile, lang)) {
                return new Result(false, "Unable to generate bill PDF.");
            }
            openFileInViewer(pdfFile);
            return new Result(true, "PDF opened: " + pdfFile.getName());
        } catch (Exception e) {
            logger.error("Failed to open bill PDF", e);
            return new Result(false, "PDF created, but could not open viewer: " + e.getMessage());
        }
    }

    private static void openFileInViewer(File file) throws Exception {
        if (java.awt.Desktop.isDesktopSupported()) {
            java.awt.Desktop desktop = java.awt.Desktop.getDesktop();
            if (desktop.isSupported(java.awt.Desktop.Action.OPEN)) {
                desktop.open(file);
                return;
            }
        }
        new ProcessBuilder("cmd", "/c", "start", "", file.getAbsolutePath()).start();
    }

    /** Shows the receipt on screen with Open PDF, Save PDF, and Print buttons. */
    public static void preview(Sale sale, Window owner) {
        CompanySettings company = new SettingsRepository().getCompanySettings();
        VBox receipt = buildReceipt(sale, company, widthPoints(company), getBillLanguage());
        receipt.setStyle("-fx-background-color: white; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.2), 10, 0, 0, 2);");

        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) stage.initOwner(owner);
        AppConfig.applyAppIcons(stage);
        stage.setTitle("Receipt - " + sale.getInvoiceNo());

        StackPane holder = new StackPane(receipt);
        holder.setPadding(new Insets(16));
        holder.setStyle("-fx-background-color: #E2E8F0;");
        ScrollPane scroll = new ScrollPane(holder);
        scroll.setFitToWidth(true);

        Button btnOpenPdf = new Button("Open PDF");
        btnOpenPdf.getStyleClass().add("btn-success");
        btnOpenPdf.setOnAction(e -> {
            Result r = openPdf(sale, stage, getBillLanguage());
            if (!r.ok()) com.cooldrinks.erp.utils.AlertUtils.showError("PDF", r.message());
        });
        Button btnSavePdf = new Button("Save PDF...");
        btnSavePdf.getStyleClass().add("btn-subtle");
        btnSavePdf.setOnAction(e -> {
            javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
            fc.setTitle("Save Bill PDF");
            String safeInv = nz(sale.getInvoiceNo()).replaceAll("[^a-zA-Z0-9.-]", "_");
            fc.setInitialFileName("Bill_" + (safeInv.isEmpty() ? "Receipt" : safeInv) + ".pdf");
            fc.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("PDF Files (*.pdf)", "*.pdf"));
            File out = fc.showSaveDialog(stage);
            if (out != null) {
                if (savePdf(sale, out)) {
                    com.cooldrinks.erp.utils.AlertUtils.showSuccess("PDF Saved", "Bill PDF saved to " + out.getName());
                } else {
                    com.cooldrinks.erp.utils.AlertUtils.showError("PDF Error", "Unable to save PDF.");
                }
            }
        });
        Button btnPrint = new Button("Print Receipt");
        btnPrint.getStyleClass().add("btn-primary");
        btnPrint.setOnAction(e -> {
            Result r = print(sale, stage, true);
            if (!r.ok()) com.cooldrinks.erp.utils.AlertUtils.showError("Print", r.message());
        });
        Button btnClose = new Button("Close");
        btnClose.getStyleClass().add("btn-subtle");
        btnClose.setOnAction(e -> stage.close());
        HBox actions = new HBox(10, btnClose, btnSavePdf, btnOpenPdf, btnPrint);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(10));

        BorderPane root = new BorderPane(scroll);
        root.setBottom(actions);
        scroll.getStyleClass().add(com.cooldrinks.erp.ui.TextSize.SKIP_CLASS);
        Scene scene = new Scene(root, Math.max(400, widthPoints(company) + 140), 660);
        com.cooldrinks.erp.ui.design.ThemeManager.apply(scene);
        stage.setScene(scene);
        stage.show();
    }

    /** The bill enlarged for reading on screen (used by Invoice View). */
    public static Node previewNode(Sale sale) {
        return previewNode(sale, getBillLanguage());
    }

    public static Node previewNode(Sale sale, BillLanguage lang) {
        CompanySettings company = new SettingsRepository().getCompanySettings();
        VBox receipt = buildReceipt(sale, company, widthPoints(company), lang);
        StackPane paper = new StackPane(receipt);
        paper.setPadding(new Insets(8, 8, 8, 8));
        paper.setStyle("-fx-background-color: white; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.25), 12, 0, 0, 3);");
        paper.setScaleX(1.65);
        paper.setScaleY(1.65);
        Group scaled = new Group(paper);
        StackPane holder = new StackPane(scaled);
        holder.setPadding(new Insets(24));
        holder.setStyle("-fx-background-color: #E2E8F0;");
        holder.setAlignment(Pos.TOP_CENTER);
        ScrollPane scroll = new ScrollPane(holder);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add(com.cooldrinks.erp.ui.TextSize.SKIP_CLASS);
        return scroll;
    }

    /**
     * Saves the bill as a crisp PDF on a page the size of the bill (same layout, Tamil rendered cleanly).
     */
    public static boolean savePdf(Sale sale, File file) {
        return savePdf(sale, file, getBillLanguage());
    }

    public static boolean savePdf(Sale sale, File file, BillLanguage lang) {
        try {
            byte[] png = onFxThread(() -> {
                CompanySettings company = new SettingsRepository().getCompanySettings();
                VBox receipt = buildReceipt(sale, company, widthPoints(company), lang);
                StackPane paper = new StackPane(receipt);
                paper.setPadding(new Insets(8, 8, 8, 8));
                paper.setStyle("-fx-background-color: white;");
                new Scene(new Group(paper));
                paper.applyCss();
                paper.layout();
                javafx.scene.SnapshotParameters sp = new javafx.scene.SnapshotParameters();
                sp.setFill(Color.WHITE);
                sp.setTransform(javafx.scene.transform.Transform.scale(PDF_SCALE, PDF_SCALE));
                javafx.scene.image.WritableImage img = paper.snapshot(sp, null);
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                javax.imageio.ImageIO.write(javafx.embed.swing.SwingFXUtils.fromFXImage(img, null), "png", out);
                return out.toByteArray();
            });
            com.lowagie.text.Image image = com.lowagie.text.Image.getInstance(png);
            float w = image.getWidth() / PDF_SCALE, h = image.getHeight() / PDF_SCALE;
            image.scaleAbsolute(w, h);
            // Page the size of the bill itself, so it looks like the printed bill on a phone (WhatsApp).
            float pageW = w, pageH = h;
            image.setAbsolutePosition(0, 0);
            com.lowagie.text.Document doc = new com.lowagie.text.Document(new com.lowagie.text.Rectangle(pageW, pageH), 0, 0, 0, 0);
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(file)) {
                com.lowagie.text.pdf.PdfWriter.getInstance(doc, fos);
                doc.open();
                doc.add(image);
                doc.close();
            }
            return file.length() > 0;
        } catch (Exception e) {
            logger.error("Could not save bill PDF {}", file, e);
            return false;
        }
    }

    private static <T> T onFxThread(java.util.concurrent.Callable<T> work) throws Exception {
        if (javafx.application.Platform.isFxApplicationThread()) return work.call();
        try {
            javafx.application.Platform.startup(() -> {});
        } catch (IllegalStateException alreadyRunning) {}
        java.util.concurrent.CompletableFuture<T> f = new java.util.concurrent.CompletableFuture<>();
        javafx.application.Platform.runLater(() -> {
            try { f.complete(work.call()); } catch (Throwable t) { f.completeExceptionally(t); }
        });
        return f.get(30, java.util.concurrent.TimeUnit.SECONDS);
    }

    /**
     * Clean, highly readable WhatsApp bill template (supports English & Tamil).
     */
    public static String textBill(Sale sale, CompanySettings company, boolean tamil) {
        BillLanguage lang = tamil ? BillLanguage.TA : BillLanguage.EN;
        Words w = Words.of(lang);
        String sep = "━━━━━━━━━━━━━━━━━━━━━━\n";
        String dash = "──────────────────────\n";
        StringBuilder sb = new StringBuilder();

        // Header
        sb.append("🛒 *").append(shopDisplayName(company, lang)).append("*\n");
        String place = joinNonEmpty(", ", company.getAddress(), company.getCity());
        if (!place.isEmpty()) sb.append("📍 ").append(place).append("\n");
        if (!nz(company.getPhone()).isEmpty()) sb.append("📞 ").append(company.getPhone()).append("\n");
        if (!nz(company.getGstin()).isEmpty()) sb.append("GSTIN: ").append(company.getGstin()).append("\n");
        sb.append(sep);

        // Invoice metadata
        sb.append("🧾 *").append(w.billNo()).append("* ").append(nz(sale.getInvoiceNo())).append("\n");
        sb.append("📅 ").append(billDate(sale.getInvoiceDate())).append("  •  🕒 ").append(billTime(sale)).append("\n");
        String cust = customerDisplay(sale);
        if (!cust.isEmpty()) sb.append("👤 ").append(cust).append("\n");
        if (sale.isWholesale()) sb.append("🏷️ *").append(w.wholesale()).append("*\n");
        sb.append(dash);

        // Itemized list
        sb.append(tamil ? "*பொருட்கள் விவரம்:*\n" : "*ITEMS PURCHASED*\n");
        double totalMrp = 0;
        int totalQty = 0;
        int idx = 1;
        if (sale.getItems() != null) {
            for (SaleItem it : sale.getItems()) {
                String unitSuffix = "";
                if ("BOX".equalsIgnoreCase(it.getUnit())) unitSuffix = " " + w.box();
                else if (it.getUnit() != null && !it.getUnit().isBlank()
                        && !"PCS".equalsIgnoreCase(it.getUnit()) && !"WS".equalsIgnoreCase(it.getUnit())) {
                    unitSuffix = " (" + it.getUnit() + ")";
                }
                sb.append(idx++).append(". *").append(itemName(it, lang)).append("*\n");
                sb.append("   ").append(it.getQty()).append(unitSuffix)
                  .append(" × ").append(money(it.getRate()))
                  .append("  =  *").append(money(it.getTotal())).append("*");
                if (it.getMrp() > it.getRate() + 0.005) {
                    sb.append("  ~(MRP ").append(money(it.getMrp())).append(")~");
                }
                sb.append("\n");
                totalQty += Math.max(0, it.getQty());
                totalMrp += (it.getMrp() > 0 ? Math.max(it.getMrp(), it.getRate()) : it.getRate()) * it.getQty();
            }
        }
        sb.append(dash);

        // Totals (always showing NET payable after points discount!)
        int lineCount = sale.getItems() != null ? sale.getItems().size() : 0;
        sb.append(tamil ? "பொருட்கள் / அளவு: " : "Items / Qty: ").append(lineCount).append(" / ").append(totalQty).append("\n");
        double grossTotal = sale.getGrandTotal();
        double pointsDisc = Math.max(0, sale.getPointsValue());
        double total = Math.max(0, Math.round((grossTotal - pointsDisc) * 100.0) / 100.0);
        double saved = Math.round((totalMrp - grossTotal) * 100.0) / 100.0;
        if (saved > 0.005) {
            sb.append(w.totalMrp()).append(": ").append(money(totalMrp)).append("\n");
            sb.append(w.discount()).append(": -").append(money(saved)).append("\n");
        }
        if (pointsDisc > 0.005) {
            sb.append("⭐ ").append(w.paidByPoints()).append(" (").append(sale.getPointsRedeemed()).append(" pts): -").append(money(pointsDisc)).append("\n");
        }
        if (Math.abs(sale.getRoundOff()) >= 0.005) {
            String roSign = sale.getRoundOff() > 0 ? "+" : "-";
            sb.append(tamil ? "ரவுண்ட் ஆஃப்: " : "Round Off: ").append(roSign).append(money(Math.abs(sale.getRoundOff()))).append("\n");
        }
        sb.append(sep);
        sb.append("💰 *").append(w.total().toUpperCase()).append(": ").append(money(total)).append("*\n");
        sb.append(sep);
        if (saved > 0.005 || pointsDisc > 0.005) {
            double totalBenefits = Math.round((Math.max(0, saved) + pointsDisc) * 100.0) / 100.0;
            sb.append("🎉 *").append(w.saved()).append(" ").append(money(totalBenefits)).append("!*\n");
        }

        // Payment summary
        double moneyPaid = Math.max(0, sale.getPaidAmount() - sale.getPointsValue());
        double received = sale.getCashReceived() > 0 ? sale.getCashReceived() : moneyPaid;
        sb.append("💳 ").append(w.payment()).append(" *").append(payModeName(sale.getPaymentType(), lang)).append("*\n");
        sb.append("   ").append(w.received()).append(" ").append(money(received)).append("\n");
        double change = Math.round((received - moneyPaid) * 100.0) / 100.0;
        if (change > 0.005) sb.append("   ").append(w.change()).append(" ").append(money(change)).append("\n");
        if (sale.getBalanceAmount() > 0.005) {
            sb.append("⚠️ *").append(w.due()).append(" ").append(money(sale.getBalanceAmount())).append("*\n");
        }

        // GST breakdown
        double gstAmt = sale.getCgst() + sale.getSgst() + sale.getIgst();
        if (gstAmt > 0.005) {
            sb.append(dash);
            sb.append(tamil ? "GST விவரம் (MRP-க்குள் அடக்கம்):\n" : "GST Included in MRP:\n");
            sb.append("Taxable: ").append(money(sale.getSubtotal()))
              .append(" | CGST: ").append(money(sale.getCgst()))
              .append(" | SGST: ").append(money(sale.getSgst())).append("\n");
        }

        // Loyalty Points
        if (sale.getPointsEarned() > 0 || sale.getPointsRedeemed() > 0) {
            int balance = sale.getCustomerId() > 0 ? LoyaltyService.getBalance(sale.getCustomerId()) : sale.getPointsBalance();
            int prev = LoyaltyService.previousBalanceForSale(sale.getCustomerId(), sale.getId(), sale.getPointsEarned(), sale.getPointsRedeemed());
            LoyaltyService.BillPointsBreakdown bd = sale.getPointsEarned() > 0 ? LoyaltyService.breakdownForSale(sale) : null;
            sb.append(dash);
            sb.append("⭐ *").append(w.points()).append("*\n");
            if (bd != null && !bd.categories().isEmpty()) {
                for (LoyaltyService.CategoryPoint cp : bd.categories()) {
                    if (cp.points() > 0) sb.append("   • ").append(cp.categoryName()).append(": +").append(cp.points()).append(" pts\n");
                }
            }
            sb.append("   ").append(tamil ? "முந்தையது" : "Previous").append(": ").append(prev)
              .append("  |  +").append(sale.getPointsEarned())
              .append(sale.getPointsRedeemed() > 0 ? "  |  -" + sale.getPointsRedeemed() : "")
              .append("  =  *").append(balance).append(" pts*\n");
        }

        // UPI quick-pay reminder
        String upi = nz(company.getUpiId());
        if (!upi.isEmpty() && sale.getBalanceAmount() > 0.005) {
            sb.append(dash);
            sb.append("📲 UPI: `").append(upi).append("`\n");
        }

        sb.append(sep);
        sb.append("🙏 ").append(w.thanks()).append("\n");
        if (!nz(company.getPhone()).isEmpty()) {
            sb.append(tamil ? "ஆர்டர் செய்ய WhatsApp: " : "Order on WhatsApp: ").append(company.getPhone());
        }
        return sb.toString();
    }

    /** Names of printers installed on this PC. */
    public static List<String> installedPrinters() {
        List<String> names = new ArrayList<>();
        for (Printer p : Printer.getAllPrinters()) names.add(p.getName());
        names.sort(String::compareToIgnoreCase);
        return names;
    }

    /** A sample (unsaved) bill used by Settings > Preview / Open Sample PDF. */
    public static Sale sampleSale() {
        Sale s = new Sale();
        s.setInvoiceNo("1025");
        s.setInvoiceDate(java.time.LocalDate.now().toString());
        s.setCustomerName("Walk-in Customer");
        s.setPaymentType("CASH");
        List<SaleItem> items = new ArrayList<>();
        items.add(sampleItem("Ponni Boiled Rice 1kg", "பொன்னி அரிசி", 2, "PCS", 68.0, 75.0, 0));
        items.add(sampleItem("Toor Dal 1kg", "துவரம் பருப்பு", 1, "PCS", 125.0, 140.0, 0));
        items.add(sampleItem("Cooking Oil 1L", "சமையல் எண்ணெய்", 1, "PCS", 150.0, 160.0, 5));
        double total = items.stream().mapToDouble(SaleItem::getTotal).sum();
        s.setItems(items);
        s.setGrandTotal(total);
        s.setPaidAmount(total);
        s.setCashReceived(500.0);
        s.setCgst(items.stream().mapToDouble(SaleItem::getCgst).sum());
        s.setSgst(items.stream().mapToDouble(SaleItem::getSgst).sum());
        s.setSubtotal(items.stream().mapToDouble(SaleItem::getTaxableAmount).sum());
        return s;
    }

    // ------------------------------------------------------------------ building

    static double widthPoints(CompanySettings company) {
        int mm = company.getReceiptWidthMm() == 58 ? 58 : 76;
        // 76mm paper (often labeled 80mm) has ~66mm safe printable width; 58mm has ~48mm.
        return (mm == 58 ? 48 : 66) * POINTS_PER_MM;
    }

    record Words(String billNo, String date, String time, String sno, String item, String qtyCol, String amount,
                 String rate, String qty, String box, String totalMrp, String discount, String total, String saved,
                 String payment, String received, String change, String due, String paidByPoints, String points,
                 String balance, String customer, String wholesale, String taxable, String thanks) {
        static Words of(BillLanguage lang) {
            return lang != BillLanguage.EN
                    ? new Words("பில் எண்:", "தேதி:", "நேரம்:", "S.No", "பொருள்", "Qty", "தொகை",
                    "விலை", "அளவு", "பெட்டி", "மொத்த MRP", "தள்ளுபடி", "மொத்தம்", "சேமிப்பு",
                    "பணம் செலுத்தும் முறை:", "பெறப்பட்ட தொகை:", "திருப்பித் தர வேண்டியது:", "நிலுவை (கடன்):",
                    "புள்ளிகள் மூலம்", "புள்ளிகள்", "இருப்பு", "வாடிக்கையாளர்:",
                    "மொத்த விற்பனை (B2B) பில்", "வரி விதிக்கத்தக்க மதிப்பு", "நன்றி! மீண்டும் வருக!")
                    : new Words("Bill No:", "Date:", "Time:", "S.No", "Item", "Qty", "Amount",
                    "Rate", "Qty", "box", "Total MRP", "Discount", "TOTAL", "You saved",
                    "Payment:", "Received:", "Change:", "Balance due (credit):",
                    "Paid by points", "Points", "Balance", "Customer:",
                    "WHOLESALE (B2B) BILL", "Taxable value", "Thank you! Visit again!");
        }
    }

    static String payModeName(String mode, BillLanguage lang) {
        String m = nz(mode).toUpperCase();
        if (lang == BillLanguage.EN) {
            return switch (m) { case "CASH" -> "Cash"; case "CARD" -> "Card"; case "SPLIT" -> "Split"; case "" -> "-"; default -> m; };
        }
        return switch (m) { case "CASH" -> "ரொக்கம்"; case "CARD" -> "கார்டு"; case "SPLIT" -> "பகிர்வு"; case "" -> "-"; default -> m; };
    }

    private static final Color SAVING_GREEN = Color.web("#15803D");

    public static VBox buildReceipt(Sale sale, CompanySettings company, double width) {
        return buildReceipt(sale, company, width, getBillLanguage());
    }

    public static VBox buildReceipt(Sale sale, CompanySettings company, double width, boolean tamil) {
        return buildReceipt(sale, company, width, tamil ? BillLanguage.TA : BillLanguage.EN);
    }

    /**
     * The shop's bill format (same as the sample bill the shop gave):
     *   Shop name / Address | Phone / Bill No + Date / Item - Amount /
     *   each item: name (bold) + amount, then "MRP | Rate | Qty" /
     *   Total MRP, Discount (green), big TOTAL, "You saved" (green) /
     *   payment, received, change / points / QR codes (WhatsApp order + UPI pay) / thank you.
     */
    public static VBox buildReceipt(Sale sale, CompanySettings company, double width, BillLanguage lang) {
        boolean narrow = width < 150;
        boolean ta = lang != BillLanguage.EN;
        double base = narrow ? 7.0 : 7.8;
        String family = pickFont();
        Words w = Words.of(lang);

        VBox box = new VBox(2);
        box.setPrefWidth(width);
        box.setMinWidth(width);
        box.setMaxWidth(width);
        box.setPadding(new Insets(2, 2, 6, 2));
        box.setStyle("-fx-background-color: white;");
        // Already in the right language and sized for paper: keep Tamil translation and Text-size away.
        box.getStyleClass().addAll("no-translate", com.cooldrinks.erp.ui.TextSize.SKIP_CLASS);

        double contentW = width - 4;

        // ---- Logo (only printed when With Logo is enabled; default is Without Logo) ----
        if (company != null && company.isPrintLogo()) {
            double logoSize = narrow ? 34 : 42;
            ImageView logoView = AppConfig.createBillLogoView(company.getLogoPath(), logoSize, logoSize);
            if (logoView != null) {
                StackPane logoHolder = new StackPane(logoView);
                logoHolder.setAlignment(Pos.CENTER);
                logoHolder.setPrefWidth(contentW);
                logoHolder.setMaxWidth(contentW);
                logoHolder.setPadding(new Insets(0, 0, 1, 0));
                box.getChildren().add(logoHolder);
            }
        }
        box.getChildren().add(center(shopDisplayName(company, lang), family, base + 3.5, true, contentW));
        String place = joinNonEmpty("  |  ",
                joinNonEmpty(", ", company != null ? company.getAddress() : "", company != null ? company.getCity() : ""),
                company != null ? company.getPhone() : "");
        if (!place.isEmpty()) box.getChildren().add(center(place, family, base, false, contentW));
        boolean gstShop = company != null && !nz(company.getGstin()).isEmpty();
        if (gstShop) box.getChildren().add(center("GSTIN: " + company.getGstin().trim(), family, base - 1, false, contentW));

        // ---- Bordered Box: Bill No / Date + Time / Customer + Row/Column Grid Items Table ----
        VBox framedBill = new VBox(0);
        framedBill.setPrefWidth(contentW);
        framedBill.setMinWidth(contentW);
        framedBill.setMaxWidth(contentW);
        framedBill.setStyle("-fx-border-color: #111827; -fx-border-width: 1; -fx-background-color: white;");

        double innerW = contentW - 2; // subtract left+right 1px outer borders

        // Bill metadata box (top inside frame)
        VBox metaBox = new VBox(2);
        metaBox.setPrefWidth(innerW);
        metaBox.setPadding(new Insets(4, 5, 4, 5));
        metaBox.setStyle("-fx-border-color: #111827; -fx-border-width: 0 0 1 0;");

        Label lblBillNo = label(w.billNo() + " " + nz(sale.getInvoiceNo()), family, base, true);
        lblBillNo.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(lblBillNo, Priority.ALWAYS);

        Label lblDate = label(w.date() + " " + billDate(sale.getInvoiceDate()), family, base - 0.3, false);
        lblDate.setWrapText(false);
        Label lblTime = label(w.time() + " " + billTime(sale), family, base - 0.5, false);
        lblTime.setWrapText(false);
        VBox dateTimeCol = new VBox(1, lblDate, lblTime);
        dateTimeCol.setAlignment(Pos.TOP_RIGHT);
        dateTimeCol.setMinWidth(Region.USE_PREF_SIZE);

        HBox metaTop = new HBox(6, lblBillNo, dateTimeCol);
        metaTop.setAlignment(Pos.TOP_LEFT);
        metaBox.getChildren().add(metaTop);

        String cust = customerDisplay(sale);
        if (!cust.isEmpty()) {
            metaBox.getChildren().add(left(w.customer() + " " + cust, family, base - 0.3, false, innerW - 10));
        }
        if (sale.isWholesale()) {
            metaBox.getChildren().add(center(w.wholesale(), family, base - 0.3, true, innerW - 10));
        }
        framedBill.getChildren().add(metaBox);

        // Table column widths (sum == innerW)
        double snoW = narrow ? 18 : 22;
        double qtyW = narrow ? 24 : 28;
        double amtW = narrow ? 40 : 46;
        double itemW = Math.max(40, innerW - snoW - qtyW - amtW);

        Label hSno = label(w.sno(), family, base - 0.5, true);
        hSno.setWrapText(false);
        Label hItem = label(w.item(), family, base - 0.3, true);
        hItem.setWrapText(false);
        Label hQty = label(w.qtyCol(), family, base - 0.3, true);
        hQty.setWrapText(false);
        Label hAmt = label(w.amount(), family, base - 0.3, true);
        hAmt.setWrapText(false);

        // Header row with column borders
        framedBill.getChildren().add(buildTableRow(
                hSno, Pos.CENTER, snoW,
                hItem, Pos.CENTER_LEFT, itemW,
                hQty, Pos.CENTER, qtyW,
                hAmt, Pos.CENTER_RIGHT, amtW,
                true, true
        ));

        // Item rows with row & column borders
        double totalMrp = 0;
        int rowIdx = 0;
        List<SaleItem> items = sale.getItems() != null ? sale.getItems() : List.of();
        for (int i = 0; i < items.size(); i++) {
            SaleItem it = items.get(i);
            rowIdx++;
            boolean hasBottom = (i < items.size() - 1);

            VBox itemCellContent = new VBox(1);
            Label nameLbl = label(itemName(it, lang), family, base, true);
            nameLbl.setMaxWidth(itemW - 4);
            itemCellContent.getChildren().add(nameLbl);

            StringBuilder sub = new StringBuilder();
            if (it.getMrp() > it.getRate() + 0.005) sub.append("MRP ").append(money(it.getMrp())).append(" | ");
            sub.append(w.rate()).append(" ").append(money(it.getRate()));
            Label subLbl = label(sub.toString(), family, base - 1.2, false);
            subLbl.setMaxWidth(itemW - 4);
            itemCellContent.getChildren().add(subLbl);

            String unitU = nz(it.getUnit()).toUpperCase();
            String qtyText;
            if ("BOX".equals(unitU)) {
                qtyText = it.getQty() + "\n" + w.box();
            } else if (!unitU.isEmpty() && !"PCS".equals(unitU) && !"WS".equals(unitU)) {
                qtyText = it.getQty() == 1 ? nz(it.getUnit()) : it.getQty() + "×\n" + nz(it.getUnit());
            } else {
                qtyText = String.valueOf(it.getQty());
            }
            Label qtyLbl = label(qtyText, family, base - 0.7, false);
            qtyLbl.setTextAlignment(TextAlignment.CENTER);
            qtyLbl.setWrapText(false);

            Label amtLbl = label(money(it.getTotal()), family, base, true);
            amtLbl.setWrapText(false);

            framedBill.getChildren().add(buildTableRow(
                    label(rowIdx + ".", family, base - 0.2, false), Pos.TOP_CENTER, snoW,
                    itemCellContent, Pos.TOP_LEFT, itemW,
                    qtyLbl, Pos.TOP_CENTER, qtyW,
                    amtLbl, Pos.TOP_RIGHT, amtW,
                    hasBottom, false
            ));

            totalMrp += (it.getMrp() > 0 ? Math.max(it.getMrp(), it.getRate()) : it.getRate()) * it.getQty();
        }
        box.getChildren().add(framedBill);

        // ---- Totals ----
        double grossTotal = sale.getGrandTotal();
        double pointsDisc = Math.max(0, sale.getPointsValue());
        double total = Math.max(0, Math.round((grossTotal - pointsDisc) * 100.0) / 100.0);
        double saved = Math.round((totalMrp - grossTotal) * 100.0) / 100.0;
        if (saved > 0.005) {
            box.getChildren().add(lr(w.totalMrp(), money(totalMrp), family, base + 0.3, false, contentW));
            Node disc = lr(w.discount(), money(saved), family, base + 0.3, false, contentW);
            Label discValue = (Label) ((HBox) disc).getChildren().get(2);
            discValue.setTextFill(SAVING_GREEN);
            discValue.setStyle(fontCss(family, base + 0.3, true));
            box.getChildren().add(disc);
            box.getChildren().add(solid(contentW));
        }
        if (pointsDisc > 0.005) {
            box.getChildren().add(lr(w.paidByPoints() + " (" + sale.getPointsRedeemed() + ")", "-" + money(pointsDisc), family, base, false, contentW));
        }
        if (Math.abs(sale.getRoundOff()) >= 0.005) {
            String roSign = sale.getRoundOff() > 0 ? "+" : "-";
            box.getChildren().add(lr(ta ? "ரவுண்ட் ஆஃப்" : "Round Off", roSign + money(Math.abs(sale.getRoundOff())), family, base, false, contentW));
        }
        box.getChildren().add(lr(w.total(), money(total), family, base + 4.5, true, contentW));
        if (saved > 0.005) {
            Label s = (Label) center(w.saved() + " " + money(saved), family, base + 1.2, true, contentW);
            s.setTextFill(SAVING_GREEN);
            box.getChildren().add(s);
        }
        box.getChildren().add(solid(contentW));

        // ---- Payment ----
        double moneyPaid = Math.max(0, sale.getPaidAmount() - sale.getPointsValue());
        double received = sale.getCashReceived() > 0 ? sale.getCashReceived() : moneyPaid;
        box.getChildren().add(left(w.payment() + " " + payModeName(sale.getPaymentType(), lang), family, base - 0.5, false, contentW));
        box.getChildren().add(left(w.received() + "  " + money(received), family, base - 0.5, false, contentW));
        double change = Math.round((received - moneyPaid) * 100.0) / 100.0;
        if (change > 0.005) box.getChildren().add(left(w.change() + " " + money(change), family, base - 0.5, false, contentW));
        if (sale.getBalanceAmount() > 0.005) {
            box.getChildren().add(lr(w.due(), money(sale.getBalanceAmount()), family, base, true, contentW));
        }

        // ---- GST (shown on bill whenever items carry GST — always included within MRP) ----
        double gst = sale.getCgst() + sale.getSgst() + sale.getIgst();
        if (gst > 0.005) {
            box.getChildren().add(thin(contentW));
            box.getChildren().add(center(ta ? "GST விவரம் (MRP-க்குள் அடக்கம்)" : "GST Included in MRP",
                    family, base - 1.2, true, contentW));
            box.getChildren().add(lr(w.taxable(), money(sale.getSubtotal()), family, base - 1.5, false, contentW));
            box.getChildren().add(lr("CGST + SGST", money(sale.getCgst()) + " + " + money(sale.getSgst()), family, base - 1.5, false, contentW));
            box.getChildren().add(lr(ta ? "மொத்த GST (MRP-ல் சேர்த்தது)" : "Total GST (Within MRP)",
                    money(gst), family, base - 1.4, true, contentW));
        }

        // ---- Points ----
        if (sale.getPointsEarned() > 0 || sale.getPointsRedeemed() > 0) {
            box.getChildren().add(thin(contentW));
            int balance = sale.getCustomerId() > 0 ? LoyaltyService.getBalance(sale.getCustomerId()) : sale.getPointsBalance();
            box.getChildren().add(center("⭐ " + w.points() + ": +" + sale.getPointsEarned() + "   |   " + w.balance() + ": " + balance, family, base, true, contentW));
        }

        // ---- QR codes: order on WhatsApp | pay by UPI ----
        box.getChildren().add(solid(contentW));
        String shopPhoneDigits = nz(company != null ? company.getPhone() : "").replaceAll("\\D", "");
        if (shopPhoneDigits.isEmpty()) shopPhoneDigits = "91" + DEFAULT_WHATSAPP_NUMBER;
        else if (shopPhoneDigits.length() == 10) shopPhoneDigits = "91" + shopPhoneDigits;

        double colW = Math.floor(contentW / 2.0) - 2;
        double qrSize = Math.max(54, Math.round(contentW * 0.42));
        HBox qrRow = new HBox(4);
        qrRow.setAlignment(Pos.TOP_CENTER);
        qrRow.getChildren().add(buildQrColumn("WhatsApp", "https://wa.me/" + shopPhoneDigits, qrSize, colW,
                ta ? "ஆர்டர் செய்ய ஸ்கேன் செய்யவும்" : "Scan to order on WhatsApp", family, base - 1.2));

        String upiPayload = buildUpiPayload(company, total);
        qrRow.getChildren().add(buildQrColumn("UPI", upiPayload, qrSize, colW,
                ta ? "UPI மூலம் பணம் செலுத்த ஸ்கேன் செய்யவும்" : "Scan to pay by UPI", family, base - 1.2));

        box.getChildren().add(qrRow);
        box.getChildren().add(solid(contentW));

        box.getChildren().add(center(w.thanks(), family, base + 1.0, true, contentW));
        return box;
    }
    private static VBox buildQrColumn(String title, String payload, double qrSize, double colW,
                                      String caption, String family, double captionSize) {
        VBox col = new VBox(2);
        col.setAlignment(Pos.TOP_CENTER);
        col.setPrefWidth(colW);
        col.setMinWidth(colW);
        col.setMaxWidth(colW);

        col.getChildren().add(center(title, family, captionSize + 0.7, true, colW));
        ImageView qrView = generateQrView(payload, qrSize);
        if (qrView != null) col.getChildren().add(qrView);
        col.getChildren().add(center(caption, family, captionSize, false, colW));
        return col;
    }

    public static final String DEFAULT_UPI_ID = "SBIBHIM.INSTANT96394965002781410@sbipay";
    public static final String DEFAULT_WHATSAPP_NUMBER = "9585150200";

    public static String resolveUpiId(CompanySettings company) {
        String raw = company != null ? nz(company.getUpiId()) : "";
        return raw.isEmpty() ? DEFAULT_UPI_ID : raw;
    }

    public static String buildUpiPayload(CompanySettings company, double amount) {
        return "upi://pay?pa=" + urlEncode(resolveUpiId(company))
                + "&pn=" + urlEncode(shopDisplayName(company, BillLanguage.EN))
                + "&am=" + FormatUtils.formatTwoDecimals(Math.max(0, amount)).replace(",", "")
                + "&cu=INR";
    }

    public static ImageView generateQrView(String payload, double sizePx) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 2);
            BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints);
            int mw = matrix.getWidth();
            int mh = matrix.getHeight();
            int scale = Math.max(3, (int) Math.ceil((sizePx * 3.0) / Math.max(1, mw)));
            int pxW = mw * scale;
            int pxH = mh * scale;
            BufferedImage img = new BufferedImage(pxW, pxH, BufferedImage.TYPE_INT_RGB);
            for (int my = 0; my < mh; my++) {
                int color = 0xFFFFFF;
                for (int mx = 0; mx < mw; mx++) {
                    color = matrix.get(mx, my) ? 0x000000 : 0xFFFFFF;
                    int x0 = mx * scale;
                    int y0 = my * scale;
                    for (int dy = 0; dy < scale; dy++) {
                        for (int dx = 0; dx < scale; dx++) {
                            img.setRGB(x0 + dx, y0 + dy, color);
                        }
                    }
                }
            }
            ImageView iv = new ImageView(SwingFXUtils.toFXImage(img, null));
            iv.setFitWidth(sizePx);
            iv.setFitHeight(sizePx);
            iv.setPreserveRatio(true);
            iv.setSmooth(false);
            return iv;
        } catch (Exception e) {
            logger.warn("Could not generate QR code for {}", payload, e);
            return null;
        }
    }

    private static String urlEncode(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    static String shopDisplayName(CompanySettings company, BillLanguage lang) {
        String raw = company != null ? nz(company.getCompanyName()) : "";
        boolean isAnnachi = raw.isEmpty()
                || raw.toLowerCase().contains("annachi")
                || raw.toLowerCase().contains("mallika")
                || raw.toLowerCase().contains("cooldrinks")
                || raw.equalsIgnoreCase("MY SUPERMARKET");
        if (lang != BillLanguage.EN && isAnnachi) {
            return "அண்ணாச்சி சூப்பர் மார்க்கெட்";
        }
        return isAnnachi ? "ANNACHI SUPERMARKET" : raw;
    }

    static String customerDisplay(Sale sale) {
        if (sale.getCustomerId() > 0) {
            Optional<Customer> c = new CustomerRepository().findById(sale.getCustomerId());
            if (c.isPresent() && !"WALK-IN".equalsIgnoreCase(c.get().getCode())) {
                return c.get().getName() + (c.get().getMobile() != null && !c.get().getMobile().isBlank() ? " (" + c.get().getMobile() + ")" : "");
            }
            return "";
        }
        String n = nz(sale.getCustomerName());
        return n.isEmpty() || n.startsWith("Walk-in") ? "" : n;
    }

    /** Formats item name: Tamil name in TA mode (fallback to English), English (Tamil) in Bilingual mode. */
    static String itemName(SaleItem it, BillLanguage lang) {
        String name = nz(it.getProductName());
        String ta = nz(it.getProductNameTamil());
        int slash = name.indexOf(" / ");
        if (slash > 0) {
            if (ta.isEmpty()) ta = name.substring(slash + 3).trim();
            name = name.substring(0, slash).trim();
        }
        if (lang == BillLanguage.TA) {
            return !ta.isEmpty() ? ta : name;
        }
        if (lang == BillLanguage.BILINGUAL) {
            if (!ta.isEmpty() && !name.isEmpty() && !ta.equalsIgnoreCase(name)) return name + " (" + ta + ")";
            return !name.isEmpty() ? name : ta;
        }
        return !name.isEmpty() ? name : ta;
    }

    /** 2026-11-17 -> 17-11-2026 */
    static String billDate(String iso) {
        try {
            return java.time.LocalDate.parse(nz(iso).substring(0, 10)).format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        } catch (Exception e) {
            return nz(iso);
        }
    }

    /** Formats billing time in local timezone (e.g. 01:35 PM) from Sale.createdAt (SQLite UTC) or current time. */
    static String billTime(Sale sale) {
        DateTimeFormatter outFmt = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
        String raw = sale != null ? nz(sale.getCreatedAt()) : "";
        if (!raw.isEmpty()) {
            try {
                if (raw.endsWith("Z") || raw.contains("+")) {
                    return OffsetDateTime.parse(raw).atZoneSameInstant(ZoneId.systemDefault()).format(outFmt);
                }
                if (raw.length() >= 19 && raw.charAt(10) == ' ') {
                    // SQLite CURRENT_TIMESTAMP is stored in UTC as 'yyyy-MM-dd HH:mm:ss'
                    LocalDateTime utc = LocalDateTime.parse(raw.substring(0, 19).replace(' ', 'T'));
                    return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(ZoneId.systemDefault()).format(outFmt);
                }
                if (raw.length() >= 19) {
                    return LocalDateTime.parse(raw.substring(0, 19)).format(outFmt);
                }
            } catch (Exception ignored) {}
        }
        return LocalTime.now().format(outFmt);
    }

    private static HBox buildTableRow(
            Node c1, Pos p1, double w1,
            Node c2, Pos p2, double w2,
            Node c3, Pos p3, double w3,
            Node c4, Pos p4, double w4,
            boolean bottomBorder, boolean header) {
        HBox row = new HBox(0,
                tableCell(c1, p1, w1, true),
                tableCell(c2, p2, w2, true),
                tableCell(c3, p3, w3, true),
                tableCell(c4, p4, w4, false)
        );
        row.setFillHeight(true);
        row.setAlignment(Pos.TOP_LEFT);
        StringBuilder st = new StringBuilder();
        if (header) st.append("-fx-background-color: #F8FAFC; ");
        if (bottomBorder) st.append("-fx-border-color: #111827; -fx-border-width: 0 0 1 0;");
        row.setStyle(st.toString());
        return row;
    }

    private static StackPane tableCell(Node content, Pos align, double width, boolean rightBorder) {
        StackPane cell = new StackPane(content);
        cell.setAlignment(align);
        cell.setPrefWidth(width);
        cell.setMinWidth(width);
        cell.setMaxWidth(width);
        cell.setPadding(new Insets(3, 2, 3, 2));
        if (rightBorder) {
            cell.setStyle("-fx-border-color: #111827; -fx-border-width: 0 1 0 0;");
        }
        return cell;
    }

    private static String money(double v) {
        return "₹" + FormatUtils.formatTwoDecimals(v);
    }

    private static Node solid(double width) {
        javafx.scene.shape.Line line = new javafx.scene.shape.Line(0, 0, width - 1, 0);
        line.setStroke(Color.BLACK);
        line.setStrokeWidth(0.9);
        StackPane holder = new StackPane(line);
        holder.setPadding(new Insets(4, 0, 4, 0));
        holder.setAlignment(Pos.CENTER_LEFT);
        return holder;
    }

    private static Node thin(double width) {
        javafx.scene.shape.Line line = new javafx.scene.shape.Line(0, 0, width - 1, 0);
        line.setStroke(Color.web("#9CA3AF"));
        line.setStrokeWidth(0.5);
        StackPane holder = new StackPane(line);
        holder.setPadding(new Insets(3, 0, 3, 0));
        holder.setAlignment(Pos.CENTER_LEFT);
        return holder;
    }

    // ------------------------------------------------------------------ printing

    private static Result printVectorOrEscPos(Sale sale, CompanySettings company, BillLanguage lang,
                                                Window owner, boolean askPrinter) {
        javax.print.PrintService printService = findAwtPrintService(company.getReceiptPrinter());
        if (printService == null) {
            return new Result(false, "No printer found. Install the receipt printer in your OS, then choose it in Settings > Printer.");
        }

        double baseWidthPt = widthPoints(company);
        // Optional RAW ESC/POS 203 DPI direct raster path (when enabled in Settings > Printer)
        if (!askPrinter && isEscPosDirect()
                && printService.isDocFlavorSupported(javax.print.DocFlavor.BYTE_ARRAY.AUTOSENSE)) {
            try {
                if (VectorReceiptRenderer.printEscPosDirect(printService, sale, company, baseWidthPt, lang)) {
                    return new Result(true, "Printed (ESC/POS 203 DPI) on " + printService.getName());
                }
            } catch (Exception ex) {
                logger.warn("Direct ESC/POS print failed on {}, falling back to vector driver print", printService.getName(), ex);
            }
        }

        try {
            java.awt.print.PrinterJob awtJob = java.awt.print.PrinterJob.getPrinterJob();
            awtJob.setJobName("Annachi POS Bill");
            awtJob.setPrintService(printService);

            javax.print.attribute.PrintRequestAttributeSet attrs = new javax.print.attribute.HashPrintRequestAttributeSet();
            attrs.add(javax.print.attribute.standard.PrintQuality.HIGH);

            if (askPrinter) {
                buildCenteredThermalBook(awtJob, printService, sale, company, lang, baseWidthPt);
                if (!awtJob.printDialog(attrs)) {
                    return new Result(false, "Printing cancelled.");
                }
                javax.print.PrintService chosen = awtJob.getPrintService();
                if (chosen != null) printService = chosen;

                // Use the exact same ESC/POS 203 DPI path when enabled, even when printed from Preview
                if (isEscPosDirect()
                        && printService.isDocFlavorSupported(javax.print.DocFlavor.BYTE_ARRAY.AUTOSENSE)) {
                    try {
                        if (VectorReceiptRenderer.printEscPosDirect(printService, sale, company, baseWidthPt, lang)) {
                            return new Result(true, "Printed (ESC/POS 203 DPI) on " + printService.getName());
                        }
                    } catch (Exception ex) {
                        logger.warn("Direct ESC/POS print from preview failed on {}, falling back to centered vector driver print", printService.getName(), ex);
                    }
                }
            }

            // Strip any Windows Print Dialog A4/Letter MediaPrintableArea/Media overrides so Preview & Print uses
            // the exact same zero-padding centered Book PageFormat as straight printing
            javax.print.attribute.PrintRequestAttributeSet cleanAttrs = new javax.print.attribute.HashPrintRequestAttributeSet();
            cleanAttrs.add(javax.print.attribute.standard.PrintQuality.HIGH);
            for (javax.print.attribute.Attribute a : attrs.toArray()) {
                if (a instanceof javax.print.attribute.standard.Copies
                        || a instanceof javax.print.attribute.standard.PageRanges
                        || a instanceof javax.print.attribute.standard.Chromaticity
                        || a instanceof javax.print.attribute.standard.PrintQuality) {
                    cleanAttrs.add(a);
                }
            }

            awtJob.setPrintService(printService);
            buildCenteredThermalBook(awtJob, printService, sale, company, lang, baseWidthPt);
            awtJob.print(cleanAttrs);
            return new Result(true, "Printed on " + printService.getName());
        } catch (Exception e) {
            logger.error("Receipt printing failed", e);
            return new Result(false, "Print error: " + e.getMessage());
        }
    }

    private static void buildCenteredThermalBook(java.awt.print.PrinterJob awtJob,
                                                 javax.print.PrintService printService,
                                                 Sale sale,
                                                 CompanySettings company,
                                                 BillLanguage lang,
                                                 double baseWidthPt) throws Exception {
        double physicalRollW = (company != null && company.getReceiptWidthMm() == 58 ? 58.0 : 80.0) * POINTS_PER_MM;
        java.awt.print.PageFormat pf = awtJob.defaultPage();
        java.awt.print.Paper initialPaper = new java.awt.print.Paper();
        initialPaper.setSize(physicalRollW, 842.0);
        initialPaper.setImageableArea(0, 0, physicalRollW, 842.0);
        pf.setPaper(initialPaper);
        pf.setOrientation(java.awt.print.PageFormat.PORTRAIT);
        java.awt.print.PageFormat validatedPf = awtJob.validatePage(pf);

        double imgW = validatedPf.getImageableWidth();
        double targetW = imgW > 40 ? Math.min(baseWidthPt, imgW) : baseWidthPt;
        double receiptHeightPt = VectorReceiptRenderer.measureHeight(sale, company, targetW, lang);

        double hwLeft = Math.max(0, validatedPf.getImageableX());
        double hwTop = Math.max(0, validatedPf.getImageableY());
        double hwRight = Math.max(0, validatedPf.getWidth() - (hwLeft + validatedPf.getImageableWidth()));
        double paperW = Math.max(validatedPf.getWidth(), Math.max(physicalRollW, targetW + Math.max(hwLeft, hwRight) * 2.0));
        double paperH = Math.max(receiptHeightPt + 8, hwTop + receiptHeightPt + 8);

        java.awt.print.Paper exactPaper = new java.awt.print.Paper();
        exactPaper.setSize(paperW, paperH);
        exactPaper.setImageableArea(hwLeft, hwTop, Math.max(targetW, paperW - hwLeft - hwRight), Math.max(receiptHeightPt + 4, paperH - hwTop));
        validatedPf.setPaper(exactPaper);

        java.awt.print.Book book = new java.awt.print.Book();
        book.append((graphics, pageFormat, pageIndex) -> {
            if (pageIndex > 0) return java.awt.print.Printable.NO_SUCH_PAGE;
            java.awt.Graphics2D g2d = (java.awt.Graphics2D) graphics;
            double idealCenterX = (pageFormat.getWidth() - targetW) / 2.0;
            double minSafeX = pageFormat.getImageableX();
            double maxSafeX = pageFormat.getImageableX() + Math.max(0, pageFormat.getImageableWidth() - targetW);
            double drawX = Math.max(minSafeX, Math.min(maxSafeX, idealCenterX));
            g2d.translate(drawX, pageFormat.getImageableY());
            VectorReceiptRenderer.render(g2d, sale, company, targetW, lang);
            return java.awt.print.Printable.PAGE_EXISTS;
        }, validatedPf);

        awtJob.setPageable(book);
    }

    private static javax.print.PrintService findAwtPrintService(String name) {
        javax.print.PrintService[] services = javax.print.PrintServiceLookup.lookupPrintServices(null, null);
        if (name != null && !name.isBlank() && services != null) {
            for (javax.print.PrintService s : services) {
                if (s.getName().equals(name)) return s;
            }
            String lower = name.trim().toLowerCase();
            for (javax.print.PrintService s : services) {
                String sn = s.getName().toLowerCase();
                if (sn.contains(lower) || lower.contains(sn)) return s;
            }
        }
        javax.print.PrintService def = javax.print.PrintServiceLookup.lookupDefaultPrintService();
        if (def != null) return def;
        return (services != null && services.length > 0) ? services[0] : null;
    }

    static Printer findPrinter(String name) {
        if (name != null && !name.isBlank()) {
            Optional<Printer> match = Printer.getAllPrinters().stream().filter(p -> p.getName().equals(name)).findFirst();
            if (match.isPresent()) return match.get();
            String lower = name.trim().toLowerCase();
            Optional<Printer> ciMatch = Printer.getAllPrinters().stream()
                    .filter(p -> p.getName().toLowerCase().contains(lower) || lower.contains(p.getName().toLowerCase()))
                    .findFirst();
            if (ciMatch.isPresent()) return ciMatch.get();
        }
        return Printer.getDefaultPrinter();
    }

    // ------------------------------------------------------------------ helpers

    private static String pickFont() {
        for (String f : List.of(
                "Noto Sans Tamil", "Nirmala UI", "Kohinoor Tamil", "Tamil MN",
                "Tamil Sangam MN", "Latha", "Segoe UI", "Helvetica Neue")) {
            if (Font.getFamilies().contains(f)) return f;
        }
        return Font.getDefault().getFamily();
    }

    private static String fontCss(String family, double size, boolean bold) {
        return "-fx-font-family: '" + family + "'; -fx-font-size: " + size + "px; -fx-font-weight: " + (bold ? "bold" : "normal") + ";";
    }

    private static Label label(String text, String family, double size, boolean bold) {
        Label l = new Label(text);
        l.setFont(Font.font(family, bold ? FontWeight.BOLD : FontWeight.NORMAL, size));
        l.setStyle(fontCss(family, size, bold));
        l.setTextFill(Color.BLACK);
        l.setWrapText(true);
        return l;
    }

    private static Node left(String text, String family, double size, boolean bold, double width) {
        Label l = label(text, family, size, bold);
        l.setMaxWidth(width);
        return l;
    }

    private static Node center(String text, String family, double size, boolean bold, double width) {
        Label l = label(text, family, size, bold);
        l.setMaxWidth(width);
        l.setPrefWidth(width);
        l.setAlignment(Pos.CENTER);
        l.setTextAlignment(TextAlignment.CENTER);
        return l;
    }

    private static Node lr(String leftText, String rightText, String family, double size, boolean bold, double width) {
        Label l = label(leftText, family, size, bold);
        Label r = label(rightText, family, size, bold);
        r.setWrapText(false);
        r.setMinWidth(Region.USE_PREF_SIZE);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(4, l, spacer, r);
        row.setPrefWidth(width);
        row.setMaxWidth(width);
        row.setAlignment(Pos.TOP_LEFT);
        return row;
    }

    private static SaleItem sampleItem(String name, String tamil, int qty, String unit, double rate, double mrp, double gst) {
        SaleItem it = new SaleItem();
        it.setProductName(name);
        it.setProductNameTamil(tamil);
        it.setQty(qty);
        it.setUnit(unit);
        it.setRate(rate);
        it.setMrp(mrp);
        it.setGstPercent(gst);
        double total = qty * rate;
        double taxable = gst > 0 ? total / (1 + gst / 100.0) : total;
        it.setTaxableAmount(taxable);
        it.setCgst((total - taxable) / 2);
        it.setSgst((total - taxable) / 2);
        it.setTotal(total);
        return it;
    }

    static String nz(String s) { return s == null ? "" : s.trim(); }

    static String joinNonEmpty(String sep, String... parts) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                if (b.length() > 0) b.append(sep);
                b.append(p.trim());
            }
        }
        return b.toString();
    }
}
