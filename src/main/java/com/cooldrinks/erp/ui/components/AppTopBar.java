package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.model.User;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.ui.views.ChangePasswordDialog;
import com.cooldrinks.erp.utils.AlertUtils;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Clean white global top navigation bar with sidebar toggle, module breadcrumb + title,
 * text size & language switches, optional update badge, clock, and user menu.
 */
public class AppTopBar extends HBox {
    private final Label lblBreadcrumb = new Label("SALES");
    private final Label lblTitle = new Label("Billing Counter");
    private final Button btnUpdate = new Button("Update Ready");

    public AppTopBar(Stage stage, Runnable onToggleSidebar) {
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(12);
        getStyleClass().addAll("app-topbar", com.cooldrinks.erp.ui.TextSize.SKIP_CLASS);

        Button btnToggle = new Button();
        btnToggle.setGraphic(IconFactory.createSidebarIcon("menu", DesignTokens.TEXT_SECONDARY));
        btnToggle.getStyleClass().add("btn-action-icon");
        btnToggle.setTooltip(new Tooltip("Toggle Sidebar"));
        btnToggle.setOnAction(e -> { if (onToggleSidebar != null) onToggleSidebar.run(); });

        lblBreadcrumb.getStyleClass().add("app-topbar-breadcrumb");
        lblTitle.getStyleClass().add("app-topbar-title");
        VBox titleBox = new VBox(1, lblBreadcrumb, lblTitle);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        btnUpdate.getStyleClass().addAll("btn-update-pill", "no-translate");
        btnUpdate.setVisible(false);
        btnUpdate.setManaged(false);

        Label clockLabel = new Label();
        clockLabel.getStyleClass().addAll("text-caption", "no-translate");
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd MMM • hh:mm a");
        clockLabel.setText(LocalDateTime.now().format(dtf));
        Timeline clock = new Timeline(new KeyFrame(Duration.seconds(15), e -> clockLabel.setText(LocalDateTime.now().format(dtf))));
        clock.setCycleCount(Animation.INDEFINITE);
        clock.play();

        User cur = AuthenticationService.getCurrentUser();
        String userName = cur != null ? cur.getFullName() : "Cashier";
        String userRole = cur != null ? cur.getRole() : "CASHIER";

        Button btnUser = new Button(userName);
        btnUser.setGraphic(IconFactory.createIcon("user", DesignTokens.PRIMARY, 0.65));
        btnUser.getStyleClass().addAll("app-topbar-user-btn", "no-translate");
        btnUser.setTooltip(new Tooltip(userName + " (" + userRole + ")"));

        ContextMenu userMenu = new ContextMenu();
        MenuItem miPassword = new MenuItem("Change Password", IconFactory.createSidebarIcon("settings", DesignTokens.TEXT_SECONDARY));
        miPassword.setOnAction(e -> {
            if (ChangePasswordDialog.change(stage)) {
                AlertUtils.showSuccess("Password Changed", "Your new password is saved.");
            }
        });
        userMenu.getItems().add(miPassword);
        btnUser.setOnAction(e -> userMenu.show(btnUser, Side.BOTTOM, 0, 4));

        getChildren().addAll(
                btnToggle,
                titleBox,
                spacer,
                btnUpdate,
                clockLabel,
                TextSizeButton.create(),
                LanguageButton.create(),
                btnUser
        );
    }

    public void setContext(String moduleGroup, String title) {
        lblBreadcrumb.setText(moduleGroup != null ? moduleGroup : "");
        lblTitle.setText(title != null ? title : "");
    }

    public Button getUpdateButton() { return btnUpdate; }
}
