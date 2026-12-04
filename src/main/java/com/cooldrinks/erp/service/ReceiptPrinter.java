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
import javafx.scene.shape.Rectangle;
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
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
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
        return print(buildReceipt(sale, company, widthPoints(company), lang), company, owner, askPrinter);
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
        try {
            scene.getStylesheets().add(ReceiptPrinter.class.getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}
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
        paper.setPadding(new Insets(12, 10, 14, 10));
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
     * Saves the bill as a crisp PDF centered on an A4 page (same layout, Tamil rendered cleanly).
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
                paper.setPadding(new Insets(12, 10, 14, 10));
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
            float pageW = Math.max(com.lowagie.text.PageSize.A4.getWidth(), w + 60f);
            float pageH = Math.max(com.lowagie.text.PageSize.A4.getHeight(), h + 72f);
            float x = (pageW - w) / 2f;
            float y = pageH - 36f - h;
            image.setAbsolutePosition(x, y);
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
     * Plain-text bill for WhatsApp sharing (same structure & wording as the printed bill).
     */
    public static String textBill(Sale sale, CompanySettings company, boolean tamil) {
        BillLanguage lang = tamil ? BillLanguage.TA : BillLanguage.EN;
        Words w = Words.of(lang);
        String line = "------------------------------\n";
        StringBuilder sb = new StringBuilder();
        sb.append("*").append(shopDisplayName(company, lang)).append("*\n");
        String place = joinNonEmpty(" | ", joinNonEmpty(", ", company.getAddress(), company.getCity()), company.getPhone());
        if (!place.isEmpty()) sb.append(place).append("\n");
        if (!nz(company.getGstin()).isEmpty()) sb.append("GSTIN: ").append(company.getGstin()).append("\n");
        sb.append(line);
        sb.append(w.billNo()).append(" ").append(nz(sale.getInvoiceNo())).append("\n");
        sb.append(w.date()).append(" ").append(billDate(sale.getInvoiceDate())).append("\n");
        String cust = customerDisplay(sale);
        if (!cust.isEmpty()) sb.append(w.customer()).append(" ").append(cust).append("\n");
        if (sale.isWholesale()) sb.append("*").append(w.wholesale()).append("*\n");
        sb.append(line);
        double totalMrp = 0;
        if (sale.getItems() != null) {
            for (SaleItem it : sale.getItems()) {
                sb.append("*").append(itemName(it, lang)).append("*  ").append(money(it.getTotal())).append("\n");
                if (it.getMrp() > it.getRate() + 0.005) sb.append("MRP ").append(money(it.getMrp())).append(" | ");
                sb.append(w.rate()).append(" ").append(money(it.getRate())).append(" | ").append(w.qty()).append(" ").append(it.getQty());
                if ("BOX".equalsIgnoreCase(it.getUnit())) sb.append(" ").append(w.box());
                sb.append("\n");
                totalMrp += (it.getMrp() > 0 ? Math.max(it.getMrp(), it.getRate()) : it.getRate()) * it.getQty();
            }
        }
        sb.append(line);
        double total = sale.getGrandTotal();
        double saved = Math.round((totalMrp - total) * 100.0) / 100.0;
        if (saved > 0.005) {
            sb.append(w.totalMrp()).append(": ").append(money(totalMrp)).append("\n");
            sb.append(w.discount()).append(": ").append(money(saved)).append("\n");
        }
        sb.append("*").append(w.total()).append(": ").append(money(total)).append("*\n");
        if (saved > 0.005) sb.append("🎉 ").append(w.saved()).append(" ").append(money(saved)).append("\n");
        sb.append(line);
        if (sale.getPointsValue() > 0.005) {
            sb.append(w.paidByPoints()).append(" (").append(sale.getPointsRedeemed()).append("): -").append(money(sale.getPointsValue())).append("\n");
        }
        double moneyPaid = Math.max(0, sale.getPaidAmount() - sale.getPointsValue());
        double received = sale.getCashReceived() > 0 ? sale.getCashReceived() : moneyPaid;
        sb.append(w.payment()).append(" ").append(payModeName(sale.getPaymentType(), lang)).append("\n");
        sb.append(w.received()).append(" ").append(money(received)).append("\n");
        double change = Math.round((received - moneyPaid) * 100.0) / 100.0;
        if (change > 0.005) sb.append(w.change()).append(" ").append(money(change)).append("\n");
        if (sale.getBalanceAmount() > 0.005) sb.append("*").append(w.due()).append(" ").append(money(sale.getBalanceAmount())).append("*\n");
        if (sale.getPointsEarned() > 0 || sale.getPointsRedeemed() > 0) {
            int balance = sale.getCustomerId() > 0 ? LoyaltyService.getBalance(sale.getCustomerId()) : sale.getPointsBalance();
            int prev = LoyaltyService.previousBalanceForSale(sale.getCustomerId(), sale.getId(), sale.getPointsEarned(), sale.getPointsRedeemed());
            LoyaltyService.BillPointsBreakdown bd = sale.getPointsEarned() > 0 ? LoyaltyService.breakdownForSale(sale) : null;
            sb.append("⭐ ").append(w.points()).append(":\n");
            if (bd != null && !bd.categories().isEmpty()) {
                for (LoyaltyService.CategoryPoint cp : bd.categories()) {
                    if (cp.points() > 0) sb.append("   • ").append(cp.categoryName()).append(": +").append(cp.points()).append("\n");
                }
            }
            sb.append("   ").append(lang != BillLanguage.EN ? "முந்தையது" : "Previous").append(": ").append(prev)
              .append(" | +").append(sale.getPointsEarned())
              .append(" => ").append(lang != BillLanguage.EN ? "மொத்தம்" : "Total").append(": ").append(balance).append("\n");
        }
        sb.append(line);
        sb.append(w.thanks()).append(" 🙏");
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
        int mm = company.getReceiptWidthMm() == 58 ? 58 : 80;
        return (mm - (mm == 58 ? 10 : 8)) * POINTS_PER_MM;
    }

    private record Words(String billNo, String date, String item, String amount, String rate, String qty, String box,
                         String totalMrp, String discount, String total, String saved, String payment, String received,
                         String change, String due, String paidByPoints, String points, String balance, String customer,
                         String wholesale, String taxable, String thanks) {
        static Words of(BillLanguage lang) {
            return lang != BillLanguage.EN
                    ? new Words("பில் எண்:", "தேதி:", "பொருள்", "தொகை", "விலை", "அளவு", "பெட்டி",
                    "மொத்த MRP", "தள்ளுபடி", "மொத்தம்", "சேமிப்பு", "பணம் செலுத்தும் முறை:", "பெறப்பட்ட தொகை:",
                    "திருப்பித் தர வேண்டியது:", "நிலுவை (கடன்):", "புள்ளிகள் மூலம்", "புள்ளிகள்", "இருப்பு", "வாடிக்கையாளர்:",
                    "மொத்த விற்பனை (B2B) பில்", "வரி விதிக்கத்தக்க மதிப்பு", "நன்றி! மீண்டும் வருக!")
                    : new Words("Bill No:", "Date:", "Item", "Amount", "Rate", "Qty", "box",
                    "Total MRP", "Discount", "TOTAL", "You saved", "Payment:", "Received:",
                    "Change:", "Balance due (credit):", "Paid by points", "Points", "Balance", "Customer:",
                    "WHOLESALE (B2B) BILL", "Taxable value", "Thank you! Visit again!");
        }
    }

    private static String payModeName(String mode, BillLanguage lang) {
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
     * Exact Annachi Supermarket Bill Format:
     *  - Outer receipt frame
     *  - Top 3-column header: WhatsApp Order QR | Annachi Logo | UPI Payment QR
     *  - Centered Shop Name, Address | Phone, GSTIN
     *  - Single outer-bordered Bill Info + Grid Item Table (S.No | Item | Qty | Amount)
     *  - Left Total MRP / Discount + Right Big Total + Centered Green Savings Banner
     *  - 2-Column Payment & Taxable / CGST + SGST Split
     *  - Loyalty Points (Today + Category breakdown + Previous + Total + Redeem Threshold)
     *  - App Store / Google Play & Social Follow Footer + Return Policy
     */
    public static VBox buildReceipt(Sale sale, CompanySettings company, double width, BillLanguage lang) {
        boolean narrow = width < 155;
        boolean ta = lang != BillLanguage.EN;
        double base = narrow ? 7.2 : 8.2;
        String family = pickFont();
        Words w = Words.of(lang);

        VBox box = new VBox(3);
        box.setPrefWidth(width);
        box.setMinWidth(width);
        box.setMaxWidth(width);
        box.setPadding(new Insets(6));
        box.setStyle("-fx-background-color: white; -fx-border-color: #111827; -fx-border-width: 1px;");
        box.getStyleClass().addAll("no-translate", com.cooldrinks.erp.ui.TextSize.SKIP_CLASS);

        double innerW = width - 14;

        // ---- 1. Top 3-Column Header: WhatsApp QR | Annachi Logo | UPI QR ----
        double qrSize = Math.max(32, Math.round(innerW * 0.21));
        double sideColW = Math.round(innerW * 0.30);

        String shopPhoneDigits = nz(company != null ? company.getPhone() : "").replaceAll("\\D", "");
        if (shopPhoneDigits.isEmpty()) shopPhoneDigits = "917871745188";
        else if (shopPhoneDigits.length() == 10) shopPhoneDigits = "91" + shopPhoneDigits;
        String waPayload = "https://wa.me/" + shopPhoneDigits;

        String rawUpi = company != null ? nz(company.getUpiId()) : "";
        if (rawUpi.isEmpty()) {
            String p10 = shopPhoneDigits.length() > 10 ? shopPhoneDigits.substring(shopPhoneDigits.length() - 10) : shopPhoneDigits;
            rawUpi = p10 + "@upi";
        }
        String upiPayload = "upi://pay?pa=" + urlEncode(rawUpi)
                + "&pn=" + urlEncode("Annachi Supermarket")
                + "&am=" + FormatUtils.formatTwoDecimals(Math.max(0, sale.getGrandTotal()))
                + "&cu=INR";

        VBox leftQrCol = buildQrColumn(
                "QR Code",
                waPayload,
                qrSize,
                sideColW,
                ta ? "வாட்ஸ்அப் மூலம்\nஆர்டர் செய்ய\nஸ்கேன் செய்யவும்!" : "Scan to order\non WhatsApp!",
                family, base - 2.3);

        ImageView logo = AppConfig.createLogoView(company != null ? company.getLogoPath() : null,
                Math.round(innerW * 0.35), Math.round(innerW * 0.31));
        VBox centerLogoCol = new VBox();
        centerLogoCol.setAlignment(Pos.TOP_CENTER);
        HBox.setHgrow(centerLogoCol, Priority.ALWAYS);
        if (logo != null) centerLogoCol.getChildren().add(logo);

        VBox rightQrCol = buildQrColumn(
                "UPI QR Code",
                upiPayload,
                qrSize,
                sideColW,
                ta ? "ஆன்லைனில் பணம்\nசெலுத்த ஸ்கேன்\nசெய்யவும்" : "Scan to pay\nonline via UPI",
                family, base - 2.3);

        HBox topHeaderRow = new HBox(2, leftQrCol, centerLogoCol, rightQrCol);
        topHeaderRow.setAlignment(Pos.TOP_CENTER);
        topHeaderRow.setPrefWidth(innerW);
        topHeaderRow.setMaxWidth(innerW);
        box.getChildren().add(topHeaderRow);

        // ---- 2. Shop Name, Address | Phone, GSTIN ----
        box.getChildren().add(center(shopDisplayName(company, lang), family, base + 4.5, true, innerW));
        String place = joinNonEmpty("  |  ",
                joinNonEmpty(", ", company != null ? company.getAddress() : "", company != null ? company.getCity() : ""),
                company != null ? company.getPhone() : "");
        if (!place.isEmpty()) {
            box.getChildren().add(center(place, family, base - 1.3, false, innerW));
        }
        if (company != null && !nz(company.getGstin()).isEmpty()) {
            box.getChildren().add(center("GSTIN: " + company.getGstin().trim(), family, base - 1.4, false, innerW));
        }

        // ---- 3. Boxed Bill Info + Items Grid Table ----
        VBox tableBox = new VBox(0);
        tableBox.setPrefWidth(innerW);
        tableBox.setMaxWidth(innerW);
        tableBox.setStyle("-fx-border-color: #111827; -fx-border-width: 0.9px; -fx-background-color: white;");

        double tableW = innerW - 2;

        VBox infoHeader = new VBox(2);
        infoHeader.setPadding(new Insets(4, 5, 4, 5));
        infoHeader.setStyle("-fx-border-color: transparent transparent #111827 transparent; -fx-border-width: 0 0 0.9px 0;");

        addPair(infoHeader, w.billNo() + " " + nz(sale.getInvoiceNo()),
                w.date() + " " + billDate(sale.getInvoiceDate()), family, base - 0.5, false, tableW - 10);

        String cust = customerDisplay(sale);
        if (!cust.isEmpty()) {
            infoHeader.getChildren().add(left(w.customer() + " " + cust, family, base - 0.7, false, tableW - 10));
        }
        if (sale.isWholesale()) {
            infoHeader.getChildren().add(center(w.wholesale(), family, base - 0.5, true, tableW - 10));
        }
        tableBox.getChildren().add(infoHeader);

        // Grid Columns: S.No | Item | Qty | Amount
        double wSno = Math.round(tableW * 0.13);
        double wQty = Math.round(tableW * 0.13);
        double wAmt = Math.round(tableW * 0.24);
        double wItem = tableW - wSno - wQty - wAmt;

        HBox gridHeader = buildGridRow(
                "S.No", wSno, Pos.CENTER,
                w.item(), wItem, Pos.CENTER_LEFT,
                "Qty", wQty, Pos.CENTER,
                w.amount(), wAmt, Pos.CENTER_RIGHT,
                family, base - 0.4, true, true
        );
        tableBox.getChildren().add(gridHeader);

        double totalMrp = 0;
        if (sale.getItems() != null) {
            int rowNum = 1;
            int totalRows = sale.getItems().size();
            for (SaleItem it : sale.getItems()) {
                String name = itemName(it, lang);
                StringBuilder sub = new StringBuilder();
                if (it.getMrp() > 0.005) sub.append("MRP ").append(money(it.getMrp())).append(" | ");
                sub.append(w.rate()).append(" ").append(money(it.getRate()));
                sub.append(" | ").append(w.qty()).append(" ").append(it.getQty());
                if ("BOX".equalsIgnoreCase(it.getUnit())) sub.append(" ").append(w.box());

                VBox itemCell = new VBox(1);
                itemCell.setPadding(new Insets(3, 4, 3, 4));
                itemCell.setPrefWidth(wItem);
                itemCell.setMinWidth(wItem);
                itemCell.setMaxWidth(wItem);
                itemCell.getChildren().addAll(
                        left(name, family, base - 0.3, true, wItem - 8),
                        left(sub.toString(), family, base - 1.6, false, wItem - 8)
                );

                HBox dataRow = buildGridItemRow(
                        rowNum + ".", wSno,
                        itemCell,
                        String.valueOf(it.getQty()), wQty,
                        money(it.getTotal()), wAmt,
                        family, base - 0.3, rowNum < totalRows
                );
                tableBox.getChildren().add(dataRow);
                rowNum++;

                double lineMrp = (it.getMrp() > 0 ? Math.max(it.getMrp(), it.getRate()) : it.getRate()) * it.getQty();
                totalMrp += lineMrp;
            }
        }
        box.getChildren().add(tableBox);

        // ---- 4. Totals Split Row + Centered Green Savings Banner ----
        double total = sale.getGrandTotal();
        double saved = Math.round((totalMrp - total) * 100.0) / 100.0;

        HBox totalsSplit = new HBox(6);
        totalsSplit.setAlignment(Pos.CENTER_LEFT);
        totalsSplit.setPadding(new Insets(4, 2, 2, 2));
        totalsSplit.setPrefWidth(innerW);
        totalsSplit.setMaxWidth(innerW);

        VBox leftTotals = new VBox(2);
        leftTotals.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(leftTotals, Priority.ALWAYS);
        if (totalMrp > 0.005) {
            leftTotals.getChildren().add(label(w.totalMrp() + ": " + money(totalMrp), family, base - 0.3, false));
        }
        if (saved > 0.005) {
            leftTotals.getChildren().add(label(w.discount() + ": " + money(saved), family, base - 0.3, false));
        }

        VBox rightGrandTotal = new VBox(0);
        rightGrandTotal.setAlignment(Pos.CENTER_RIGHT);
        rightGrandTotal.setMinWidth(Region.USE_PREF_SIZE);
        Label lblTotalTitle = label(w.total() + ":", family, base + 4.5, true);
        lblTotalTitle.setWrapText(false);
        Label lblTotalVal = label(money(total), family, base + 5.5, true);
        lblTotalVal.setWrapText(false);
        rightGrandTotal.getChildren().addAll(lblTotalTitle, lblTotalVal);

        totalsSplit.getChildren().addAll(leftTotals, rightGrandTotal);
        box.getChildren().add(totalsSplit);

        if (saved > 0.005) {
            String savingText = ta
                    ? "இந்த பில்லில் நீங்கள் சேமித்த தொகை: " + money(saved) + "!"
                    : "You saved " + money(saved) + " on this bill!";
            Label s = (Label) center(savingText, family, base + 1.5, true, innerW);
            s.setTextFill(SAVING_GREEN);
            s.setPadding(new Insets(2, 0, 2, 0));
            box.getChildren().add(s);
        }
        box.getChildren().add(solid(innerW));

        // ---- 5. 2-Column Payment & GST Breakdown Split ----
        if (sale.getPointsValue() > 0.005) {
            box.getChildren().add(lr(w.paidByPoints() + " (" + sale.getPointsRedeemed() + ")", "-" + money(sale.getPointsValue()), family, base - 0.8, false, innerW));
        }
        double moneyPaid = Math.max(0, sale.getPaidAmount() - sale.getPointsValue());
        double received = sale.getCashReceived() > 0 ? sale.getCashReceived() : moneyPaid;
        double change = Math.round((received - moneyPaid) * 100.0) / 100.0;
        double gst = sale.getCgst() + sale.getSgst() + sale.getIgst();

        HBox payTaxSplit = new HBox(6);
        payTaxSplit.setAlignment(Pos.CENTER_LEFT);
        payTaxSplit.setPadding(new Insets(2, 2, 2, 2));
        payTaxSplit.setPrefWidth(innerW);
        payTaxSplit.setMaxWidth(innerW);

        VBox leftPayCol = new VBox(2);
        leftPayCol.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(leftPayCol, Priority.ALWAYS);
        leftPayCol.getChildren().add(label((ta ? "பணம் செலுத்திய முறை: " : w.payment() + " ")
                + payModeName(sale.getPaymentType(), lang), family, base - 1.1, false));
        if (gst > 0.005) {
            leftPayCol.getChildren().add(label((ta ? "CGST + SGST தொகை: " : "CGST + SGST Total: ")
                    + money(total), family, base - 1.1, false));
        } else {
            leftPayCol.getChildren().add(label(w.received() + " " + money(received), family, base - 1.1, false));
        }
        if (sale.getBalanceAmount() > 0.005) {
            Label dueLbl = label(w.due() + " " + money(sale.getBalanceAmount()), family, base - 0.8, true);
            dueLbl.setTextFill(Color.web("#DC2626"));
            leftPayCol.getChildren().add(dueLbl);
        }

        Region vertLine = new Region();
        vertLine.setPrefWidth(0.9);
        vertLine.setMinWidth(0.9);
        vertLine.setMaxWidth(0.9);
        vertLine.setStyle("-fx-background-color: #6B7280;");

        VBox rightTaxCol = new VBox(2);
        rightTaxCol.setAlignment(Pos.CENTER_RIGHT);
        rightTaxCol.setMinWidth(Region.USE_PREF_SIZE);
        if (gst > 0.005) {
            rightTaxCol.getChildren().add(label(FormatUtils.formatTwoDecimals(sale.getSubtotal()), family, base - 1.1, false));
            rightTaxCol.getChildren().add(label(FormatUtils.formatTwoDecimals(sale.getCgst()) + " + "
                    + FormatUtils.formatTwoDecimals(sale.getSgst()), family, base - 1.1, false));
        } else {
            rightTaxCol.getChildren().add(label(money(moneyPaid), family, base - 1.1, false));
            if (change > 0.005) {
                rightTaxCol.getChildren().add(label(w.change() + " " + money(change), family, base - 1.3, false));
            }
        }

        payTaxSplit.getChildren().addAll(leftPayCol, vertLine, rightTaxCol);
        box.getChildren().add(payTaxSplit);
        box.getChildren().add(solid(innerW));

        // ---- 6. Loyalty Points (Today + Category breakdown + Previous + Total + Redeem Target) ----
        int currentCustBal = sale.getCustomerId() > 0 ? LoyaltyService.getBalance(sale.getCustomerId()) : sale.getPointsBalance();
        if (sale.getPointsEarned() > 0 || sale.getPointsRedeemed() > 0 || currentCustBal > 0) {
            int prevBal = LoyaltyService.previousBalanceForSale(
                    sale.getCustomerId(), sale.getId(), sale.getPointsEarned(), sale.getPointsRedeemed());
            LoyaltyService.Rules rules = LoyaltyService.loadRules();

            String ptsHead = ta
                    ? "★ உங்களது இன்றைய புள்ளிகள்: +" + sale.getPointsEarned() + "  |  மொத்த இருப்புப் புள்ளிகள்: " + currentCustBal
                    : "★ Today's Points: +" + sale.getPointsEarned() + "  |  Total Points Balance: " + currentCustBal;
            box.getChildren().add(center(ptsHead, family, base - 0.6, true, innerW));

            if (sale.getPointsEarned() > 0) {
                LoyaltyService.BillPointsBreakdown bd = LoyaltyService.breakdownForSale(sale);
                String catStr = bd != null ? bd.formatCategories() : "";
                String detailLine = (ta ? "முந்தைய புள்ளிகள்: " : "Previous: ") + prevBal
                        + (catStr.isEmpty() ? "" : "  (" + catStr + ")");
                box.getChildren().add(center(detailLine, family, base - 1.7, false, innerW));
            } else if (prevBal > 0 || sale.getPointsRedeemed() > 0) {
                String detailLine = (ta ? "முந்தைய புள்ளிகள்: " : "Previous: ") + prevBal
                        + (sale.getPointsRedeemed() > 0 ? (ta ? "  |  பயன்படுத்தியது: -" : "  |  Redeemed: -") + sale.getPointsRedeemed() : "");
                box.getChildren().add(center(detailLine, family, base - 1.7, false, innerW));
            }

            if (rules.minRedeem > 0) {
                long rewardAmt = Math.round(rules.minRedeem * rules.pointValue);
                String targetLine = ta
                        ? rules.minRedeem + " புள்ளிகள் சேர்ந்தால் ₹" + rewardAmt + " தள்ளுபடி!"
                        : "Collect " + rules.minRedeem + " points for ₹" + rewardAmt + " discount!";
                box.getChildren().add(center(targetLine, family, base - 1.6, false, innerW));
            }
            box.getChildren().add(thin(innerW));
        }

        // ---- 7. App Download & Social Follow Footer ----
        box.getChildren().add(buildPromoFooterRow(innerW, family, base, ta));
        box.getChildren().add(solid(innerW));

        // ---- 8. Thank You & Return Policy ----
        box.getChildren().add(center(w.thanks(), family, base + 1.5, true, innerW));
        String exchangeNote = ta
                ? "பொருட்களை மாற்ற 3 நாட்களுக்குள் பில்லுடன் வரவும்"
                : "Bring this bill within 3 days for product exchange";
        box.getChildren().add(center(exchangeNote, family, base - 1.6, false, innerW));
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

    private static ImageView generateQrView(String payload, double sizePx) {
        try {
            int px = (int) Math.max(96, Math.round(sizePx * 3));
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, px, px, hints);
            BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < px; y++) {
                for (int x = 0; x < px; x++) {
                    img.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xFFFFFF);
                }
            }
            ImageView iv = new ImageView(SwingFXUtils.toFXImage(img, null));
            iv.setFitWidth(sizePx);
            iv.setFitHeight(sizePx);
            iv.setPreserveRatio(true);
            return iv;
        } catch (Exception e) {
            logger.warn("Could not generate QR code for {}", payload, e);
            return null;
        }
    }

    private static HBox buildGridRow(String c1, double w1, Pos a1,
                                     String c2, double w2, Pos a2,
                                     String c3, double w3, Pos a3,
                                     String c4, double w4, Pos a4,
                                     String family, double size, boolean bold, boolean bottomSolid) {
        HBox row = new HBox(0);
        row.setAlignment(Pos.CENTER_LEFT);
        String bottomBorder = bottomSolid ? "#111827" : "#9CA3AF";
        row.setStyle("-fx-border-color: transparent transparent " + bottomBorder + " transparent; -fx-border-width: 0 0 0.8px 0;");

        row.getChildren().addAll(
                gridTextCell(c1, w1, a1, family, size, bold, true),
                gridTextCell(c2, w2, a2, family, size, bold, true),
                gridTextCell(c3, w3, a3, family, size, bold, true),
                gridTextCell(c4, w4, a4, family, size, bold, false)
        );
        return row;
    }

    private static HBox buildGridItemRow(String sno, double wSno,
                                         VBox itemCell,
                                         String qty, double wQty,
                                         String amt, double wAmt,
                                         String family, double size, boolean hasNextRow) {
        HBox row = new HBox(0);
        row.setAlignment(Pos.CENTER_LEFT);
        if (hasNextRow) {
            row.setStyle("-fx-border-color: transparent transparent #9CA3AF transparent; -fx-border-width: 0 0 0.6px 0;");
        }

        StackPane cSno = gridTextCell(sno, wSno, Pos.CENTER, family, size, false, true);
        itemCell.setStyle("-fx-border-color: transparent #111827 transparent transparent; -fx-border-width: 0 0.8px 0 0;");
        HBox.setHgrow(itemCell, Priority.NEVER);
        StackPane cQty = gridTextCell(qty, wQty, Pos.CENTER, family, size, false, true);
        StackPane cAmt = gridTextCell(amt, wAmt, Pos.CENTER_RIGHT, family, size, true, false);

        row.getChildren().addAll(cSno, itemCell, cQty, cAmt);
        return row;
    }

    private static StackPane gridTextCell(String text, double w, Pos align, String family, double size,
                                          boolean bold, boolean rightBorder) {
        Label l = label(text, family, size, bold);
        l.setWrapText(false);
        StackPane cell = new StackPane(l);
        cell.setAlignment(align);
        cell.setPadding(new Insets(3, 3, 3, 3));
        cell.setPrefWidth(w);
        cell.setMinWidth(w);
        cell.setMaxWidth(w);
        cell.setMaxHeight(Double.MAX_VALUE);
        if (rightBorder) {
            cell.setStyle("-fx-border-color: transparent #111827 transparent transparent; -fx-border-width: 0 0.8px 0 0;");
        }
        return cell;
    }

    private static HBox buildPromoFooterRow(double innerW, String family, double base, boolean ta) {
        double colW = Math.floor(innerW / 2.0) - 2;

        // Left: App download badges
        VBox appCol = new VBox(3);
        appCol.setAlignment(Pos.CENTER);
        appCol.setPrefWidth(colW);
        appCol.setMinWidth(colW);
        appCol.setMaxWidth(colW);
        appCol.getChildren().add(center(
                ta ? "எங்கள் புதிய மொபைல் செயலியைப் பதிவிறக்கவும்!" : "Download our mobile app!",
                family, base - 2.3, true, colW));

        Label badgePlay = new Label("▶ Google Play");
        badgePlay.setStyle("-fx-background-color: #111827; -fx-text-fill: white; -fx-font-size: 6.5px; -fx-font-weight: bold; -fx-padding: 2px 5px; -fx-background-radius: 3px;");
        badgePlay.setMinWidth(Region.USE_PREF_SIZE);

        Label badgeApp = new Label("App Store");
        badgeApp.setStyle("-fx-background-color: #111827; -fx-text-fill: white; -fx-font-size: 6.5px; -fx-font-weight: bold; -fx-padding: 2px 5px; -fx-background-radius: 3px;");
        badgeApp.setMinWidth(Region.USE_PREF_SIZE);

        HBox storeRow = new HBox(4, badgePlay, badgeApp);
        storeRow.setAlignment(Pos.CENTER);
        appCol.getChildren().add(storeRow);

        // Right: Social follow icons
        VBox socialCol = new VBox(3);
        socialCol.setAlignment(Pos.CENTER);
        socialCol.setPrefWidth(colW);
        socialCol.setMinWidth(colW);
        socialCol.setMaxWidth(colW);
        socialCol.getChildren().add(center(
                ta ? "வாராந்திர ஆஃபர்களை அறிய எங்களைப் பின்தொடரவும்" : "Follow us for weekly offers",
                family, base - 2.3, true, colW));

        Label ig = new Label("IG");
        ig.setStyle("-fx-background-color: #E1306C; -fx-text-fill: white; -fx-font-size: 7.5px; -fx-font-weight: 900; -fx-padding: 2px 5px; -fx-background-radius: 4px;");
        Label fb = new Label("f");
        fb.setStyle("-fx-background-color: #1877F2; -fx-text-fill: white; -fx-font-size: 8px; -fx-font-weight: 900; -fx-padding: 2px 6px; -fx-background-radius: 4px;");

        HBox socialRow = new HBox(6, ig, fb);
        socialRow.setAlignment(Pos.CENTER);
        socialCol.getChildren().add(socialRow);

        HBox promoRow = new HBox(4, appCol, socialCol);
        promoRow.setAlignment(Pos.CENTER);
        promoRow.setPadding(new Insets(3, 0, 3, 0));
        promoRow.setPrefWidth(innerW);
        promoRow.setMaxWidth(innerW);
        return promoRow;
    }

    private static String urlEncode(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String shopDisplayName(CompanySettings company, BillLanguage lang) {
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

    private static String customerDisplay(Sale sale) {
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
    private static String itemName(SaleItem it, BillLanguage lang) {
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

    private static void addPair(VBox box, String leftText, String rightText, String family, double size, boolean bold, double width) {
        Font f = Font.font(family, bold ? FontWeight.BOLD : FontWeight.NORMAL, size);
        if (textWidth(leftText, f) + textWidth(rightText, f) + 10 <= width) {
            box.getChildren().add(lr(leftText, rightText, family, size, bold, width));
        } else {
            box.getChildren().add(left(leftText, family, size, bold, width));
            Label r = label(rightText, family, size, bold);
            r.setMaxWidth(width);
            r.setPrefWidth(width);
            r.setAlignment(Pos.CENTER_RIGHT);
            r.setTextAlignment(TextAlignment.RIGHT);
            box.getChildren().add(r);
        }
    }

    private static double textWidth(String s, Font f) {
        javafx.scene.text.Text t = new javafx.scene.text.Text(s);
        t.setFont(f);
        return t.getLayoutBounds().getWidth();
    }

    /** 2026-11-17 -> 17-11-2026 */
    private static String billDate(String iso) {
        try {
            return java.time.LocalDate.parse(nz(iso).substring(0, 10)).format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
        } catch (Exception e) {
            return nz(iso);
        }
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

    private static Result print(VBox receipt, CompanySettings company, Window owner, boolean askPrinter) {
        Printer printer = findPrinter(company.getReceiptPrinter());
        if (printer == null) {
            return new Result(false, "No printer found. Install the receipt printer in Windows, then choose it in Settings > Printer.");
        }
        PrinterJob job = PrinterJob.createPrinterJob(printer);
        if (job == null) {
            return new Result(false, "Could not start a print job on " + printer.getName() + ".");
        }
        try {
            if (askPrinter && !job.showPrintDialog(owner)) {
                job.cancelJob();
                return new Result(false, "Printing cancelled.");
            }
            Printer used = job.getPrinter();
            PageLayout layout = used.createPageLayout(job.getJobSettings().getPageLayout().getPaper(),
                    PageOrientation.PORTRAIT, Printer.MarginType.HARDWARE_MINIMUM);

            Group group = new Group(receipt);
            new Scene(group);
            receipt.applyCss();
            receipt.layout();

            double scale = Math.min(1.0, layout.getPrintableWidth() / receipt.getWidth());
            double pageHeight = layout.getPrintableHeight() / scale;
            double total = receipt.getHeight();
            int pages = Math.max(1, (int) Math.ceil(total / pageHeight));

            boolean ok = true;
            for (int i = 0; i < pages && ok; i++) {
                receipt.getTransforms().setAll(new javafx.scene.transform.Scale(scale, scale),
                        new javafx.scene.transform.Translate(0, -i * pageHeight));
                receipt.setClip(new Rectangle(0, i * pageHeight, receipt.getWidth(), pageHeight));
                ok = job.printPage(layout, receipt);
            }
            receipt.getTransforms().clear();
            receipt.setClip(null);

            if (ok) {
                job.endJob();
                return new Result(true, "Printed on " + used.getName());
            }
            job.cancelJob();
            return new Result(false, "Printer " + used.getName() + " did not accept the receipt (" + job.getJobStatus() + ").");
        } catch (Exception e) {
            logger.error("Receipt printing failed", e);
            try { job.cancelJob(); } catch (Exception ignored) {}
            return new Result(false, "Print error: " + e.getMessage());
        }
    }

    static Printer findPrinter(String name) {
        if (name != null && !name.isBlank()) {
            Optional<Printer> match = Printer.getAllPrinters().stream().filter(p -> p.getName().equals(name)).findFirst();
            if (match.isPresent()) return match.get();
        }
        return Printer.getDefaultPrinter();
    }

    // ------------------------------------------------------------------ helpers

    private static String pickFont() {
        for (String f : List.of("Nirmala UI", "Latha", "Segoe UI")) {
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

    private static String nz(String s) { return s == null ? "" : s.trim(); }

    private static String joinNonEmpty(String sep, String... parts) {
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
