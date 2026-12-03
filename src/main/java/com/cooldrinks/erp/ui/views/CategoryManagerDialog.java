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
 * Modal dialog allowing staff to add, rename, and delete product categories dynamically.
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
        stage.setTitle("Manage Categories");
        stage.setResizable(false);

        VBox root = new VBox(14);
        root.setPadding(new Insets(18));
        root.setStyle("-fx-background-color: #FFFFFF;");

        // Header
        Label lblTitle = new Label("MANAGE CATEGORIES");
        lblTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        Label lblSub = new Label("Add, rename, or delete supermarket product categories.");
        lblSub.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B;");

        VBox headerBox = new VBox(2, lblTitle, lblSub);

        // Quick Add Row
        TextField txtNewCat = new TextField();
        txtNewCat.setPromptText("Enter new category name (e.g. Bakery, Frozen Foods)");
        txtNewCat.setPrefHeight(36);
        HBox.setHgrow(txtNewCat, Priority.ALWAYS);

        Button btnAdd = new Button("+ Add Category");
        btnAdd.getStyleClass().add("btn-primary");
        btnAdd.setPrefHeight(36);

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
            if (categoryRepository.save(name)) {
                txtNewCat.clear();
                reload();
                if (onChanged != null) onChanged.run();
                txtNewCat.requestFocus();
            } else {
                AlertUtils.showError("Save Error", "Unable to add category.");
            }
        };

        btnAdd.setOnAction(e -> handleAdd.run());
        txtNewCat.setOnAction(e -> handleAdd.run());

        HBox addBar = new HBox(8, txtNewCat, btnAdd);
        addBar.setAlignment(Pos.CENTER_LEFT);

        // Categories Table
        TableView<Category> table = new TableView<>(categoryList);
        table.setPlaceholder(new Label("No categories found. Add your first category above."));
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<Category, String> colName = new TableColumn<>("Category Name");
        colName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        colName.setPrefWidth(230);
        colName.setStyle("-fx-font-weight: 600;");

        TableColumn<Category, Integer> colCount = new TableColumn<>("Products");
        colCount.setCellValueFactory(cell -> new SimpleIntegerProperty(
                productCounts.getOrDefault(cell.getValue().getId(), 0)).asObject());
        colCount.setPrefWidth(90);
        colCount.setStyle("-fx-alignment: CENTER;");

        TableColumn<Category, Void> colActions = new TableColumn<>("Actions");
        colActions.setPrefWidth(145);
        colActions.setStyle("-fx-alignment: CENTER;");
        colActions.setCellFactory(param -> new TableCell<>() {
            private final Button btnRename = new Button("Rename");
            private final Button btnDelete = new Button("Delete");
            private final HBox box = new HBox(6, btnRename, btnDelete);
            {
                btnRename.getStyleClass().add("btn-subtle");
                btnRename.setStyle("-fx-padding: 3px 8px; -fx-font-size: 11px;");
                btnDelete.setStyle("-fx-background-color: transparent; -fx-text-fill: #EF4444; -fx-font-size: 11px; -fx-cursor: hand; -fx-font-weight: 600;");
                box.setAlignment(Pos.CENTER);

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

        table.getColumns().addAll(colName, colCount, colActions);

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

        Scene scene = new Scene(root, 520, 500);
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        stage.setScene(scene);
        Platform.runLater(txtNewCat::requestFocus);
        stage.showAndWait();
    }

    private void reload() {
        productCounts = categoryRepository.getProductCountsByCategory();
        categoryList.setAll(categoryRepository.findAll());
        if (lblTotal != null) {
            lblTotal.setText(categoryList.size() + " Categories");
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
     * Prompts for a single new category name inline (used inside Add/Edit Product form).
     * Returns the saved category name if created or selected.
     */
    public static Optional<String> promptQuickAdd(CategoryRepository repo) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("New Category");
        dialog.setHeaderText(null);
        dialog.setContentText("Enter new category name:");

        Optional<String> result = dialog.showAndWait();
        if (result.isPresent()) {
            String name = result.get().trim();
            if (name.isEmpty()) {
                AlertUtils.showWarning("Missing Name", "Please enter a category name.");
                return Optional.empty();
            }
            if (repo.save(name)) {
                return Optional.of(name);
            }
            AlertUtils.showError("Save Error", "Unable to save category.");
        }
        return Optional.empty();
    }
}
