package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.io.File;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Reusable Enterprise Data Table with virtualization, in-memory FilteredList/SortedList,
 * numbered pagination footer, two-line icon/thumbnail cells, pill badges, and three-dot row menus.
 */
public class DataTable<T> extends VBox {
    private static final java.util.Map<String, Image> THUMB_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    private final TableView<T> table = new TableView<>();
    private final ObservableList<T> masterData = FXCollections.observableArrayList();
    private final FilteredList<T> filteredData = new FilteredList<>(masterData, t -> true);
    private final SortedList<T> sortedData = new SortedList<>(filteredData);
    private final ObservableList<T> pageData = FXCollections.observableArrayList();

    private final HBox paginationBar = new HBox(8);
    private final Label lblRange = new Label("Showing 0 of 0");
    private final HBox pageButtonsBox = new HBox(4);
    private final ComboBox<Integer> comboPageSize = new ComboBox<>(FXCollections.observableArrayList(25, 50, 100));
    private final Button btnPrev = new Button();
    private final Button btnNext = new Button();

    private int currentPage = 0;
    private int pageSize = 25;
    private boolean paginationEnabled = true;
    private String entityName = "records";

    public DataTable() {
        setSpacing(0);
        VBox.setVgrow(table, Priority.ALWAYS);
        table.getStyleClass().add("enterprise-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        Runnable syncRowHeight = () -> {
            var level = com.cooldrinks.erp.ui.TextSize.get();
            double rowH = level == com.cooldrinks.erp.ui.TextSize.Level.EXTRA ? 66
                    : (level == com.cooldrinks.erp.ui.TextSize.Level.LARGE ? 60 : 54);
            table.setFixedCellSize(rowH);
        };
        syncRowHeight.run();
        com.cooldrinks.erp.ui.TextSize.addListener(syncRowHeight);
        table.setItems(pageData);
        sortedData.comparatorProperty().bind(table.comparatorProperty());

        sortedData.addListener((ListChangeListener<T>) c -> refreshPage());

        paginationBar.getStyleClass().add("table-pagination-bar");
        paginationBar.setAlignment(Pos.CENTER_LEFT);
        lblRange.getStyleClass().add("text-caption");
        lblRange.setStyle("-fx-font-size: 13px; -fx-text-fill: " + DesignTokens.TEXT_SECONDARY + ";");

        comboPageSize.setValue(pageSize);
        comboPageSize.setPrefWidth(74);
        comboPageSize.setStyle("-fx-min-height: 30px; -fx-pref-height: 30px; -fx-font-size: 12px;");
        comboPageSize.setOnAction(e -> {
            if (comboPageSize.getValue() != null) {
                pageSize = comboPageSize.getValue();
                currentPage = 0;
                refreshPage();
            }
        });

        btnPrev.setGraphic(IconFactory.createIcon("chevron_left", DesignTokens.TEXT_SECONDARY, 0.65));
        btnPrev.getStyleClass().add("page-nav-btn");
        btnPrev.setOnAction(e -> {
            if (currentPage > 0) {
                currentPage--;
                refreshPage();
            }
        });

        btnNext.setGraphic(IconFactory.createIcon("chevron_right", DesignTokens.TEXT_SECONDARY, 0.65));
        btnNext.getStyleClass().add("page-nav-btn");
        btnNext.setOnAction(e -> {
            int maxPage = Math.max(0, (sortedData.size() - 1) / pageSize);
            if (currentPage < maxPage) {
                currentPage++;
                refreshPage();
            }
        });

        pageButtonsBox.setAlignment(Pos.CENTER_RIGHT);

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        paginationBar.getChildren().addAll(lblRange, sp, comboPageSize, btnPrev, pageButtonsBox, btnNext);
        getChildren().addAll(table, paginationBar);
        setLoading("Loading records...");
    }

    public DataTable<T> setEntityName(String entityName) {
        if (entityName != null && !entityName.isBlank()) {
            this.entityName = entityName.trim();
            refreshPage();
        }
        return this;
    }

    public TableView<T> getTable() { return table; }

    public DataTable<T> setPaginationEnabled(boolean enabled) {
        this.paginationEnabled = enabled;
        paginationBar.setVisible(enabled);
        paginationBar.setManaged(enabled);
        refreshPage();
        return this;
    }

    public void setItems(List<T> items) {
        masterData.setAll(items != null ? items : List.of());
        currentPage = 0;
        refreshPage();
    }

    public void setPredicate(Predicate<T> predicate) {
        filteredData.setPredicate(predicate != null ? predicate : t -> true);
        currentPage = 0;
        refreshPage();
    }

    public int getTotalCount() { return masterData.size(); }
    public int getFilteredCount() { return sortedData.size(); }

    public void setLoading(String msg) {
        table.setPlaceholder(new LoadingState(msg));
    }

    public void setEmpty(String icon, String title, String msg) {
        table.setPlaceholder(new EmptyState(icon, title, msg));
    }

    public void setError(String title, String msg, Runnable retry) {
        table.setPlaceholder(new ErrorState(title, msg, retry));
    }

    public ContextMenu buildColumnVisibilityMenu() {
        ContextMenu menu = new ContextMenu();
        for (TableColumn<T, ?> col : table.getColumns()) {
            String title = col.getText();
            if (title == null || title.isBlank()) continue;
            CheckMenuItem item = new CheckMenuItem(title);
            item.setSelected(col.isVisible());
            item.selectedProperty().addListener((o, ov, nv) -> col.setVisible(nv));
            menu.getItems().add(item);
        }
        return menu;
    }

    private void refreshPage() {
        int total = sortedData.size();
        if (!paginationEnabled) {
            pageData.setAll(sortedData);
            lblRange.setText(total + " " + entityName);
            return;
        }

        int totalPages = Math.max(1, (int) Math.ceil((double) total / pageSize));
        if (currentPage >= totalPages) currentPage = totalPages - 1;
        if (currentPage < 0) currentPage = 0;

        int from = total == 0 ? 0 : currentPage * pageSize;
        int to = Math.min(total, from + pageSize);
        pageData.setAll(sortedData.subList(from, to));

        lblRange.setText(total == 0
                ? "0 " + entityName
                : String.format("Showing %d–%d of %d %s", from + 1, to, total, entityName));
        btnPrev.setDisable(currentPage <= 0);
        btnNext.setDisable(currentPage >= totalPages - 1);

        pageButtonsBox.getChildren().clear();
        int startPage = Math.max(0, currentPage - 2);
        int endPage = Math.min(totalPages - 1, startPage + 4);
        if (endPage - startPage < 4) {
            startPage = Math.max(0, endPage - 4);
        }
        for (int p = startPage; p <= endPage; p++) {
            final int pageIdx = p;
            Button pg = new Button(String.valueOf(p + 1));
            pg.getStyleClass().add("page-nav-btn");
            if (p == currentPage) {
                pg.getStyleClass().add("page-nav-btn-active");
            }
            pg.setOnAction(e -> {
                currentPage = pageIdx;
                refreshPage();
            });
            pageButtonsBox.getChildren().add(pg);
        }
    }

    // --- Shared Enterprise Column Builders ---

    public static <T> TableColumn<T, String> textColumn(String title, double minWidth, Function<T, String> getter) {
        TableColumn<T, String> col = new TableColumn<>(title);
        col.setMinWidth(minWidth);
        col.setCellValueFactory(c -> new SimpleStringProperty(getter.apply(c.getValue())));
        return col;
    }

    /**
     * Clean 2-line icon/thumbnail + bold title + muted subtitle cell (matching enterprise mockup).
     */
    public static <T> TableColumn<T, String> twoLineColumn(
            String title,
            double minWidth,
            String fallbackIcon,
            Function<T, String> titleFn,
            Function<T, String> subtitleFn,
            Function<T, String> imagePathFn
    ) {
        TableColumn<T, String> col = new TableColumn<>(title);
        col.setMinWidth(minWidth);
        col.setCellValueFactory(c -> {
            String t = titleFn.apply(c.getValue());
            return new SimpleStringProperty(t != null ? t : "");
        });
        col.setCellFactory(tc -> new TableCell<>() {
            private final ImageView imgThumb = new ImageView();
            private final StackPane placeholderIcon = new StackPane();
            private final StackPane thumbWrap = new StackPane();
            private final Label lblTitle = new Label();
            private final Label lblSub = new Label();
            private final VBox textBox = new VBox(2, lblTitle, lblSub);
            private final HBox root = new HBox(12, thumbWrap, textBox);
            {
                imgThumb.setFitWidth(38);
                imgThumb.setFitHeight(38);
                imgThumb.setPreserveRatio(true);
                Rectangle clip = new Rectangle(38, 38);
                clip.setArcWidth(8);
                clip.setArcHeight(8);
                imgThumb.setClip(clip);

                thumbWrap.setPrefSize(38, 38);
                thumbWrap.setMinSize(38, 38);
                thumbWrap.setMaxSize(38, 38);
                thumbWrap.getStyleClass().add("table-cell-thumb-box");
                if (fallbackIcon != null) {
                    placeholderIcon.getChildren().setAll(IconFactory.createIcon(fallbackIcon, DesignTokens.TEXT_MUTED, 0.72));
                    thumbWrap.getChildren().addAll(placeholderIcon, imgThumb);
                } else {
                    thumbWrap.setVisible(false);
                    thumbWrap.setManaged(false);
                }

                lblTitle.getStyleClass().add("product-cell-name");
                lblTitle.setStyle("-fx-font-weight: 600; -fx-font-size: 13.5px; -fx-text-fill: " + DesignTokens.TEXT_PRIMARY + ";");
                lblSub.getStyleClass().add("product-cell-tamil");
                lblSub.setStyle("-fx-font-size: 12px; -fx-text-fill: " + DesignTokens.TEXT_MUTED + ";");
                textBox.setAlignment(Pos.CENTER_LEFT);
                root.setAlignment(Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                T rowItem = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || rowItem == null) {
                    setGraphic(null);
                    return;
                }
                String primary = titleFn.apply(rowItem);
                String secondary = subtitleFn != null ? subtitleFn.apply(rowItem) : null;
                lblTitle.setText(primary != null ? primary : "");
                if (secondary != null && !secondary.isBlank()) {
                    lblSub.setText(secondary);
                    lblSub.setVisible(true);
                    lblSub.setManaged(true);
                } else {
                    lblSub.setText("");
                    lblSub.setVisible(false);
                    lblSub.setManaged(false);
                }

                if (fallbackIcon != null) {
                    boolean loaded = false;
                    if (imagePathFn != null) {
                        String path = imagePathFn.apply(rowItem);
                        if (path != null && !path.isBlank()) {
                            try {
                                File f = new File(path);
                                if (f.exists()) {
                                    String cacheKey = f.getAbsolutePath() + "@38";
                                    Image cached = THUMB_CACHE.get(cacheKey);
                                    if (cached == null) {
                                        cached = new Image(f.toURI().toString(), 38, 38, true, true, true);
                                        THUMB_CACHE.put(cacheKey, cached);
                                    }
                                    imgThumb.setImage(cached);
                                    loaded = true;
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                    if (!loaded) imgThumb.setImage(null);
                    imgThumb.setVisible(loaded);
                    placeholderIcon.setVisible(!loaded);
                }
                setGraphic(root);
            }
        });
        return col;
    }

    public static <T> TableColumn<T, String> badgeColumn(
            String title,
            double minWidth,
            Function<T, String> labelFn,
            Function<T, StatusBadge.Tone> toneFn
    ) {
        TableColumn<T, String> col = new TableColumn<>(title);
        col.setMinWidth(minWidth);
        col.setCellValueFactory(c -> new SimpleStringProperty(labelFn.apply(c.getValue())));
        col.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                T rowItem = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || rowItem == null || item == null) {
                    setGraphic(null);
                } else {
                    setGraphic(StatusBadge.of(item, toneFn.apply(rowItem)));
                }
            }
        });
        return col;
    }

    public static <T> TableColumn<T, Void> actionsMenuColumn(Function<T, List<MenuItem>> menuItemsFn) {
        TableColumn<T, Void> col = new TableColumn<>("");
        col.setMinWidth(48);
        col.setMaxWidth(56);
        col.setSortable(false);
        col.setCellFactory(tc -> new TableCell<>() {
            private final Button btnDots = new Button();
            {
                btnDots.setGraphic(IconFactory.createIcon("more", DesignTokens.TEXT_MUTED, 0.72));
                btnDots.getStyleClass().add("table-dots-btn");
                btnDots.setTooltip(new Tooltip("Actions"));
                btnDots.setOnAction(e -> {
                    T rowItem = getTableRow() != null ? getTableRow().getItem() : null;
                    if (rowItem == null) return;
                    List<MenuItem> items = menuItemsFn.apply(rowItem);
                    if (items == null || items.isEmpty()) return;
                    ContextMenu menu = new ContextMenu();
                    menu.getItems().setAll(items);
                    menu.show(btnDots, Side.BOTTOM, -90, 4);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty || getTableRow() == null || getTableRow().getItem() == null ? null : btnDots);
            }
        });
        return col;
    }

    public static <T> TableColumn<T, Number> currencyColumn(String title, double minWidth, Function<T, Double> getter) {
        TableColumn<T, Number> col = new TableColumn<>(title);
        col.setMinWidth(minWidth);
        col.setCellValueFactory(c -> new SimpleDoubleProperty(getter.apply(c.getValue())));
        col.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    getStyleClass().remove("table-cell-numeric");
                } else {
                    setText(FormatUtils.formatCurrency(item.doubleValue()));
                    if (!getStyleClass().contains("table-cell-numeric")) {
                        getStyleClass().add("table-cell-numeric");
                    }
                }
            }
        });
        return col;
    }

    public static <T> TableColumn<T, Number> intColumn(String title, double minWidth, Function<T, Integer> getter) {
        TableColumn<T, Number> col = new TableColumn<>(title);
        col.setMinWidth(minWidth);
        col.setCellValueFactory(c -> new SimpleIntegerProperty(getter.apply(c.getValue())));
        col.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    getStyleClass().remove("table-cell-numeric");
                } else {
                    setText(String.valueOf(item.intValue()));
                    if (!getStyleClass().contains("table-cell-numeric")) {
                        getStyleClass().add("table-cell-numeric");
                    }
                }
            }
        });
        return col;
    }
}
