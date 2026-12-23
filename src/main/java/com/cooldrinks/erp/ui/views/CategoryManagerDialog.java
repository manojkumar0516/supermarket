package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Category;
import com.cooldrinks.erp.repository.CategoryRepository;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.components.AppDialog;
import com.cooldrinks.erp.ui.components.EmptyState;
import com.cooldrinks.erp.ui.components.FormField;
import com.cooldrinks.erp.ui.components.Notification;
import com.cooldrinks.erp.ui.components.StatusBadge;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.utils.AlertUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Window;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Modal dialog allowing staff to add, rename, configure loyalty points, and delete product categories.
 */
public class CategoryManagerDialog {

    private final CategoryRepository categoryRepository = new CategoryRepository();
    private final ObservableList<Category> categoryList = FXCollections.observableArrayList();
    private Map<Integer, Integer> productCounts = new HashMap<>();
    private final Runnable onChanged;
    private Label lblTotal;
    private Window dialogOwner;

    public CategoryManagerDialog(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    public void show(Window owner) {
        AppDialog dialog = new AppDialog(
                owner,
                "Manage Categories & Points",
                "Add categories and configure loyalty points awarded per ₹100 billed.",
                AppDialog.Size.MEDIUM
        );
        this.dialogOwner = dialog.getStage();

        VBox body = new VBox(16);
        body.setFillWidth(true);

        // Quick Add Section
        TextField txtNewCat = new TextField();
        txtNewCat.setPromptText("e.g. Plastic, Groceries, Beverages");
        FormField fName = new FormField("Category Name", true, txtNewCat);
        HBox.setHgrow(fName, Priority.ALWAYS);

        TextField txtNewPoints = new TextField("1");
        txtNewPoints.setPromptText("1");
        txtNewPoints.setPrefWidth(100);
        txtNewPoints.setAlignment(Pos.CENTER);
        txtNewPoints.setTooltip(new Tooltip("Points given for this category when total bill >= ₹100"));
        FormField fPts = new FormField("Points / ₹100", false, txtNewPoints);

        Button btnAdd = new Button("Add Category");
        btnAdd.setGraphic(IconFactory.createIcon("plus", "#FFFFFF", 0.72));
        btnAdd.getStyleClass().add("btn-primary");
        btnAdd.setMinWidth(Region.USE_PREF_SIZE);

        Runnable handleAdd = () -> {
            fName.clearError();
            fPts.clearError();
            String name = txtNewCat.getText() != null ? txtNewCat.getText().trim() : "";
            if (name.isEmpty()) {
                fName.setError("Enter a category name.");
                txtNewCat.requestFocus();
                return;
            }
            if (categoryRepository.existsByName(name, null)) {
                fName.setError("Category '" + name + "' already exists.");
                txtNewCat.requestFocus();
                return;
            }
            String ptsRaw = txtNewPoints.getText() != null ? txtNewPoints.getText().trim() : "";
            Double pts = parsePointsField(ptsRaw);
            if (pts == null && !ptsRaw.isEmpty()) {
                fPts.setError("0 or more");
                txtNewPoints.requestFocus();
                return;
            }
            if (categoryRepository.save(name, pts)) {
                txtNewCat.clear();
                txtNewPoints.setText("1");
                reload();
                Notification.success("Category '" + name + "' added.");
                if (onChanged != null) onChanged.run();
                txtNewCat.requestFocus();
            } else {
                AlertUtils.showError("Save Error", "Unable to add category.");
            }
        };

        btnAdd.setOnAction(e -> handleAdd.run());
        txtNewCat.setOnAction(e -> handleAdd.run());
        txtNewPoints.setOnAction(e -> handleAdd.run());

        VBox addBtnWrap = new VBox(btnAdd);
        addBtnWrap.setAlignment(Pos.BOTTOM_LEFT);
        addBtnWrap.setPadding(new javafx.geometry.Insets(22, 0, 0, 0));

        HBox addBar = new HBox(10, fName, fPts, addBtnWrap);
        addBar.setAlignment(Pos.TOP_LEFT);
        addBar.getStyleClass().add("form-section-box");

        // Categories Table
        TableView<Category> table = new TableView<>(categoryList);
        table.getStyleClass().add("enterprise-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        table.setPlaceholder(new EmptyState("tag", "No Categories", "Add your first product category above."));
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<Category, String> colName = new TableColumn<>("Category Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        colName.setMinWidth(170);
        colName.setStyle("-fx-font-weight: 600;");

        TableColumn<Category, Number> colCount = new TableColumn<>("Products");
        colCount.setCellValueFactory(cell -> new SimpleIntegerProperty(
                productCounts.getOrDefault(cell.getValue().getId(), 0)));
        colCount.setMinWidth(75);
        colCount.setCellFactory(tc -> new TableCell<>() {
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

        TableColumn<Category, Double> colPoints = new TableColumn<>("Points / ₹100");
        colPoints.setMinWidth(120);
        colPoints.setCellValueFactory(cell -> new javafx.beans.property.SimpleObjectProperty<>(cell.getValue().getPointsPer100()));
        colPoints.setCellFactory(tc -> new TableCell<>() {
            @Override
            protected void updateItem(Double p, boolean empty) {
                super.updateItem(p, empty);
                if (empty) {
                    setGraphic(null);
                } else if (p == null) {
                    setGraphic(StatusBadge.of("1 pt (default)", StatusBadge.Tone.NEUTRAL));
                } else {
                    long rounded = Math.round(p);
                    String txt = (Math.abs(p - rounded) < 0.001) ? String.valueOf(rounded) : String.valueOf(p);
                    StatusBadge.Tone tone = rounded > 0 ? StatusBadge.Tone.INFO : StatusBadge.Tone.NEUTRAL;
                    setGraphic(StatusBadge.of(txt + (rounded == 1 ? " pt" : " pts"), tone));
                }
            }
        });

        TableColumn<Category, Void> colActions = new TableColumn<>("Actions");
        colActions.setMinWidth(205);
        colActions.setMaxWidth(230);
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnPoints = new Button("Points");
            private final Button btnRename = new Button("Rename");
            private final Button btnDelete = new Button("Delete");
            private final HBox box = new HBox(6, btnPoints, btnRename, btnDelete);
            {
                btnPoints.getStyleClass().add("btn-primary-outline");
                btnPoints.setStyle("-fx-padding: 4px 8px; -fx-font-size: 11.5px; -fx-min-height: 28px;");
                btnRename.getStyleClass().add("btn-subtle");
                btnRename.setStyle("-fx-padding: 4px 8px; -fx-font-size: 11.5px; -fx-min-height: 28px;");
                btnDelete.getStyleClass().add("btn-danger");
                btnDelete.setStyle("-fx-padding: 4px 8px; -fx-font-size: 11.5px; -fx-min-height: 28px;");
                box.setAlignment(Pos.CENTER_LEFT);

                btnPoints.setOnAction(e -> editCategoryPoints(getTableView().getItems().get(getIndex())));
                btnRename.setOnAction(e -> renameCategory(getTableView().getItems().get(getIndex())));
                btnDelete.setOnAction(e -> deleteCategory(getTableView().getItems().get(getIndex())));
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });

        table.getColumns().addAll(List.of(colName, colCount, colPoints, colActions));

        body.getChildren().addAll(addBar, table);
        dialog.setContent(body);

        lblTotal = new Label();
        lblTotal.getStyleClass().add("text-caption");
        dialog.getFooter().addLeft(lblTotal);
        dialog.getFooter().addPrimary("Done", dialog::closeForce);

        reload();
        Platform.runLater(txtNewCat::requestFocus);
        dialog.showAndWait();
    }

    private static Double parsePointsField(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            double v = Double.parseDouble(raw.trim());
            return v >= 0 ? (double) Math.round(v) : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void reload() {
        productCounts = categoryRepository.getProductCountsByCategory();
        categoryList.setAll(categoryRepository.findAll());
        if (lblTotal != null) {
            lblTotal.setText(categoryList.size() + " Categories");
        }
    }

    private void editCategoryPoints(Category cat) {
        String current = cat.getPointsPer100() == null
                ? "1"
                : String.valueOf(Math.round(cat.getPointsPer100()));

        AppDialog modal = new AppDialog(
                dialogOwner,
                "Category Points",
                "Points awarded for '" + cat.getName() + "' when bill >= ₹100.",
                AppDialog.Size.SMALL
        );

        TextField txtPts = new TextField(current);
        FormField fPts = new FormField("Points per ₹100", true, "Enter 0 to exclude from loyalty points.", txtPts);
        VBox box = new VBox(fPts);
        modal.setContent(box);

        Runnable doSave = () -> {
            fPts.clearError();
            String raw = txtPts.getText() != null ? txtPts.getText().trim() : "";
            Double pts = parsePointsField(raw);
            if (!raw.isEmpty() && pts == null) {
                fPts.setError("Enter a valid whole number (0 or more).");
                txtPts.requestFocus();
                return;
            }
            if (categoryRepository.savePointsRate(cat.getId(), pts)) {
                reload();
                if (onChanged != null) onChanged.run();
                modal.closeForce();
            } else {
                AlertUtils.showError("Save Error", "Unable to save category points.");
            }
        };

        txtPts.setOnAction(e -> doSave.run());
        modal.getFooter().addCancel("Cancel", modal::closeForce);
        modal.getFooter().addPrimary("Save Points", doSave);
        Platform.runLater(txtPts::requestFocus);
        modal.showAndWait();
    }

    private void renameCategory(Category cat) {
        AppDialog modal = new AppDialog(
                dialogOwner,
                "Rename Category",
                "Update the display name for '" + cat.getName() + "'.",
                AppDialog.Size.SMALL
        );

        TextField txtName = new TextField(cat.getName());
        FormField fName = new FormField("New Category Name", true, txtName);
        modal.setContent(new VBox(fName));

        Runnable doSave = () -> {
            fName.clearError();
            String newName = txtName.getText() != null ? txtName.getText().trim() : "";
            if (newName.isEmpty()) {
                fName.setError("Category name cannot be empty.");
                txtName.requestFocus();
                return;
            }
            if (newName.equals(cat.getName())) {
                modal.closeForce();
                return;
            }
            if (categoryRepository.existsByName(newName, cat.getId())) {
                fName.setError("Category '" + newName + "' already exists.");
                txtName.requestFocus();
                return;
            }
            if (categoryRepository.rename(cat.getId(), newName)) {
                reload();
                if (onChanged != null) onChanged.run();
                modal.closeForce();
            } else {
                AlertUtils.showError("Rename Error", "Unable to rename category.");
            }
        };

        txtName.setOnAction(e -> doSave.run());
        modal.getFooter().addCancel("Cancel", modal::closeForce);
        modal.getFooter().addPrimary("Save Name", doSave);
        Platform.runLater(txtName::requestFocus);
        modal.showAndWait();
    }

    private void deleteCategory(Category cat) {
        int count = productCounts.getOrDefault(cat.getId(), 0);
        String msg = count > 0
                ? count + " product(s) currently use '" + cat.getName() + "'.\nDeleting this category will move those products to 'General'. Continue?"
                : "Are you sure you want to delete category '" + cat.getName() + "'?";

        if (AlertUtils.showConfirmation("Delete Category", msg)) {
            if (categoryRepository.deleteAndReassign(cat.getId())) {
                reload();
                if (onChanged != null) onChanged.run();
            } else {
                AlertUtils.showError("Delete Error", "Unable to delete category.");
            }
        }
    }

    /**
     * Prompts for a new category name and its points inline (used inside Add/Edit Product form).
     * Returns the saved category name if created or selected.
     */
    public static Optional<String> promptQuickAdd(CategoryRepository repo) {
        AppDialog modal = new AppDialog(
                null,
                "New Category",
                "Create a category and optionally configure loyalty points per ₹100.",
                AppDialog.Size.SMALL
        );

        TextField txtName = new TextField();
        txtName.setPromptText("Category name (e.g. Plastic)");
        FormField fName = new FormField("Category Name", true, txtName);

        TextField txtPoints = new TextField("1");
        txtPoints.setPromptText("Points for Rs.100+ bill (e.g. 2)");
        FormField fPts = new FormField("Points per ₹100", false, txtPoints);

        VBox form = new VBox(12, fName, fPts);
        modal.setContent(form);

        final String[] result = {null};
        Runnable doSave = () -> {
            fName.clearError();
            fPts.clearError();
            String name = txtName.getText() != null ? txtName.getText().trim() : "";
            if (name.isEmpty()) {
                fName.setError("Please enter a category name.");
                txtName.requestFocus();
                return;
            }
            if (repo.existsByName(name, null)) {
                fName.setError("Category '" + name + "' already exists.");
                txtName.requestFocus();
                return;
            }
            String rawPts = txtPoints.getText() != null ? txtPoints.getText().trim() : "";
            Double pts = parsePointsField(rawPts);
            if (!rawPts.isEmpty() && pts == null) {
                fPts.setError("Enter a valid number of points (0 or more).");
                txtPoints.requestFocus();
                return;
            }
            if (repo.save(name, pts)) {
                result[0] = name;
                modal.closeForce();
            } else {
                AlertUtils.showError("Save Error", "Unable to save category.");
            }
        };

        txtName.setOnAction(e -> txtPoints.requestFocus());
        txtPoints.setOnAction(e -> doSave.run());
        modal.getFooter().addCancel("Cancel", modal::closeForce);
        modal.getFooter().addPrimary("Add Category", doSave);
        Platform.runLater(txtName::requestFocus);
        modal.showAndWait();

        return Optional.ofNullable(result[0]);
    }
}
