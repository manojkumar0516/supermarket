package com.cooldrinks.erp.service;

import com.cooldrinks.erp.model.CompanySettings;
import com.cooldrinks.erp.model.Customer;
import com.cooldrinks.erp.model.Sale;
import com.cooldrinks.erp.model.SaleItem;
import com.cooldrinks.erp.repository.CustomerRepository;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.*;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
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

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Prints a narrow till receipt (58 mm or 80 mm thermal roll) built from JavaFX nodes,
 * so English and Tamil text render with the system fonts. Long bills are split into pages.
 */
public class ReceiptPrinter {
    private static final Logger logger = LoggerFactory.getLogger(ReceiptPrinter.class);
    private static final double POINTS_PER_MM = 72.0 / 25.4;

    /** Result of a print attempt, with a message the cashier can understand. */
    public record Result(boolean ok, String message) {}

    // ------------------------------------------------------------------ public API

    /** Prints to the saved receipt printer (or Windows default). askPrinter=true shows the print dialog. */
    public static Result print(Sale sale, Window owner, boolean askPrinter) {
        CompanySettings company = new SettingsRepository().getCompanySettings();
        return print(buildReceipt(sale, company, widthPoints(company)), company, owner, askPrinter);
    }

    /** Shows the receipt on screen with a Print button (works without a printer). */
    public static void preview(Sale sale, Window owner) {
        CompanySettings company = new SettingsRepository().getCompanySettings();
        VBox receipt = buildReceipt(sale, company, widthPoints(company));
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

        Button btnPrint = new Button("Print Receipt");
        btnPrint.getStyleClass().add("btn-primary");
        btnPrint.setOnAction(e -> {
            Result r = print(sale, stage, true);
            if (!r.ok()) com.cooldrinks.erp.utils.AlertUtils.showError("Print", r.message());
        });
        Button btnClose = new Button("Close");
        btnClose.getStyleClass().add("btn-subtle");
        btnClose.setOnAction(e -> stage.close());
        HBox actions = new HBox(10, btnClose, btnPrint);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(10));

        BorderPane root = new BorderPane(scroll);
        root.setBottom(actions);
        scroll.getStyleClass().add(com.cooldrinks.erp.ui.TextSize.SKIP_CLASS); // receipt preview = real paper size
        Scene scene = new Scene(root, Math.max(380, widthPoints(company) + 120), 640);
        try {
            scene.getStylesheets().add(ReceiptPrinter.class.getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}
        stage.setScene(scene);
        stage.show();
    }

    /**
     * The bill exactly as it will print, enlarged for reading on screen (used by the Invoice View window).
     * Shown in the app's language.
     */
    public static Node previewNode(Sale sale) {
        CompanySettings company = new SettingsRepository().getCompanySettings();
        VBox receipt = buildReceipt(sale, company, widthPoints(company));
        // White "paper" around the bill (the bill itself keeps its exact print width).
        StackPane paper = new StackPane(receipt);
        paper.setPadding(new Insets(10, 8, 12, 8));
        paper.setStyle("-fx-background-color: white; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.25), 12, 0, 0, 3);");
        // Enlarge for the screen (paper size is small); Group keeps the scaled size for scrolling.
        paper.setScaleX(1.7);
        paper.setScaleY(1.7);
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
     * Saves the bill as a PDF that looks exactly like the printed bill (same layout, Tamil shown correctly).
     * The bill is drawn at high resolution and placed on a page the size of the receipt.
     * Can be called from any thread.
     */
    public static boolean savePdf(Sale sale, java.io.File file) {
        try {
            byte[] png = onFxThread(() -> {
                CompanySettings company = new SettingsRepository().getCompanySettings();
                VBox receipt = buildReceipt(sale, company, widthPoints(company));
                StackPane paper = new StackPane(receipt);
                paper.setPadding(new Insets(10, 8, 12, 8));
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
            image.setAbsolutePosition(0, 0);
            com.lowagie.text.Document doc = new com.lowagie.text.Document(new com.lowagie.text.Rectangle(w, h), 0, 0, 0, 0);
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

    private static final float PDF_SCALE = 4f; // sharp text when zoomed or printed

    private static <T> T onFxThread(java.util.concurrent.Callable<T> work) throws Exception {
        if (javafx.application.Platform.isFxApplicationThread()) return work.call();
        try {
            javafx.application.Platform.startup(() -> {}); // only needed when used outside the app window
        } catch (IllegalStateException alreadyRunning) {
            // normal case: the app is running
        }
        java.util.concurrent.CompletableFuture<T> f = new java.util.concurrent.CompletableFuture<>();
        javafx.application.Platform.runLater(() -> {
            try { f.complete(work.call()); } catch (Throwable t) { f.completeExceptionally(t); }
        });
        return f.get(30, java.util.concurrent.TimeUnit.SECONDS);
    }

    /**
     * The same bill as plain text for a WhatsApp message (*bold* is WhatsApp's bold).
     * Same lines and wording as the printed bill.
     */
    public static String textBill(Sale sale, CompanySettings company, boolean tamil) {
        Words w = Words.of(tamil);
        String line = "------------------------------\n";
        StringBuilder sb = new StringBuilder();
        sb.append("*").append(nz(company.getCompanyName())).append("*\n");
        String place = joinNonEmpty(" | ", joinNonEmpty(", ", company.getAddress(), company.getCity()), company.getPhone());
        if (!place.isEmpty()) sb.append(place).append("\n");
        sb.append(line);
        sb.append(w.billNo()).append(" ").append(nz(sale.getInvoiceNo())).append("\n");
        sb.append(w.date()).append(" ").append(billDate(sale.getInvoiceDate())).append("\n");
        if (sale.isWholesale()) sb.append("*").append(w.wholesale()).append("*\n");
        sb.append(line);
        double totalMrp = 0;
        if (sale.getItems() != null) {
            for (SaleItem it : sale.getItems()) {
                sb.append("*").append(itemName(it, tamil)).append("*  ").append(money(it.getTotal())).append("\n");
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
        sb.append(w.payment()).append(" ").append(payModeName(sale.getPaymentType(), tamil)).append("\n");
        sb.append(w.received()).append(" ").append(money(received)).append("\n");
        double change = Math.round((received - moneyPaid) * 100.0) / 100.0;
        if (change > 0.005) sb.append(w.change()).append(" ").append(money(change)).append("\n");
        if (sale.getBalanceAmount() > 0.005) sb.append("*").append(w.due()).append(" ").append(money(sale.getBalanceAmount())).append("*\n");
        if (sale.getPointsEarned() > 0 || sale.getPointsRedeemed() > 0) {
            int balance = sale.getCustomerId() > 0 ? LoyaltyService.getBalance(sale.getCustomerId()) : sale.getPointsBalance();
            sb.append("⭐ ").append(tamil ? w.points() + ": +" + sale.getPointsEarned() + " | " + w.balance() + ": " + balance
                    : "Points earned: " + sale.getPointsEarned() + " | Balance: " + balance).append("\n");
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

    /** A sample (unsaved) bill used by "Test Print" in Settings. */
    public static Sale sampleSale() {
        Sale s = new Sale();
        s.setInvoiceNo("TEST-0001");
        s.setInvoiceDate(java.time.LocalDate.now().toString());
        s.setCustomerName("Test Customer");
        s.setPaymentType("CASH");
        List<SaleItem> items = new ArrayList<>();
        items.add(sampleItem("Ponni Boiled Rice 1kg", "பொன்னி புழுங்கல் அரிசி 1கிலோ", 2, "PCS", 56.0, 0));
        items.add(sampleItem("Aavin Milk Blue 500ml", "ஆவின் பால் 500மி.லி", 3, "PCS", 23.0, 0));
        items.add(sampleItem("Parle-G Biscuit 250g", "பார்லே-ஜி பிஸ்கட் 250கி", 1, "BOX", 640.0, 18));
        double total = items.stream().mapToDouble(SaleItem::getTotal).sum();
        s.setItems(items);
        s.setGrandTotal(total);
        s.setPaidAmount(total);
        s.setCgst(items.stream().mapToDouble(SaleItem::getCgst).sum());
        s.setSgst(items.stream().mapToDouble(SaleItem::getSgst).sum());
        s.setSubtotal(items.stream().mapToDouble(SaleItem::getTaxableAmount).sum());
        return s;
    }

    // ------------------------------------------------------------------ building

    static double widthPoints(CompanySettings company) {
        int mm = company.getReceiptWidthMm() == 58 ? 58 : 80;
        // printable area is a few mm narrower than the roll
        return (mm - (mm == 58 ? 10 : 8)) * POINTS_PER_MM;
    }

    /** Bill text in English or Tamil (follows the language chosen in the app). */
    private record Words(String billNo, String date, String item, String amount, String rate, String qty, String box,
                         String totalMrp, String discount, String total, String saved, String payment, String received,
                         String change, String due, String paidByPoints, String points, String balance, String customer,
                         String wholesale, String taxable, String thanks, String thanks2) {
        static Words of(boolean tamil) {
            return tamil
                    ? new Words("பில் எண்:", "தேதி:", "பொருள்", "தொகை", "விலை", "அளவு", "பெட்டி",
                    "மொத்த MRP", "தள்ளுபடி", "மொத்தம்", "சேமிப்பு", "பணம் செலுத்தும் முறை:", "பெறப்பட்ட தொகை:",
                    "திருப்பித் தர வேண்டியது:", "நிலுவை (கடன்):", "புள்ளிகள் மூலம்", "புள்ளிகள்", "இருப்பு", "வாடிக்கையாளர்:",
                    "மொத்த விற்பனை (B2B) பில்", "வரி விதிக்கத்தக்க மதிப்பு", "நன்றி! மீண்டும் வருக!", "")
                    : new Words("Bill No:", "Date:", "Item", "Amount", "Rate", "Qty", "box",
                    "Total MRP", "Discount", "TOTAL", "You saved", "Payment:", "Received:",
                    "Change:", "Balance due (credit):", "Paid by points", "Points", "Balance", "Customer:",
                    "WHOLESALE (B2B) BILL", "Taxable value", "Thank you! Visit again!", "");
        }
    }

    private static String payModeName(String mode, boolean tamil) {
        String m = nz(mode).toUpperCase();
        if (!tamil) return switch (m) { case "CASH" -> "Cash"; case "CARD" -> "Card"; case "SPLIT" -> "Split"; case "" -> "-"; default -> m; };
        return switch (m) { case "CASH" -> "ரொக்கம்"; case "CARD" -> "கார்டு"; case "SPLIT" -> "பகிர்வு"; case "" -> "-"; default -> m; };
    }

    private static final Color SAVING_GREEN = Color.web("#15803D");

    public static VBox buildReceipt(Sale sale, CompanySettings company, double width) {
        return buildReceipt(sale, company, width, com.cooldrinks.erp.i18n.I18n.isTamil());
    }

    /**
     * Layout (same in English and Tamil):
     *   SHOP NAME / City | Phone / Bill No + Date / Item - Amount /
     *   each item: name (bold) + amount, then "MRP | Rate | Qty" /
     *   Total MRP, Discount, big TOTAL, "You saved" / payment, received, change / thank you.
     */
    public static VBox buildReceipt(Sale sale, CompanySettings company, double width, boolean tamil) {
        boolean narrow = width < 150;
        double base = narrow ? 7.5 : 8.5;
        String family = pickFont();
        Words w = Words.of(tamil);

        VBox box = new VBox(2);
        box.setPrefWidth(width);
        box.setMinWidth(width);
        box.setMaxWidth(width);
        box.setPadding(new Insets(4, 2, 8, 2));
        box.setStyle("-fx-background-color: white;");
        // The bill text is already in the right language, and its sizes are fixed for paper:
        // keep the app's Tamil translation and Text-size features away from it.
        box.getStyleClass().addAll("no-translate", com.cooldrinks.erp.ui.TextSize.SKIP_CLASS);

        // ---- Shop ----
        box.getChildren().add(center(nz(company.getCompanyName()), family, base + 5, true, width));
        String place = joinNonEmpty("  |  ", joinNonEmpty(", ", company.getAddress(), company.getCity()), company.getPhone());
        if (!place.isEmpty()) box.getChildren().add(center(place, family, base, false, width));
        if (!nz(company.getGstin()).isEmpty()) box.getChildren().add(center("GSTIN: " + company.getGstin(), family, base - 1, false, width));
        box.getChildren().add(solid(width));

        // ---- Bill no / date ----
        addPair(box, w.billNo() + " " + nz(sale.getInvoiceNo()),
                w.date() + " " + billDate(sale.getInvoiceDate()), family, base + 0.5, false, width);
        if (sale.isWholesale()) box.getChildren().add(center(w.wholesale(), family, base, true, width));
        box.getChildren().add(solid(width));

        // ---- Items ----
        box.getChildren().add(lr(w.item(), w.amount(), family, base + 0.5, true, width));
        box.getChildren().add(solid(width));
        double totalMrp = 0;
        int count = 0;
        if (sale.getItems() != null) {
            for (SaleItem it : sale.getItems()) {
                if (count++ > 0) box.getChildren().add(thin(width));
                String name = itemName(it, tamil);
                box.getChildren().add(lr(name, money(it.getTotal()), family, base + 0.5, true, width));
                StringBuilder sub = new StringBuilder();
                boolean showMrp = it.getMrp() > it.getRate() + 0.005;
                if (showMrp) sub.append("MRP ").append(money(it.getMrp())).append("  |  ");
                sub.append(w.rate()).append(" ").append(money(it.getRate()));
                sub.append("  |  ").append(w.qty()).append(" ").append(it.getQty());
                if ("BOX".equalsIgnoreCase(it.getUnit())) sub.append(" ").append(w.box());
                box.getChildren().add(left(sub.toString(), family, base - 0.5, false, width));
                double lineMrp = (it.getMrp() > 0 ? Math.max(it.getMrp(), it.getRate()) : it.getRate()) * it.getQty();
                totalMrp += lineMrp;
            }
        }
        box.getChildren().add(solid(width));

        // ---- Totals ----
        double total = sale.getGrandTotal();
        double saved = Math.round((totalMrp - total) * 100.0) / 100.0;
        if (saved > 0.005) {
            box.getChildren().add(lr(w.totalMrp(), money(totalMrp), family, base + 0.5, false, width));
            Node disc = lr(w.discount(), money(saved), family, base + 0.5, false, width);
            ((Label) ((HBox) disc).getChildren().get(2)).setTextFill(SAVING_GREEN);
            ((Label) ((HBox) disc).getChildren().get(2)).setStyle(fontCss(family, base + 0.5, true));
            box.getChildren().add(disc);
            box.getChildren().add(solid(width));
        }
        box.getChildren().add(lr(w.total(), money(total), family, base + 6, true, width));
        if (saved > 0.005) {
            Label s = (Label) center(w.saved() + " " + money(saved), family, base + 2, true, width);
            s.setTextFill(SAVING_GREEN);
            box.getChildren().add(s);
        }
        box.getChildren().add(solid(width));

        // ---- Payment ----
        if (sale.getPointsValue() > 0.005) {
            box.getChildren().add(lr(w.paidByPoints() + " (" + sale.getPointsRedeemed() + ")", "-" + money(sale.getPointsValue()), family, base, false, width));
        }
        double moneyPaid = Math.max(0, sale.getPaidAmount() - sale.getPointsValue());
        double received = sale.getCashReceived() > 0 ? sale.getCashReceived() : moneyPaid;
        // As in the shop's sample bill: label with the amount right after it, on the left.
        box.getChildren().add(left(w.payment() + " " + payModeName(sale.getPaymentType(), tamil), family, base - 0.5, false, width));
        box.getChildren().add(left(w.received() + "  " + money(received), family, base - 0.5, false, width));
        double change = Math.round((received - moneyPaid) * 100.0) / 100.0;
        if (change > 0.005) box.getChildren().add(left(w.change() + " " + money(change), family, base - 0.5, false, width));
        if (sale.getBalanceAmount() > 0.005) {
            box.getChildren().add(lr(w.due(), money(sale.getBalanceAmount()), family, base, true, width));
        }

        // ---- GST (small): only for a GST-registered shop (GSTIN set in Settings) and a bill with tax ----
        double gst = sale.getCgst() + sale.getSgst() + sale.getIgst();
        if (gst > 0.005 && !nz(company.getGstin()).isEmpty()) {
            box.getChildren().add(thin(width));
            box.getChildren().add(lr(w.taxable(), FormatUtils.formatTwoDecimals(sale.getSubtotal()), family, base - 1.5, false, width));
            box.getChildren().add(lr("CGST + SGST", FormatUtils.formatTwoDecimals(sale.getCgst()) + " + " + FormatUtils.formatTwoDecimals(sale.getSgst()), family, base - 1.5, false, width));
        }

        // ---- Points ----
        if (sale.getPointsEarned() > 0 || sale.getPointsRedeemed() > 0) {
            box.getChildren().add(thin(width));
            int balance = sale.getCustomerId() > 0 ? LoyaltyService.getBalance(sale.getCustomerId()) : sale.getPointsBalance();
            box.getChildren().add(center("⭐ " + w.points() + ": +" + sale.getPointsEarned() + "   |   " + w.balance() + ": " + balance, family, base, true, width));
        }

        box.getChildren().add(solid(width));
        box.getChildren().add(center(w.thanks(), family, base + 1.5, true, width));
        return box;
    }

    /** Left and right text on one line when they fit; otherwise the right text goes on the next line. */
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

    /** English name on an English bill, Tamil name on a Tamil bill (falls back to English). */
    private static String itemName(SaleItem it, boolean tamil) {
        String name = nz(it.getProductName());
        String ta = nz(it.getProductNameTamil());
        int slash = name.indexOf(" / ");
        if (slash > 0) {
            if (ta.isEmpty()) ta = name.substring(slash + 3);
            name = name.substring(0, slash);
        }
        return tamil && !ta.isEmpty() ? ta : name;
    }

    private static String customerName(Sale sale) {
        String line = customerLine(sale);
        return line.startsWith("Customer: ") ? line.substring("Customer: ".length()) : line;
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

            // Lay the receipt out off-screen so it has a real size before printing.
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
        // Nirmala UI ships with Windows and contains Tamil glyphs.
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
        // Also as inline style, so no app stylesheet can change the bill's font or make bold text normal.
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

    private static Node rule(double width) {
        javafx.scene.shape.Line line = new javafx.scene.shape.Line(0, 0, width - 1, 0);
        line.setStroke(Color.BLACK);
        line.setStrokeWidth(0.8);
        line.getStrokeDashArray().addAll(3.0, 2.0);
        StackPane holder = new StackPane(line);
        holder.setPadding(new Insets(3, 0, 3, 0));
        holder.setAlignment(Pos.CENTER_LEFT);
        return holder;
    }

    private static String customerLine(Sale sale) {
        if (sale.getCustomerId() > 0) {
            Optional<Customer> c = new CustomerRepository().findById(sale.getCustomerId());
            if (c.isPresent() && !"WALK-IN".equalsIgnoreCase(c.get().getCode())) {
                return "Customer: " + c.get().getName() + (c.get().getMobile() != null ? " (" + c.get().getMobile() + ")" : "");
            }
            return "";
        }
        String n = nz(sale.getCustomerName());
        return n.isEmpty() || n.startsWith("Walk-in") ? "" : "Customer: " + n;
    }

    private static String timeOf(Sale sale) {
        String created = sale.getCreatedAt();
        try {
            if (created != null && created.length() >= 16) {
                // SQLite CURRENT_TIMESTAMP is UTC: show local time
                LocalDateTime utc = LocalDateTime.parse(created.substring(0, 19).replace(' ', 'T'));
                LocalDateTime local = utc.atZone(java.time.ZoneOffset.UTC).withZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalDateTime();
                return local.format(DateTimeFormatter.ofPattern("hh:mm a"));
            }
        } catch (Exception ignored) {}
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("hh:mm a"));
    }

    private static SaleItem sampleItem(String name, String tamil, int qty, String unit, double rate, double gst) {
        SaleItem it = new SaleItem();
        it.setProductName(name);
        it.setProductNameTamil(tamil);
        it.setQty(qty);
        it.setUnit(unit);
        it.setRate(rate);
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
