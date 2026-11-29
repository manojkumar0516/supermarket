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

    public static VBox buildReceipt(Sale sale, CompanySettings company, double width) {
        boolean narrow = width < 150;
        double base = narrow ? 7.5 : 8.5;
        String family = pickFont();

        VBox box = new VBox(1);
        box.setPrefWidth(width);
        box.setMinWidth(width);
        box.setMaxWidth(width);
        box.setPadding(new Insets(4, 2, 8, 2));
        box.setStyle("-fx-background-color: white;");

        // Header
        box.getChildren().add(center(nz(company.getCompanyName()).toUpperCase(), family, base + 4, true, width));
        String addr = joinNonEmpty(", ", company.getAddress(), company.getCity());
        if (!addr.isEmpty()) box.getChildren().add(center(addr, family, base - 0.5, false, width));
        if (!nz(company.getPhone()).isEmpty()) box.getChildren().add(center("Ph: " + company.getPhone(), family, base - 0.5, false, width));
        if (!nz(company.getGstin()).isEmpty()) box.getChildren().add(center("GSTIN: " + company.getGstin(), family, base - 0.5, false, width));
        box.getChildren().add(rule(width));

        // Bill info
        String when = FormatUtils.formatDate(sale.getInvoiceDate());
        String time = timeOf(sale);
        box.getChildren().add(lr("Bill: " + nz(sale.getInvoiceNo()), when + (time.isEmpty() ? "" : " " + time), family, base, false, width));
        String cust = customerLine(sale);
        if (!cust.isEmpty()) box.getChildren().add(left(cust, family, base, false, width));
        if (sale.getCreatedBy() != null) box.getChildren().add(left("Cashier: " + sale.getCreatedBy(), family, base - 0.5, false, width));
        box.getChildren().add(rule(width));

        // Items
        box.getChildren().add(lr("Item / பொருள்", "Amount", family, base, true, width));
        box.getChildren().add(rule(width));
        int lines = 0;
        int qty = 0;
        if (sale.getItems() != null) {
            for (SaleItem it : sale.getItems()) {
                lines++;
                qty += it.getQty();
                String name = nz(it.getProductName());
                int slash = name.indexOf(" / ");
                String tamil = nz(it.getProductNameTamil());
                if (slash > 0) {
                    if (tamil.isEmpty()) tamil = name.substring(slash + 3);
                    name = name.substring(0, slash);
                }
                box.getChildren().add(left(name, family, base, true, width));
                if (!tamil.isEmpty()) box.getChildren().add(left(tamil, family, base - 0.5, false, width));
                String unit = "BOX".equalsIgnoreCase(it.getUnit()) ? " box" : "";
                box.getChildren().add(lr("  " + it.getQty() + unit + " x " + FormatUtils.formatTwoDecimals(it.getRate()),
                        FormatUtils.formatTwoDecimals(it.getTotal()), family, base, false, width));
            }
        }
        box.getChildren().add(rule(width));
        box.getChildren().add(lr("Items: " + lines + "   Qty: " + qty, "", family, base, false, width));

        // Totals
        box.getChildren().add(lr("TOTAL / மொத்தம்", "Rs. " + FormatUtils.formatTwoDecimals(sale.getGrandTotal()), family, base + 3, true, width));
        if (sale.getPointsValue() > 0.005) {
            box.getChildren().add(lr("Paid by points (" + sale.getPointsRedeemed() + ")", "-" + FormatUtils.formatTwoDecimals(sale.getPointsValue()), family, base, false, width));
        }
        double cashPaid = Math.max(0, sale.getPaidAmount() - sale.getPointsValue());
        box.getChildren().add(lr("Paid (" + nz(sale.getPaymentType()) + ")", FormatUtils.formatTwoDecimals(cashPaid), family, base, false, width));
        if (sale.getBalanceAmount() > 0.005) {
            box.getChildren().add(lr("Balance due / நிலுவை", FormatUtils.formatTwoDecimals(sale.getBalanceAmount()), family, base, true, width));
        }

        double gst = sale.getCgst() + sale.getSgst() + sale.getIgst();
        if (gst > 0.005) {
            box.getChildren().add(rule(width));
            box.getChildren().add(lr("Taxable value", FormatUtils.formatTwoDecimals(sale.getSubtotal()), family, base - 0.5, false, width));
            box.getChildren().add(lr("CGST + SGST", FormatUtils.formatTwoDecimals(sale.getCgst()) + " + " + FormatUtils.formatTwoDecimals(sale.getSgst()), family, base - 0.5, false, width));
        }

        // Loyalty
        if (sale.getPointsEarned() > 0 || sale.getPointsRedeemed() > 0) {
            box.getChildren().add(rule(width));
            int balance = sale.getCustomerId() > 0 ? LoyaltyService.getBalance(sale.getCustomerId()) : sale.getPointsBalance();
            box.getChildren().add(center("⭐ Points earned: " + sale.getPointsEarned() + "  |  Balance: " + balance, family, base, true, width));
        }

        box.getChildren().add(rule(width));
        box.getChildren().add(center("நன்றி! மீண்டும் வருக!", family, base + 1, true, width));
        box.getChildren().add(center("Thank you! Visit again!", family, base - 0.5, false, width));
        return box;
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

    private static Label label(String text, String family, double size, boolean bold) {
        Label l = new Label(text);
        l.setFont(Font.font(family, bold ? FontWeight.BOLD : FontWeight.NORMAL, size));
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
