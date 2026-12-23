package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.design.DesignTokens;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.util.function.Supplier;

/**
 * Reusable product/logo image uploader with preview, placeholder, replace, and remove actions.
 */
public class ImageUpload extends VBox {
    private final ImageView preview = new ImageView();
    private final VBox placeholder = new VBox(6);
    private final Button btnBrowse = new Button("Upload Photo");
    private final Button btnRemove = new Button("Remove");
    private File selectedFile;
    private boolean removedExisting = false;

    public ImageUpload(Supplier<Window> ownerSupplier, double boxSize) {
        setSpacing(10);
        setAlignment(Pos.TOP_CENTER);

        preview.setFitWidth(boxSize - 12);
        preview.setFitHeight(boxSize - 12);
        preview.setPreserveRatio(true);
        preview.setVisible(false);

        placeholder.setAlignment(Pos.CENTER);
        Label phLbl = new Label("No Photo");
        phLbl.getStyleClass().add("text-caption");
        placeholder.getChildren().addAll(IconFactory.createIcon("products", DesignTokens.TEXT_MUTED, 1.3), phLbl);

        StackPane frame = new StackPane(placeholder, preview);
        frame.setPrefSize(boxSize, boxSize);
        frame.setMinSize(boxSize, boxSize);
        frame.setMaxSize(boxSize, boxSize);
        frame.getStyleClass().add("image-upload-frame");

        btnBrowse.getStyleClass().add("btn-subtle");
        btnBrowse.setGraphic(IconFactory.createIcon("upload", DesignTokens.TEXT_SECONDARY, 0.68));
        btnBrowse.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Select Product Image");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images (*.png, *.jpg, *.jpeg)", "*.png", "*.jpg", "*.jpeg"));
            File chosen = fc.showOpenDialog(ownerSupplier != null ? ownerSupplier.get() : null);
            if (chosen != null && chosen.exists()) {
                selectedFile = chosen;
                removedExisting = false;
                setPreviewImage(new Image(chosen.toURI().toString()));
            }
        });

        btnRemove.getStyleClass().add("btn-danger");
        btnRemove.setVisible(false);
        btnRemove.setManaged(false);
        btnRemove.setOnAction(e -> clear());

        HBox buttons = new HBox(8, btnBrowse, btnRemove);
        buttons.setAlignment(Pos.CENTER);

        getChildren().addAll(frame, buttons);
    }

    public void loadExisting(String path) {
        selectedFile = null;
        removedExisting = false;
        if (path != null && !path.isBlank()) {
            File f = new File(path);
            if (f.exists()) {
                setPreviewImage(new Image(f.toURI().toString()));
                return;
            }
        }
        clearVisualOnly();
    }

    private void setPreviewImage(Image img) {
        preview.setImage(img);
        preview.setVisible(true);
        placeholder.setVisible(false);
        btnBrowse.setText("Replace");
        btnRemove.setVisible(true);
        btnRemove.setManaged(true);
    }

    public void clear() {
        selectedFile = null;
        removedExisting = true;
        clearVisualOnly();
    }

    private void clearVisualOnly() {
        preview.setImage(null);
        preview.setVisible(false);
        placeholder.setVisible(true);
        btnBrowse.setText("Upload Photo");
        btnRemove.setVisible(false);
        btnRemove.setManaged(false);
    }

    public File getSelectedFile() { return selectedFile; }
    public boolean isRemovedExisting() { return removedExisting; }
}
