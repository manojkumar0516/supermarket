package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Expense;
import com.cooldrinks.erp.repository.AccountsRepository;
import com.cooldrinks.erp.repository.ElectricityRepository;
import com.cooldrinks.erp.repository.ElectricityRepository.*;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.*;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Tamil Nadu (TNEB) Electricity Tracker:
 * Morning & Night daily readings, automatic TNEB slab calculation, and monthly EB bills.
 */
public class ElectricityView {
    private final ElectricityRepository repo = new ElectricityRepository();
    private final AccountsRepository accounts = new AccountsRepository();

    private ComboBox<String> cmbTariffType;
    private MetricCard cardTodayUnits;
    private MetricCard cardMonthUnits;
    private MetricCard cardMonthBill;
    private MetricCard cardLatestClosing;

    private DataTable<DailyReading> dtDaily;
    private DataTable<MonthlyBill> dtMonthly;

    private DatePicker dpDate;
    private TextField txtMornStart;
    private TextField txtMornEnd;
    private StatusBadge badgeMornUnits;
    private TextField txtNightStart;
    private TextField txtNightEnd;
    private StatusBadge badgeNightUnits;
    private Label lblDailyTotalUnits;
    private Label lblDailyEstCost;
    private TextField txtNotes;
    private Label lblSlabSummary;

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        cmbTariffType = new ComboBox<>();
        cmbTariffType.getItems().addAll("Shop / Commercial (LT-V)", "Home / Domestic (LT-IA)");
        cmbTariffType.getSelectionModel().select(0);
        cmbTariffType.setPrefWidth(220);
        cmbTariffType.setOnAction(e -> loadDataAsync());

        Button btnEditSlabs = new Button("Edit TNEB Rates");
        btnEditSlabs.setGraphic(IconFactory.createIcon("settings", DesignTokens.TEXT_SECONDARY, 0.68));
        btnEditSlabs.getStyleClass().add("btn-subtle");
        btnEditSlabs.setOnAction(e -> openSlabEditorDialog(root.getScene() != null ? root.getScene().getWindow() : null));

        PageHeader header = new PageHeader(
                "Electricity & TNEB Tracker",
                "Log daily morning & night meter readings with automatic Tamil Nadu slab bill calculation.",
                cmbTariffType, btnEditSlabs
        );

        cardTodayUnits = new MetricCard("Today's Usage", "0.0 kWh", "Morning + Night", DesignTokens.PRIMARY);
        cardMonthUnits = new MetricCard("This Month Units", "0.0 kWh", "Cumulative meter units", DesignTokens.SUCCESS);
        cardMonthBill = new MetricCard("Auto Monthly EB Bill", "₹0.00", "TNEB slab calculation", DesignTokens.DANGER);
        cardLatestClosing = new MetricCard("Latest Meter Reading", "0.0 kWh", "Closing reading", DesignTokens.INFO);

        HBox kpiRow = new HBox(14, cardTodayUnits, cardMonthUnits, cardMonthBill, cardLatestClosing);
        for (Node n : kpiRow.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        tabs.getTabs().addAll(
                new Tab("Daily Entry (Morning & Night)", buildDailyTab()),
                new Tab("Monthly EB Bills", buildMonthlyTab())
        );

        root.getChildren().addAll(header, kpiRow, tabs);
        loadDataAsync();
        return root;
    }

    private String currentTariffKey() {
        return cmbTariffType != null && cmbTariffType.getSelectionModel().getSelectedIndex() == 1 ? "DOMESTIC" : "COMMERCIAL";
    }

    private Node buildDailyTab() {
        VBox box = new VBox(14);
        box.setPadding(new Insets(12, 0, 0, 0));

        dpDate = new DatePicker(LocalDate.now());
        dpDate.setMaxWidth(Double.MAX_VALUE);

        Button btnPrevClose = new Button("Fill Prev Night");
        btnPrevClose.getStyleClass().add("btn-subtle");
        btnPrevClose.setOnAction(e -> {
            double latest = repo.getLatestClosingReading();
            if (latest > 0) txtMornStart.setText(fmtNum(latest));
        });

        txtNotes = new TextField();
        txtNotes.setPromptText("Optional note (e.g. AC full day)");

        lblDailyTotalUnits = new Label("0.0 kWh");
        lblDailyTotalUnits.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.SUCCESS + ";");
        lblDailyEstCost = new Label("₹0.00");
        lblDailyEstCost.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: " + DesignTokens.DANGER + ";");

        Button btnSaveDaily = new Button("Save Reading");
        btnSaveDaily.setGraphic(IconFactory.createIcon("check", "#FFFFFF", 0.72));
        btnSaveDaily.getStyleClass().add("btn-primary");

        Button btnClearDaily = new Button("Clear");
        btnClearDaily.getStyleClass().add("btn-subtle");

        HBox topFormBar = new HBox(10,
                new FormField("Date", true, dpDate),
                new FormField("Notes", false, txtNotes),
                new VBox(2, new Label("Total"), lblDailyTotalUnits),
                new VBox(2, new Label("TNEB Est."), lblDailyEstCost),
                btnPrevClose, btnSaveDaily, btnClearDaily
        );
        topFormBar.setAlignment(Pos.BOTTOM_LEFT);
        HBox.setHgrow(topFormBar.getChildren().get(1), Priority.ALWAYS);
        topFormBar.getStyleClass().add("form-section-box");

        // Morning & Night FormSections
        txtMornStart = new TextField("0");
        txtMornEnd = new TextField("0");
        badgeMornUnits = StatusBadge.of("Morning: 0.0 kWh", StatusBadge.Tone.INFO);
        FormSection secMorn = new FormSection("1. Morning Reading (காலை மீட்டர்)", null, 2);
        secMorn.add(new FormField("Start (kWh)", false, txtMornStart), 0, 0)
               .add(new FormField("End (kWh)", false, txtMornEnd), 1, 0)
               .add(badgeMornUnits, 0, 1);
        HBox.setHgrow(secMorn, Priority.ALWAYS);

        txtNightStart = new TextField("0");
        txtNightEnd = new TextField("0");
        badgeNightUnits = StatusBadge.of("Night: 0.0 kWh", StatusBadge.Tone.INFO);
        FormSection secNight = new FormSection("2. Night Reading (இரவு மீட்டர்)", null, 2);
        secNight.add(new FormField("Start (kWh)", false, txtNightStart), 0, 0)
                .add(new FormField("End (kWh)", false, txtNightEnd), 1, 0)
                .add(badgeNightUnits, 0, 1);
        HBox.setHgrow(secNight, Priority.ALWAYS);

        HBox twoCards = new HBox(14, secMorn, secNight);

        Runnable recomputeLive = () -> {
            double ms = parseNum(txtMornStart.getText());
            double me = parseNum(txtMornEnd.getText());
            double ns = parseNum(txtNightStart.getText());
            double ne = parseNum(txtNightEnd.getText());
            double mu = me > ms ? (me - ms) : 0.0;
            double nu = ne > ns ? (ne - ns) : 0.0;
            double tot = mu + nu;
            badgeMornUnits.setText(String.format("Morning: %.2f kWh", mu));
            badgeNightUnits.setText(String.format("Night: %.2f kWh", nu));
            lblDailyTotalUnits.setText(String.format("%.2f kWh", tot));
            SlabCalculation est = repo.calculateTnebBill(tot, currentTariffKey());
            lblDailyEstCost.setText(FormatUtils.formatCurrency(est.energyCost()));
        };

        txtMornEnd.focusedProperty().addListener((o, was, now) -> {
            if (!now && parseNum(txtMornEnd.getText()) > 0 && parseNum(txtNightStart.getText()) <= 0) {
                txtNightStart.setText(txtMornEnd.getText().trim());
            }
        });
        for (TextField tf : List.of(txtMornStart, txtMornEnd, txtNightStart, txtNightEnd)) {
            tf.textProperty().addListener((o, ov, nv) -> recomputeLive.run());
        }

        btnSaveDaily.setOnAction(e -> {
            LocalDate d = dpDate.getValue() != null ? dpDate.getValue() : LocalDate.now();
            double ms = parseNum(txtMornStart.getText());
            double me = parseNum(txtMornEnd.getText());
            double ns = parseNum(txtNightStart.getText());
            double ne = parseNum(txtNightEnd.getText());
            if (me > 0 && me < ms) {
                AlertUtils.showWarning("Check Reading", "Morning End cannot be less than Morning Start.");
                return;
            }
            if (ne > 0 && ne < ns) {
                AlertUtils.showWarning("Check Reading", "Night End cannot be less than Night Start.");
                return;
            }
            DailyReading r = new DailyReading();
            r.setReadingDate(d.toString());
            r.setMorningStart(ms);
            r.setMorningEnd(me);
            r.setEveningStart(ns);
            r.setEveningEnd(ne);
            r.setNotes(txtNotes.getText() != null ? txtNotes.getText().trim() : "");
            if (repo.saveDailyReading(r, currentTariffKey())) {
                loadDataAsync();
                Notification.success("Readings saved for " + FormatUtils.formatDate(d.toString()) + ".");
            } else {
                AlertUtils.showError("Error", "Could not save reading.");
            }
        });

        btnClearDaily.setOnAction(e -> {
            dpDate.setValue(LocalDate.now());
            double prev = repo.getLatestClosingReading();
            txtMornStart.setText(prev > 0 ? fmtNum(prev) : "0");
            txtMornEnd.setText("0");
            txtNightStart.setText("0");
            txtNightEnd.setText("0");
            txtNotes.clear();
            recomputeLive.run();
        });

        dtDaily = new DataTable<DailyReading>().setEntityName("readings");
        dtDaily.setPaginationEnabled(true);
        VBox.setVgrow(dtDaily, Priority.ALWAYS);

        dtDaily.getTable().getColumns().addAll(List.of(
                DataTable.twoLineColumn("Date & Notes", 200, "electricity",
                        r -> FormatUtils.formatDate(r.getReadingDate()),
                        r -> r.getNotes() != null ? r.getNotes() : "", null),
                DataTable.textColumn("Morning (Start → End)", 150,
                        r -> fmtNum(r.getMorningStart()) + " → " + fmtNum(r.getMorningEnd()) + " (" + fmtNum(r.getMorningUnits()) + " kWh)"),
                DataTable.textColumn("Night (Start → End)", 150,
                        r -> fmtNum(r.getEveningStart()) + " → " + fmtNum(r.getEveningEnd()) + " (" + fmtNum(r.getEveningUnits()) + " kWh)"),
                DataTable.textColumn("Total Units", 95, r -> fmtNum(r.getTotalUnits()) + " kWh"),
                DataTable.currencyColumn("Est. Cost", 95, DailyReading::getTotalCost),
                DataTable.actionsMenuColumn(item -> {
                    MenuItem miDel = new MenuItem("Delete Reading", IconFactory.createIcon("delete", DesignTokens.DANGER, 0.65));
                    miDel.setStyle("-fx-text-fill: " + DesignTokens.DANGER + ";");
                    miDel.setOnAction(e -> {
                        if (AlertUtils.showConfirmation("Delete", "Delete reading for " + item.getReadingDate() + "?")) {
                            repo.deleteDailyReading(item.getId(), currentTariffKey());
                            Notification.success("Deleted reading.");
                            loadDataAsync();
                        }
                    });
                    return List.of(miDel);
                })
        ));

        dtDaily.getTable().getSelectionModel().selectedItemProperty().addListener((o, ov, sel) -> {
            if (sel != null) {
                try { dpDate.setValue(LocalDate.parse(sel.getReadingDate())); } catch (Exception ignored) {}
                txtMornStart.setText(fmtNum(sel.getMorningStart()));
                txtMornEnd.setText(fmtNum(sel.getMorningEnd()));
                txtNightStart.setText(fmtNum(sel.getEveningStart()));
                txtNightEnd.setText(fmtNum(sel.getEveningEnd()));
                txtNotes.setText(sel.getNotes() == null ? "" : sel.getNotes());
                recomputeLive.run();
            }
        });

        VBox tableCard = new VBox(dtDaily);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        box.getChildren().addAll(topFormBar, twoCards, tableCard);
        return box;
    }

    private Node buildMonthlyTab() {
        VBox box = new VBox(14);
        box.setPadding(new Insets(12, 0, 0, 0));

        Button btnRecalc = new Button("Recalculate All Months");
        btnRecalc.getStyleClass().add("btn-primary-outline");
        btnRecalc.setOnAction(e -> loadDataAsync());

        lblSlabSummary = new Label("Select any month row below to inspect exact TNEB unit range slabs.");
        lblSlabSummary.setWrapText(true);
        lblSlabSummary.setStyle("-fx-font-size: 13px; -fx-font-weight: 600; -fx-text-fill: " + DesignTokens.TEXT_PRIMARY + ";");
        HBox.setHgrow(lblSlabSummary, Priority.ALWAYS);

        HBox infoCard = new HBox(12, lblSlabSummary, btnRecalc);
        infoCard.setAlignment(Pos.CENTER_LEFT);
        infoCard.getStyleClass().add("form-section-box");

        dtMonthly = new DataTable<MonthlyBill>().setEntityName("monthly bills");
        dtMonthly.setPaginationEnabled(true);
        VBox.setVgrow(dtMonthly, Priority.ALWAYS);

        dtMonthly.getTable().getColumns().addAll(List.of(
                DataTable.twoLineColumn("Billing Month", 190, "calendar",
                        MonthlyBill::getBillMonth,
                        b -> FormatUtils.formatDate(b.getStartDate()) + " – " + FormatUtils.formatDate(b.getEndDate()), null),
                DataTable.textColumn("Meter Range", 140,
                        b -> fmtNum(b.getStartReading()) + " → " + fmtNum(b.getEndReading())),
                DataTable.textColumn("Total Units", 95, b -> fmtNum(b.getTotalUnits()) + " kWh"),
                DataTable.currencyColumn("Fixed", 85, MonthlyBill::getFixedCharge),
                DataTable.currencyColumn("Total EB Bill", 110, MonthlyBill::getTotalAmount),
                DataTable.badgeColumn("Status", 95,
                        b -> b.getStatus() == null ? "UNPAID" : b.getStatus(),
                        b -> "PAID".equalsIgnoreCase(b.getStatus()) ? StatusBadge.Tone.SUCCESS : StatusBadge.Tone.WARNING),
                DataTable.actionsMenuColumn(b -> {
                    List<MenuItem> items = new ArrayList<>();
                    if (!"PAID".equalsIgnoreCase(b.getStatus())) {
                        MenuItem miPay = new MenuItem("Mark Paid & Record Expense", IconFactory.createIcon("check", DesignTokens.SUCCESS, 0.65));
                        miPay.setOnAction(e -> {
                            if (AlertUtils.showConfirmation("Mark EB Bill Paid",
                                    "Mark " + b.getBillMonth() + " (" + FormatUtils.formatCurrency(b.getTotalAmount()) + ") as PAID and add to Shop Expenses?")) {
                                String today = LocalDate.now().toString();
                                repo.markMonthlyBillPaid(b.getId(), today);
                                if (b.getTotalAmount() > 0) {
                                    accounts.addExpenseCategory("Electricity Bill");
                                    Expense ex = new Expense();
                                    ex.setExpenseNo(AccountsRepository.newVoucherNo("EB"));
                                    ex.setExpenseDate(today);
                                    ex.setCategory("Electricity Bill");
                                    ex.setDescription("TNEB Bill - " + b.getBillMonth() + " (" + fmtNum(b.getTotalUnits()) + " kWh)");
                                    ex.setAmount(b.getTotalAmount());
                                    ex.setPaymentMode("CASH");
                                    ex.setCreatedBy(AuthenticationService.getCurrentUser() != null ? AuthenticationService.getCurrentUser().getUsername() : "ADMIN");
                                    accounts.saveExpense(ex);
                                }
                                Notification.success("Marked " + b.getBillMonth() + " EB bill paid.");
                                loadDataAsync();
                            }
                        });
                        items.add(miPay);
                    }
                    MenuItem miDel = new MenuItem("Delete Monthly Bill", IconFactory.createIcon("delete", DesignTokens.DANGER, 0.65));
                    miDel.setStyle("-fx-text-fill: " + DesignTokens.DANGER + ";");
                    miDel.setOnAction(e -> {
                        if (AlertUtils.showConfirmation("Delete", "Remove monthly bill for " + b.getBillMonth() + "?")) {
                            repo.deleteMonthlyBill(b.getId());
                            loadDataAsync();
                        }
                    });
                    items.add(miDel);
                    return items;
                })
        ));

        dtMonthly.getTable().getSelectionModel().selectedItemProperty().addListener((o, ov, sel) -> {
            if (sel != null) {
                lblSlabSummary.setText(sel.getBillMonth() + " (" + fmtNum(sel.getTotalUnits()) + " Units): "
                        + (sel.getSlabBreakdown() != null && !sel.getSlabBreakdown().isBlank() ? sel.getSlabBreakdown() : "No breakdown")
                        + " => Total = " + FormatUtils.formatCurrency(sel.getTotalAmount()));
            }
        });

        VBox tableCard = new VBox(dtMonthly);
        tableCard.getStyleClass().add("table-card");
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        box.getChildren().addAll(infoCard, tableCard);
        return box;
    }

    private void openSlabEditorDialog(Window owner) {
        String type = currentTariffKey();
        List<TariffSlab> slabs = repo.getSlabs(type);

        AppDialog dialog = new AppDialog(
                owner,
                "TNEB Unit Range Rates (" + type + ")",
                "Customize unit ranges and ₹ per unit rate. Use -1 in 'To Unit' for unlimited.",
                AppDialog.Size.MEDIUM
        );

        GridPane gp = new GridPane();
        gp.setHgap(10);
        gp.setVgap(8);
        gp.add(new Label("From Unit"), 0, 0);
        gp.add(new Label("To Unit (-1 = Above)"), 1, 0);
        gp.add(new Label("Rate (₹/Unit)"), 2, 0);
        gp.add(new Label("Fixed Charge (₹)"), 3, 0);

        List<TextField[]> rows = new ArrayList<>();
        for (int i = 0; i < slabs.size(); i++) {
            TariffSlab s = slabs.get(i);
            TextField f1 = new TextField(fmtNum(s.getFromUnit()));
            TextField f2 = new TextField(fmtNum(s.getToUnit()));
            TextField f3 = new TextField(String.format(Locale.ENGLISH, "%.2f", s.getRatePerUnit()));
            TextField f4 = new TextField(String.format(Locale.ENGLISH, "%.2f", s.getFixedCharge()));
            gp.add(f1, 0, i + 1);
            gp.add(f2, 1, i + 1);
            gp.add(f3, 2, i + 1);
            gp.add(f4, 3, i + 1);
            rows.add(new TextField[]{f1, f2, f3, f4});
        }

        FormSection sec = new FormSection("Slab Configuration", null, 1);
        sec.add(gp, 0, 0);
        dialog.setContent(sec);

        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        dialog.getFooter().addPrimary("Save TNEB Slabs", () -> {
            List<TariffSlab> updated = new ArrayList<>();
            for (TextField[] r : rows) {
                updated.add(new TariffSlab(0, type, parseNum(r[0].getText()), parseNum(r[1].getText()), parseNum(r[2].getText()), parseNum(r[3].getText())));
            }
            if (repo.saveSlabs(type, updated)) {
                dialog.closeForce();
                Notification.success("Saved TNEB slab rates and recalculated bills.");
                loadDataAsync();
            }
        });
        dialog.showAndWait();
    }

    private void loadDataAsync() {
        String tariff = currentTariffKey();
        if (dtDaily != null) dtDaily.setLoading("Loading readings...");
        CompletableFuture.runAsync(() -> {
            repo.autoSyncMonthlyBills(tariff);
            List<DailyReading> dailyList = repo.findAllDailyReadings();
            List<MonthlyBill> billList = repo.findAllMonthlyBills();
            double latestClose = repo.getLatestClosingReading();

            String todayStr = LocalDate.now().toString();
            String monthKey = todayStr.substring(0, 7);
            double todayUnits = 0, monthUnits = 0;
            for (DailyReading r : dailyList) {
                if (todayStr.equals(r.getReadingDate())) todayUnits += r.getTotalUnits();
                if (r.getReadingDate() != null && r.getReadingDate().startsWith(monthKey)) monthUnits += r.getTotalUnits();
            }
            SlabCalculation monthCalc = repo.calculateTnebBill(monthUnits, tariff);

            double fToday = todayUnits, fMonth = monthUnits;
            Platform.runLater(() -> {
                if (dtDaily != null) {
                    dtDaily.setItems(dailyList);
                    if (dailyList.isEmpty()) dtDaily.setEmpty("electricity", "No Readings Yet", "Add morning & night meter readings above.");
                }
                if (dtMonthly != null) {
                    dtMonthly.setItems(billList);
                    if (billList.isEmpty()) dtMonthly.setEmpty("calendar", "No Monthly Bills Yet", "Add daily readings to calculate monthly TNEB bills.");
                }
                cardTodayUnits.setValue(String.format("%.1f kWh", fToday));
                cardMonthUnits.setValue(String.format("%.1f kWh", fMonth));
                cardMonthBill.setValue(FormatUtils.formatCurrency(monthCalc.totalBill()));
                cardLatestClosing.setValue(fmtNum(latestClose) + " kWh");
                if (lblSlabSummary != null && fMonth > 0) {
                    lblSlabSummary.setText("This Month (" + fmtNum(fMonth) + " Units): " + monthCalc.breakdownText()
                            + " => Total = " + FormatUtils.formatCurrency(monthCalc.totalBill()));
                }
                if (txtMornStart != null && "0".equals(txtMornStart.getText().trim()) && latestClose > 0) {
                    txtMornStart.setText(fmtNum(latestClose));
                }
            });
        });
    }

    private static double parseNum(String s) {
        if (s == null || s.isBlank()) return 0.0;
        try { return Double.parseDouble(s.trim().replace(",", "")); } catch (Exception e) { return 0.0; }
    }

    private static String fmtNum(double d) {
        if (Math.abs(d - Math.rint(d)) < 0.005) return String.format(Locale.ENGLISH, "%.0f", d);
        return String.format(Locale.ENGLISH, "%.2f", d);
    }
}
