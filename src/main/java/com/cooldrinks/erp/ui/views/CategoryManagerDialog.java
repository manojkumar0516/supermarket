package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.Category;
import com.cooldrinks.erp.repository.CategoryRepository;
import com.cooldrinks.erp.utils.AlertUtils;
import javafx.application.Platform;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.HashMap;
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

    public CategoryManagerDialog(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    public void show(Window owner) {
        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) stage.initOwner(owner);
        stage.setTitle("Manage Categories & Points");
        stage.setResizable(false);

        VBox root = new VBox(14);
        root.setPadding(new Insets(18));
        root.setStyle("-fx-background-color: #FFFFFF;");

        // Header
        Label lblTitle = new Label("MANAGE CATEGORIES & POINTS");
        lblTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        Label lblSub = new Label("Add categories with points (points for every ₹100 spent in that category).");
        lblSub.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B;");

        VBox headerBox = new VBox(2, lblTitle, lblSub);

        // Quick Add Row (Name + Points + Button)
        TextField txtNewCat = new TextField();
        txtNewCat.setPromptText("Category name (e.g. Plastic, Groceries)");
        txtNewCat.setPrefHeight(36);
        HBox.setHgrow(txtNewCat, Priority.ALWAYS);

        TextField txtNewPoints = new TextField("1");
        txtNewPoints.setPromptText("Points");
        txtNewPoints.setPrefWidth(82);
        txtNewPoints.setPrefHeight(36);
        txtNewPoints.setAlignment(Pos.CENTER);
        txtNewPoints.setTooltip(new Tooltip("Points given for this category when total bill >= ₹100"));

        Label lblPtsTag = new Label("Points:");
        lblPtsTag.setStyle("-fx-font-size: 12px; -fx-font-weight: 700; -fx-text-fill: #334155;");
        lblPtsTag.setMinWidth(Region.USE_PREF_SIZE);

        Button btnAdd = new Button("+ Add Category");
        btnAdd.getStyleClass().add("btn-primary");
        btnAdd.setPrefHeight(36);
        btnAdd.setMinWidth(Region.USE_PREF_SIZE);

        Runnable handleAdd = () -> {
            String name = txtNewCat.getText() != null ? txtNewCat.getText().trim() : "";
            if (name.isEmpty()) {
                AlertUtils.showWarning("Missing Name", "Please enter a category name.");
                txtNewCat.requestFocus();
                return;
            }
            if (categoryRepository.existsByName(name, null)) {
                AlertUtils.showWarning("Duplicate Category", "Category '" + name + "' already exists.");
                txtNewCat.requestFocus();
                return;
            }
            Double pts = parsePointsField(txtNewPoints.getText());
            if (pts == null && txtNewPoints.getText() != null && !txtNewPoints.getText().trim().isEmpty()) {
                AlertUtils.showWarning("Invalid Points", "Enter a valid number of points (0 or more).");
                txtNewPoints.requestFocus();
                return;
            }
            if (categoryRepository.save(name, pts)) {
                txtNewCat.clear();
                txtNewPoints.setText("1");
                reload();
                if (onChanged != null) onChanged.run();
                txtNewCat.requestFocus();
            } else {
                AlertUtils.showError("Save Error", "Unable to add category.");
            }
        };

        btnAdd.setOnAction(e -> handleAdd.run());
        txtNewCat.setOnAction(e -> handleAdd.run());
        txtNewPoints.setOnAction(e -> handleAdd.run());

        HBox addBar = new HBox(8, txtNewCat, lblPtsTag, txtNewPoints, btnAdd);
        addBar.setAlignment(Pos.CENTER_LEFT);

        // Categories Table
        TableView<Category> table = new TableView<>(categoryList);
        table.setPlaceholder(new Label("No categories found. Add your first category above."));
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<Category, String> colName = new TableColumn<>("Category Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        colName.setPrefWidth(210);
        colName.setStyle("-fx-font-weight: 600;");

        TableColumn<Category, Integer> colCount = new TableColumn<>("Products");
        colCount.setCellValueFactory(cell -> new SimpleIntegerProperty(
                productCounts.getOrDefault(cell.getValue().getId(), 0)).asObject());
        colCount.setPrefWidth(75);
        colCount.setStyle("-fx-alignment: CENTER;");

        TableColumn<Category, String> colPoints = new TableColumn<>("Points (₹100+ Bill)");
        colPoints.setPrefWidth(125);
        colPoints.setStyle("-fx-alignment: CENTER;");
        colPoints.setCellValueFactory(cell -> {
            Double p = cell.getValue().getPointsPer100();
            if (p == null) return new SimpleStringProperty("1 pt (default)");
            long rounded = Math.round(p);
            String txt = (Math.abs(p - rounded) < 0.001) ? String.valueOf(rounded) : String.valueOf(p);
            return new SimpleStringProperty("⭐ " + txt + (rounded == 1 ? " pt" : " pts"));
        });

        TableColumn<Category, Void> colActions = new TableColumn<>("Actions");
        colActions.setPrefWidth(180);
        colActions.setStyle("-fx-alignment: CENTER;");
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnPoints = new Button("Points");
            private final Button btnRename = new Button("Rename");
            private final Button btnDelete = new Button("Delete");
            private final HBox box = new HBox(5, btnPoints, btnRename, btnDelete);
            {
                btnPoints.setStyle("-fx-background-color: #FEF3C7; -fx-text-fill: #92400E; -fx-border-color: #FCD34D; -fx-border-radius: 4px; -fx-background-radius: 4px; -fx-padding: 3px 8px; -fx-font-size: 11px; -fx-font-weight: 700; -fx-cursor: hand;");
                btnRename.getStyleClass().add("btn-subtle");
                btnRename.setStyle("-fx-padding: 3px 8px; -fx-font-size: 11px;");
                btnDelete.setStyle("-fx-background-color: transparent; -fx-text-fill: #EF4444; -fx-font-size: 11px; -fx-cursor: hand; -fx-font-weight: 600;");
                box.setAlignment(Pos.CENTER);

                btnPoints.setOnAction(e -> {
                    Category cat = getTableView().getItems().get(getIndex());
                    editCategoryPoints(cat);
                });

                btnRename.setOnAction(e -> {
                    Category cat = getTableView().getItems().get(getIndex());
                    renameCategory(cat);
                });

                btnDelete.setOnAction(e -> {
                    Category cat = getTableView().getItems().get(getIndex());
                    deleteCategory(cat);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });

        table.getColumns().addAll(java.util.List.of(colName, colCount, colPoints, colActions));

        // Footer
        lblTotal = new Label();
        lblTotal.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B; -fx-font-weight: 600;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnClose = new Button("Done");
        btnClose.getStyleClass().add("btn-primary");
        btnClose.setOnAction(e -> stage.close());

        HBox footer = new HBox(10, lblTotal, spacer, btnClose);
        footer.setAlignment(Pos.CENTER_LEFT);

        root.getChildren().addAll(headerBox, addBar, table, footer);

        reload();

        Scene scene = new Scene(root, 630, 520);
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        stage.setScene(scene);
        Platform.runLater(txtNewCat::requestFocus);
        stage.showAndWait();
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
        TextInputDialog dialog = new TextInputDialog(current);
        dialog.setTitle("Category Points");
        dialog.setHeaderText("Points for '" + cat.getName() + "'");
        dialog.setContentText("Points awarded when bill >= ₹100 (0 for none):");

        Optional<String> res = dialog.showAndWait();
        if (res.isPresent()) {
            String raw = res.get().trim();
            Double pts = parsePointsField(raw);
            if (!raw.isEmpty() && pts == null) {
                AlertUtils.showWarning("Invalid Points", "Please enter a valid whole number (0 or more).");
                return;
            }
            if (categoryRepository.savePointsRate(cat.getId(), pts)) {
                reload();
                if (onChanged != null) onChanged.run();
            } else {
                AlertUtils.showError("Save Error", "Unable to save category points.");
            }
        }
    }

    private void renameCategory(Category cat) {
        TextInputDialog dialog = new TextInputDialog(cat.getName());
        dialog.setTitle("Rename Category");
        dialog.setHeaderText(null);
        dialog.setContentText("New name for '" + cat.getName() + "':");

        Optional<String> res = dialog.showAndWait();
        if (res.isPresent()) {
            String newName = res.get().trim();
            if (newName.isEmpty()) {
                AlertUtils.showWarning("Invalid Name", "Category name cannot be empty.");
                return;
            }
            if (newName.equals(cat.getName())) return;
            if (categoryRepository.existsByName(newName, cat.getId())) {
                AlertUtils.showWarning("Duplicate Category", "Category '" + newName + "' already exists.");
                return;
            }
            if (categoryRepository.rename(cat.getId(), newName)) {
                reload();
                if (onChanged != null) onChanged.run();
            } else {
                AlertUtils.showError("Rename Error", "Unable to rename category.");
            }
        }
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
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("New Category");
        dialog.setResizable(false);

        VBox root = new VBox(12);
        root.setPadding(new Insets(18));
        root.setStyle("-fx-background-color: #FFFFFF;");

        TextField txtName = new TextField();
        txtName.setPromptText("Category name (e.g. Plastic)");
        TextField txtPoints = new TextField("1");
        txtPoints.setPromptText("Points for Rs.100+ bill (e.g. 2)");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.add(new Label("Category Name *:"), 0, 0);
        grid.add(txtName, 1, 0);
        grid.add(new Label("Points per ₹100:"), 0, 1);
        grid.add(txtPoints, 1, 1);

        final String[] result = {null};
        Button btnCancel = new Button("Cancel");
        btnCancel.getStyleClass().add("btn-subtle");
        btnCancel.setOnAction(e -> dialog.close());

        Button btnSave = new Button("Add Category");
        btnSave.getStyleClass().add("btn-primary");
        Runnable doSave = () -> {
            String name = txtName.getText() != null ? txtName.getText().trim() : "";
            if (name.isEmpty()) {
                AlertUtils.showWarning("Missing Name", "Please enter a category name.");
                txtName.requestFocus();
                return;
            }
            Double pts = parsePointsField(txtPoints.getText());
            if (!txtPoints.getText().trim().isEmpty() && pts == null) {
                AlertUtils.showWarning("Invalid Points", "Enter a valid number of points (0 or more).");
                txtPoints.requestFocus();
                return;
            }
            if (repo.save(name, pts)) {
                result[0] = name;
                dialog.close();
            } else {
                AlertUtils.showError("Save Error", "Unable to save category.");
            }
        };
        btnSave.setOnAction(e -> doSave.run());
        txtName.setOnAction(e -> doSave.run());
        txtPoints.setOnAction(e -> doSave.run());

        HBox btnRow = new HBox(8, btnCancel, btnSave);
        btnRow.setAlignment(Pos.CENTER_RIGHT);

        root.getChildren().addAll(grid, btnRow);
        Scene scene = new Scene(root, 380, 175);
        try {
            scene.getStylesheets().add(CategoryManagerDialog.class.getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}
        dialog.setScene(scene);
        Platform.runLater(txtName::requestFocus);
        dialog.showAndWait();

        return Optional.ofNullable(result[0]);
    }
}
