package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.ui.design.ThemeManager;
import com.cooldrinks.erp.ui.design.Typography;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.function.BooleanSupplier;

/**
 * Shared modal dialog container with standardized Header, scrollable Body, fixed Footer,
 * adaptive screen sizing, ThemeManager CSS, Esc close, and unsaved-changes guard.
 */
public class AppDialog {
    public enum Size {
        SMALL(440, 340),
        MEDIUM(640, 585),
        LARGE(900, 640),
        EXPANDED(1040, 700);

        final double w, h;
        Size(double w, double h) { this.w = w; this.h = h; }
    }

    private final Stage stage = new Stage();
    private final BorderPane root = new BorderPane();
    private final ScrollPane bodyScroll = new ScrollPane();
    private final DialogFooter footer = new DialogFooter();
    private BooleanSupplier beforeCloseGuard;

    public AppDialog(Window owner, String title, String subtitle, Size size) {
        stage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) stage.initOwner(owner);
        AppConfig.applyAppIcons(stage);
        stage.setTitle(title);

        root.getStyleClass().add("app-dialog-root");

        // Header
        Label lblTitle = Typography.dialogTitle(title);
        VBox titleBox = new VBox(2, lblTitle);
        if (subtitle != null && !subtitle.isBlank()) {
            Label lblSub = Typography.caption(subtitle);
            lblSub.setWrapText(true);
            titleBox.getChildren().add(lblSub);
        }
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnClose = new Button();
        btnClose.setGraphic(IconFactory.createIcon("close", DesignTokens.TEXT_MUTED, 0.72));
        btnClose.getStyleClass().add("btn-action-icon");
        btnClose.setOnAction(e -> requestClose());

        HBox header = new HBox(12, titleBox, sp, btnClose);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("app-dialog-header");
        root.setTop(header);

        // Scrollable Body
        bodyScroll.setFitToWidth(true);
        bodyScroll.getStyleClass().add("app-dialog-body");
        root.setCenter(bodyScroll);

        // Fixed Footer
        root.setBottom(footer);

        var bounds = Screen.getPrimary().getVisualBounds();
        double w = Math.min(size.w, bounds.getWidth() * 0.92);
        double h = Math.min(size.h, bounds.getHeight() * 0.88);
        Scene scene = new Scene(root, w, h);
        ThemeManager.apply(scene);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                requestClose();
            }
        });
        stage.setOnCloseRequest(e -> {
            if (beforeCloseGuard != null && !beforeCloseGuard.getAsBoolean()) {
                e.consume();
            }
        });
        stage.setScene(scene);
    }

    public AppDialog setContent(Node content) {
        bodyScroll.setContent(content);
        return this;
    }

    public AppDialog setFooterVisible(boolean visible) {
        footer.setVisible(visible);
        footer.setManaged(visible);
        return this;
    }

    public DialogFooter getFooter() { return footer; }
    public Stage getStage() { return stage; }

    public void setBeforeCloseGuard(BooleanSupplier guard) {
        this.beforeCloseGuard = guard;
    }

    public void requestClose() {
        if (beforeCloseGuard != null && !beforeCloseGuard.getAsBoolean()) {
            return;
        }
        stage.close();
    }

    public void closeForce() {
        stage.close();
    }

    public void showAndWait() {
        stage.showAndWait();
    }
}
