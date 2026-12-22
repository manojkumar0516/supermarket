package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Expense;
import com.cooldrinks.erp.repository.AccountsRepository;
import com.cooldrinks.erp.repository.ElectricityRepository;
import com.cooldrinks.erp.repository.ElectricityRepository.*;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.utils.AlertUtils;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * Simple, modern Tamil Nadu (TNEB) Electricity Tracker:
 * - Only 2 daily readings: Morning (Start/End) & Night (Start/End)
 * - Automatic Tamil Nadu unit range-to-range slab calculation
 * - Monthly EB bills generated automatically from daily readings
 */
public class ElectricityView {
    private final ElectricityRepository repo = new ElectricityRepository();
    private final AccountsRepository accounts = new AccountsRepository();

    private ComboBox<String> cmbTariffType;
    private Label lblKpiTodayUnits;
    private Label lblKpiMonthUnits;
    private Label lblKpiMonthBill;
    private Label lblKpiLatestClosing;

    private TableView<DailyReading> tableDaily;
    private TableView<MonthlyBill> tableMonthly;

    // Daily (Morning & Night) fields
    private DatePicker dpDate;
    private TextField txtMornStart;
    private TextField txtMornEnd;
    private Label lblMornUnits;
    private TextField txtNightStart;
    private TextField txtNightEnd;
    private Label lblNightUnits;
    private Label lblDailyTotalUnits;
    private Label lblDailyEstCost;
    private TextField txtNotes;

    // Live TNEB Monthly Slab Breakdown Banner
    private Label lblSlabSummary;

    public Node getView() {
        VBox root = new VBox(14);
        root.setPadding(new Insets(14));
        root.setStyle("-fx-background-color: #F8FAFC;");

        // 1. Modern Header Bar with TN TNEB Tariff Selector + Custom Slab Editor
        HBox topBar = new HBox(12);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setStyle("-fx-background-color: #FFFFFF; -fx-padding: 12px 16px; -fx-background-radius: 10px; -fx-border-color: #E2E8F0; -fx-border-radius: 10px;");

        Label lblHeader = new Label("Electricity Meter & Tamil Nadu TNEB Bill Calculator");
        lblHeader.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        cmbTariffType = new ComboBox<>();
        cmbTariffType.getItems().addAll("Shop / Commercial (TN TNEB LT-V)", "Home / Domestic (TN TNEB LT-IA)");
        cmbTariffType.getSelectionModel().select(0);
        cmbTariffType.setPrefWidth(250);
        cmbTariffType.setOnAction(e -> loadDataAsync());

        Button btnEditSlabs = new Button("Edit Unit Range Rates");
        btnEditSlabs.getStyleClass().add("btn-subtle");
        btnEditSlabs.setOnAction(e -> openSlabEditorDialog(root.getScene() != null ? root.getScene().getWindow() : null));

        topBar.getChildren().addAll(lblHeader, sp, new Label("Tariff:"), cmbTariffType, btnEditSlabs);

        // 2. Four Big Modern KPI Cards
        HBox kpiRow = new HBox(12);
        lblKpiTodayUnits = new Label("0.0 kWh");
        lblKpiTodayUnits.setStyle("-fx-font-size: 20px; -fx-font-weight: 800; -fx-text-fill: #1D4ED8;");
        lblKpiMonthUnits = new Label("0.0 kWh");
        lblKpiMonthUnits.setStyle("-fx-font-size: 20px; -fx-font-weight: 800; -fx-text-fill: #059669;");
        lblKpiMonthBill = new Label("₹ 0.00");
        lblKpiMonthBill.setStyle("-fx-font-size: 20px; -fx-font-weight: 800; -fx-text-fill: #DC2626;");
        lblKpiLatestClosing = new Label("0.0");
        lblKpiLatestClosing.setStyle("-fx-font-size: 20px; -fx-font-weight: 800; -fx-text-fill: #7C3AED;");

        VBox k1 = kpiCard("TODAY (MORNING + NIGHT)", lblKpiTodayUnits, "#EFF6FF", "#93C5FD");
        VBox k2 = kpiCard("THIS MONTH TOTAL UNITS", lblKpiMonthUnits, "#ECFDF5", "#6EE7B7");
        VBox k3 = kpiCard("AUTO MONTHLY EB BILL (TNEB SLABS)", lblKpiMonthBill, "#FEF2F2", "#FCA5A5");
        VBox k4 = kpiCard("LATEST METER READING", lblKpiLatestClosing, "#F5F3FF", "#C4B5FD");
        HBox.setHgrow(k1, Priority.ALWAYS);
        HBox.setHgrow(k2, Priority.ALWAYS);
        HBox.setHgrow(k3, Priority.ALWAYS);
        HBox.setHgrow(k4, Priority.ALWAYS);
        kpiRow.getChildren().addAll(k1, k2, k3, k4);

        // 3. Clean Tabs: Daily Morning & Night Entry | Auto-Generated Monthly Bills
        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        tabs.getTabs().addAll(
                new Tab("Daily Entry (Morning & Night)", buildDailyTab()),
                new Tab("Monthly EB Bills (Auto-Calculated)", buildMonthlyTab())
        );

        root.getChildren().addAll(topBar, kpiRow, tabs);
        loadDataAsync();
        return root;
    }

    private String currentTariffKey() {
        return cmbTariffType != null && cmbTariffType.getSelectionModel().getSelectedIndex() == 1 ? "DOMESTIC" : "COMMERCIAL";
    }

    private Node buildDailyTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12));

        // Top date + notes bar
        HBox dateBar = new HBox(12);
        dateBar.setAlignment(Pos.CENTER_LEFT);
        dateBar.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #E2E8F0; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-padding: 12px 16px;");

        dpDate = new DatePicker(LocalDate.now());
        dpDate.setPrefWidth(145);

        Button btnPrevClose = new Button("Fill From Prev Night");
        btnPrevClose.getStyleClass().add("btn-subtle");
        btnPrevClose.setOnAction(e -> {
            double latest = repo.getLatestClosingReading();
            if (latest > 0) txtMornStart.setText(fmtNum(latest));
        });

        txtNotes = new TextField();
        txtNotes.setPromptText("Optional note (e.g. Sunday / AC full day)");
        HBox.setHgrow(txtNotes, Priority.ALWAYS);

        lblDailyTotalUnits = new Label("0.0 kWh");
        lblDailyTotalUnits.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: #059669;");
        lblDailyEstCost = new Label("₹ 0.00");
        lblDailyEstCost.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: #DC2626;");

        Button btnSaveDaily = new Button("Save Today's Reading");
        btnSaveDaily.getStyleClass().add("btn-primary");
        btnSaveDaily.setStyle("-fx-padding: 9px 18px; -fx-font-weight: 800;");

        Button btnClearDaily = new Button("Clear");
        btnClearDaily.getStyleClass().add("btn-subtle");

        dateBar.getChildren().addAll(
                new Label("Date:"), dpDate, btnPrevClose, txtNotes,
                new Label("Total:"), lblDailyTotalUnits,
                new Label("| TNEB Est:"), lblDailyEstCost,
                btnSaveDaily, btnClearDaily
        );

        // Two big common-man friendly cards: 1. Morning | 2. Night
        HBox twoCards = new HBox(14);

        VBox mornCard = new VBox(10);
        mornCard.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #BAE6FD; -fx-border-width: 1.5px; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-padding: 14px;");
        HBox.setHgrow(mornCard, Priority.ALWAYS);
        Label lblMornTitle = new Label("1. MORNING READING (காலை மீட்டர்)");
        lblMornTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: 800; -fx-text-fill: #0369A1;");
        txtMornStart = new TextField("0"); txtMornStart.setPromptText("Start kWh");
        txtMornEnd = new TextField("0");   txtMornEnd.setPromptText("End kWh");
        lblMornUnits = new Label("Morning Units: 0.0 kWh");
        lblMornUnits.setStyle("-fx-font-size: 14px; -fx-font-weight: 800; -fx-text-fill: #0284C7;");
        HBox mornInputs = new HBox(10, new Label("Start:"), txtMornStart, new Label("End:"), txtMornEnd);
        mornInputs.setAlignment(Pos.CENTER_LEFT);
        mornCard.getChildren().addAll(lblMornTitle, mornInputs, lblMornUnits);

        VBox nightCard = new VBox(10);
        nightCard.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #DDD6FE; -fx-border-width: 1.5px; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-padding: 14px;");
        HBox.setHgrow(nightCard, Priority.ALWAYS);
        Label lblNightTitle = new Label("2. NIGHT READING (இரவு மீட்டர்)");
        lblNightTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: 800; -fx-text-fill: #6D28D9;");
        txtNightStart = new TextField("0"); txtNightStart.setPromptText("Start kWh");
        txtNightEnd = new TextField("0");   txtNightEnd.setPromptText("End kWh");
        lblNightUnits = new Label("Night Units: 0.0 kWh");
        lblNightUnits.setStyle("-fx-font-size: 14px; -fx-font-weight: 800; -fx-text-fill: #7C3AED;");
        HBox nightInputs = new HBox(10, new Label("Start:"), txtNightStart, new Label("End:"), txtNightEnd);
        nightInputs.setAlignment(Pos.CENTER_LEFT);
        nightCard.getChildren().addAll(lblNightTitle, nightInputs, lblNightUnits);

        twoCards.getChildren().addAll(mornCard, nightCard);

        Runnable recomputeLive = () -> {
            double ms = parseNum(txtMornStart.getText());
            double me = parseNum(txtMornEnd.getText());
            double ns = parseNum(txtNightStart.getText());
            double ne = parseNum(txtNightEnd.getText());
            double mu = me > ms ? (me - ms) : 0.0;
            double nu = ne > ns ? (ne - ns) : 0.0;
            double tot = mu + nu;
            lblMornUnits.setText(String.format("Morning Units: %.2f kWh", mu));
            lblNightUnits.setText(String.format("Night Units: %.2f kWh", nu));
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
                AlertUtils.showSuccess("Saved", "Morning & Night readings saved for " + FormatUtils.formatDate(d.toString())
                        + ".\nMonthly EB bill updated automatically!");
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

        tableDaily = new TableView<>();
        tableDaily.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tableDaily.setPlaceholder(new Label("Enter today's Morning & Night readings above and click Save."));
        VBox.setVgrow(tableDaily, Priority.ALWAYS);

        tableDaily.getColumns().addAll(List.of(
                strCol("Date", 95, r -> FormatUtils.formatDate(r.getReadingDate())),
                strCol("Morning Start", 95, r -> fmtNum(r.getMorningStart())),
                strCol("Morning End", 95, r -> fmtNum(r.getMorningEnd())),
                strCol("Morning Units", 95, r -> fmtNum(r.getMorningUnits()) + " kWh"),
                strCol("Night Start", 95, r -> fmtNum(r.getEveningStart())),
                strCol("Night End", 95, r -> fmtNum(r.getEveningEnd())),
                strCol("Night Units", 95, r -> fmtNum(r.getEveningUnits()) + " kWh"),
                strCol("Total Units", 95, r -> fmtNum(r.getTotalUnits()) + " kWh"),
                strCol("Est. Cost", 90, r -> FormatUtils.formatCurrency(r.getTotalCost())),
                strCol("Notes", 140, r -> r.getNotes() == null ? "" : r.getNotes())
        ));

        TableColumn<DailyReading, Void> colDel = new TableColumn<>("Delete");
        colDel.setPrefWidth(70);
        colDel.setCellFactory(c -> new TableCell<>() {
            private final Button btn = new Button("Del");
            {
                btn.getStyleClass().add("btn-danger");
                btn.setStyle("-fx-font-size: 11px; -fx-padding: 3px 8px;");
                btn.setOnAction(e -> {
                    DailyReading item = getTableView().getItems().get(getIndex());
                    if (AlertUtils.showConfirmation("Delete", "Delete reading for " + item.getReadingDate() + "?")) {
                        repo.deleteDailyReading(item.getId(), currentTariffKey());
                        loadDataAsync();
                    }
                });
            }
            @Override protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty ? null : btn);
            }
        });
        tableDaily.getColumns().add(colDel);

        tableDaily.getSelectionModel().selectedItemProperty().addListener((o, ov, sel) -> {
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

        box.getChildren().addAll(dateBar, twoCards, tableDaily);
        return box;
    }

    private Node buildMonthlyTab() {
        VBox box = new VBox(12);
        box.setPadding(new Insets(12));

        // Plain-language explanation & live TNEB range-to-range slab card
        VBox infoCard = new VBox(8);
        infoCard.setStyle("-fx-background-color: #EFF6FF; -fx-border-color: #93C5FD; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-padding: 12px 16px;");

        HBox topActions = new HBox(10);
        topActions.setAlignment(Pos.CENTER_LEFT);
        Label lblInfoTitle = new Label("Monthly EB Bills are Generated Automatically from Your Daily Morning & Night Readings (Tamil Nadu TNEB Slabs)");
        lblInfoTitle.setStyle("-fx-font-weight: 800; -fx-text-fill: #1E3A8A; -fx-font-size: 13px;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button btnRecalc = new Button("Recalculate All Months");
        btnRecalc.getStyleClass().add("btn-primary");
        btnRecalc.setOnAction(e -> loadDataAsync());
        topActions.getChildren().addAll(lblInfoTitle, sp, btnRecalc);

        lblSlabSummary = new Label("Click any month below to see the exact unit range calculation (0-100, 101-500, 501+).");
        lblSlabSummary.setWrapText(true);
        lblSlabSummary.setStyle("-fx-font-size: 12.5px; -fx-font-weight: 700; -fx-text-fill: #0F172A;");
        infoCard.getChildren().addAll(topActions, lblSlabSummary);

        tableMonthly = new TableView<>();
        tableMonthly.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tableMonthly.setPlaceholder(new Label("Add at least one Morning/Night daily reading to auto-generate Monthly EB Bill."));
        VBox.setVgrow(tableMonthly, Priority.ALWAYS);

        tableMonthly.getColumns().addAll(List.of(
                strCol("Month", 115, MonthlyBill::getBillMonth),
                strCol("Start Date", 90, b -> FormatUtils.formatDate(b.getStartDate())),
                strCol("End Date", 90, b -> FormatUtils.formatDate(b.getEndDate())),
                strCol("Start Meter", 85, b -> fmtNum(b.getStartReading())),
                strCol("End Meter", 85, b -> fmtNum(b.getEndReading())),
                strCol("Total Units", 90, b -> fmtNum(b.getTotalUnits()) + " kWh"),
                strCol("Fixed", 70, b -> FormatUtils.formatCurrency(b.getFixedCharge())),
                strCol("Total EB Bill", 100, b -> FormatUtils.formatCurrency(b.getTotalAmount())),
                strCol("Status", 75, b -> b.getStatus() == null ? "UNPAID" : b.getStatus()),
                strCol("TNEB Range Breakdown", 260, b -> b.getSlabBreakdown() == null ? "" : b.getSlabBreakdown())
        ));

        TableColumn<MonthlyBill, Void> colAct = new TableColumn<>("Pay / Expense");
        colAct.setPrefWidth(130);
        colAct.setCellFactory(c -> new TableCell<>() {
            private final Button btnPay = new Button("Mark Paid");
            private final Button btnDel = new Button("Del");
            private final HBox boxBtns = new HBox(6, btnPay, btnDel);
            {
                btnPay.getStyleClass().add("btn-success");
                btnPay.setStyle("-fx-font-size: 11px; -fx-padding: 3px 8px;");
                btnDel.getStyleClass().add("btn-danger");
                btnDel.setStyle("-fx-font-size: 11px; -fx-padding: 3px 8px;");
                btnPay.setOnAction(e -> {
                    MonthlyBill b = getTableView().getItems().get(getIndex());
                    if ("PAID".equalsIgnoreCase(b.getStatus())) return;
                    if (AlertUtils.showConfirmation("Mark EB Bill Paid",
                            "Mark " + b.getBillMonth() + " EB Bill (" + FormatUtils.formatCurrency(b.getTotalAmount()) + ") as PAID and record in Shop Expenses?")) {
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
                        loadDataAsync();
                    }
                });
                btnDel.setOnAction(e -> {
                    MonthlyBill b = getTableView().getItems().get(getIndex());
                    if (AlertUtils.showConfirmation("Delete", "Remove monthly bill record for " + b.getBillMonth() + "?")) {
                        repo.deleteMonthlyBill(b.getId());
                        loadDataAsync();
                    }
                });
            }
            @Override protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                if (empty) { setGraphic(null); return; }
                MonthlyBill b = getTableView().getItems().get(getIndex());
                btnPay.setDisable("PAID".equalsIgnoreCase(b.getStatus()));
                btnPay.setText("PAID".equalsIgnoreCase(b.getStatus()) ? "Paid" : "Mark Paid");
                setGraphic(boxBtns);
            }
        });
        tableMonthly.getColumns().add(colAct);

        tableMonthly.getSelectionModel().selectedItemProperty().addListener((o, ov, sel) -> {
            if (sel != null) {
                lblSlabSummary.setText(sel.getBillMonth() + " (" + fmtNum(sel.getTotalUnits()) + " Units): "
                        + (sel.getSlabBreakdown() != null && !sel.getSlabBreakdown().isBlank() ? sel.getSlabBreakdown() : "No breakdown")
                        + "  =>  Total = " + FormatUtils.formatCurrency(sel.getTotalAmount()));
            }
        });

        box.getChildren().addAll(infoCard, tableMonthly);
        return box;
    }

    private void openSlabEditorDialog(javafx.stage.Window owner) {
        String type = currentTariffKey();
        List<TariffSlab> slabs = repo.getSlabs(type);

        Stage st = new Stage();
        st.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) st.initOwner(owner);
        st.setTitle("Edit Tamil Nadu TNEB Unit Range Rates (" + type + ")");

        VBox box = new VBox(10);
        box.setPadding(new Insets(16));
        Label lblDesc = new Label("Customize unit ranges and ₹ per unit rate for " + type + ". Use -1 in 'To Unit' for unlimited.");
        lblDesc.setWrapText(true);

        GridPane gp = new GridPane();
        gp.setHgap(10); gp.setVgap(8);
        gp.add(new Label("From Unit"), 0, 0);
        gp.add(new Label("To Unit (-1 = Above)"), 1, 0);
        gp.add(new Label("Rate (Rs/Unit)"), 2, 0);
        gp.add(new Label("Fixed Charge (Rs)"), 3, 0);

        List<TextField[]> rows = new java.util.ArrayList<>();
        for (int i = 0; i < slabs.size(); i++) {
            TariffSlab s = slabs.get(i);
            TextField f1 = new TextField(fmtNum(s.getFromUnit())); f1.setPrefWidth(85);
            TextField f2 = new TextField(fmtNum(s.getToUnit()));   f2.setPrefWidth(100);
            TextField f3 = new TextField(String.format(Locale.ENGLISH, "%.2f", s.getRatePerUnit())); f3.setPrefWidth(90);
            TextField f4 = new TextField(String.format(Locale.ENGLISH, "%.2f", s.getFixedCharge())); f4.setPrefWidth(90);
            gp.add(f1, 0, i + 1); gp.add(f2, 1, i + 1); gp.add(f3, 2, i + 1); gp.add(f4, 3, i + 1);
            rows.add(new TextField[]{f1, f2, f3, f4});
        }

        Button btnSave = new Button("Save TNEB Slabs");
        btnSave.getStyleClass().add("btn-primary");
        btnSave.setOnAction(e -> {
            List<TariffSlab> updated = new java.util.ArrayList<>();
            for (TextField[] r : rows) {
                updated.add(new TariffSlab(0, type, parseNum(r[0].getText()), parseNum(r[1].getText()), parseNum(r[2].getText()), parseNum(r[3].getText())));
            }
            if (repo.saveSlabs(type, updated)) {
                st.close();
                loadDataAsync();
                AlertUtils.showSuccess("Saved", "Updated Tamil Nadu TNEB unit ranges and recalculated monthly bills.");
            }
        });

        box.getChildren().addAll(lblDesc, gp, btnSave);
        st.setScene(new Scene(box));
        st.showAndWait();
    }

    private void loadDataAsync() {
        String tariff = currentTariffKey();
        CompletableFuture.runAsync(() -> {
            repo.autoSyncMonthlyBills(tariff);
            List<DailyReading> dailyList = repo.findAllDailyReadings();
            List<MonthlyBill> billList = repo.findAllMonthlyBills();
            double latestClose = repo.getLatestClosingReading();

            String todayStr = LocalDate.now().toString();
            String monthKey = todayStr.substring(0, 7);
            double todayUnits = 0;
            double monthUnits = 0;
            for (DailyReading r : dailyList) {
                if (todayStr.equals(r.getReadingDate())) todayUnits += r.getTotalUnits();
                if (r.getReadingDate() != null && r.getReadingDate().startsWith(monthKey)) monthUnits += r.getTotalUnits();
            }
            SlabCalculation monthCalc = repo.calculateTnebBill(monthUnits, tariff);

            double fToday = todayUnits;
            double fMonth = monthUnits;
            Platform.runLater(() -> {
                if (tableDaily != null) tableDaily.getItems().setAll(dailyList);
                if (tableMonthly != null) tableMonthly.getItems().setAll(billList);
                lblKpiTodayUnits.setText(String.format("%.1f kWh", fToday));
                lblKpiMonthUnits.setText(String.format("%.1f kWh", fMonth));
                lblKpiMonthBill.setText(FormatUtils.formatCurrency(monthCalc.totalBill()));
                lblKpiLatestClosing.setText(fmtNum(latestClose) + " kWh");
                if (lblSlabSummary != null && fMonth > 0) {
                    lblSlabSummary.setText("This Month (" + fmtNum(fMonth) + " Units): " + monthCalc.breakdownText()
                            + "  =>  Total = " + FormatUtils.formatCurrency(monthCalc.totalBill()));
                }
                if (txtMornStart != null && "0".equals(txtMornStart.getText().trim()) && latestClose > 0) {
                    txtMornStart.setText(fmtNum(latestClose));
                }
            });
        });
    }

    private static VBox kpiCard(String title, Label val, String bg, String border) {
        VBox b = new VBox(4);
        b.setPadding(new Insets(10, 14, 10, 14));
        b.setStyle(String.format("-fx-background-color: %s; -fx-border-color: %s; -fx-border-radius: 10px; -fx-background-radius: 10px;", bg, border));
        Label t = new Label(title);
        t.setStyle("-fx-font-size: 10.5px; -fx-font-weight: 800; -fx-text-fill: #334155;");
        b.getChildren().addAll(t, val);
        return b;
    }

    private static <T> TableColumn<T, String> strCol(String title, double width, java.util.function.Function<T, String> fn) {
        TableColumn<T, String> col = new TableColumn<>(title);
        col.setPrefWidth(width);
        col.setCellValueFactory(c -> new SimpleStringProperty(fn.apply(c.getValue())));
        return col;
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
