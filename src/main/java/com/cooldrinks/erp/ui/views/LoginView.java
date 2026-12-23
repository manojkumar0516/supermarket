package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.Launcher;
import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.repository.SettingsRepository;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.MainLayout;
import com.cooldrinks.erp.ui.components.FormField;
import com.cooldrinks.erp.ui.components.LanguageButton;
import com.cooldrinks.erp.ui.components.PasswordEye;
import com.cooldrinks.erp.ui.design.DesignTokens;
import com.cooldrinks.erp.ui.design.ThemeManager;
import com.cooldrinks.erp.utils.AlertUtils;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;

public class LoginView {
    private final Stage stage;
    private final AuthenticationService authService = new AuthenticationService();

    public LoginView(Stage stage) {
        this.stage = stage;
    }

    public void show() {
        VBox card = new VBox(16);
        card.setAlignment(Pos.CENTER);
        card.setMaxWidth(440);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.getStyleClass().add("login-card");

        Node brandIcon;
        ImageView logoView = AppConfig.createLogoView(
                new SettingsRepository().getCompanySettings().getLogoPath(), 140, 110);
        if (logoView != null) {
            brandIcon = logoView;
        } else {
            StackPane badge = new StackPane(IconFactory.createIcon("cart", "#FFFFFF", 1.25));
            badge.setPrefSize(52, 52);
            badge.setMaxSize(52, 52);
            badge.setStyle("-fx-background-color: " + DesignTokens.PRIMARY + "; -fx-background-radius: 12px;");
            brandIcon = badge;
        }

        Label titleLabel = new Label("ANNACHI SUPERMARKET");
        titleLabel.setWrapText(true);
        titleLabel.setTextAlignment(TextAlignment.CENTER);
        titleLabel.getStyleClass().addAll("text-page-title", "no-translate");

        Label subTitle = new Label("Retail Billing & Inventory Management");
        subTitle.setStyle("-fx-font-size: 12px; -fx-font-weight: 700; -fx-text-fill: " + DesignTokens.PRIMARY + ";");

        VBox headerBox = new VBox(6, brandIcon, titleLabel, subTitle);
        headerBox.setAlignment(Pos.CENTER);

        TextField txtUsername = new TextField("admin");
        txtUsername.setPromptText("Enter username");
        FormField fUser = new FormField("Username", true, txtUsername);

        PasswordField txtPassword = new PasswordField();
        txtPassword.setPromptText("Enter password");
        FormField fPass = new FormField("Password", true, PasswordEye.wrap(txtPassword));

        Label lblError = new Label();
        lblError.setWrapText(true);
        lblError.setMaxWidth(Double.MAX_VALUE);
        lblError.setStyle("-fx-background-color: " + DesignTokens.DANGER_BG
                + "; -fx-border-color: #FECACA; -fx-border-radius: 6px; -fx-background-radius: 6px; "
                + "-fx-padding: 8px 12px; -fx-text-fill: " + DesignTokens.DANGER + "; -fx-font-weight: 600; -fx-font-size: 12.5px;");
        lblError.setManaged(false);
        lblError.setVisible(false);

        Button btnLogin = new Button("Sign In to POS");
        btnLogin.setMaxWidth(Double.MAX_VALUE);
        btnLogin.setPrefHeight(40);
        btnLogin.getStyleClass().add("btn-primary");

        Label demoHint = new Label("First time? Sign in as admin and set a new password.");
        demoHint.getStyleClass().add("text-caption");
        demoHint.setWrapText(true);
        demoHint.setTextAlignment(TextAlignment.CENTER);

        Hyperlink forgot = new Hyperlink("Forgot password?");
        forgot.setStyle("-fx-text-fill: " + DesignTokens.PRIMARY + "; -fx-font-size: 12.5px; -fx-font-weight: 600;");
        forgot.setOnAction(e -> {
            Alert a = new Alert(Alert.AlertType.CONFIRMATION);
            a.initOwner(stage);
            a.setTitle("Reset Admin Password");
            a.setHeaderText("Forgot admin password?");
            a.setContentText("Staff: ask the shop owner (admin) to reset your password.\n\n"
                    + "Store Owner on this PC: click 'Reset to admin123' below to restore admin login "
                    + "(bills, products, and customers are NOT changed), or run Reset_Admin_Password.bat.");
            ButtonType btnResetNow = new ButtonType("Reset to admin123", ButtonBar.ButtonData.OK_DONE);
            ButtonType btnClose = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
            a.getButtonTypes().setAll(btnResetNow, btnClose);
            AlertUtils.styleAlert(a);
            a.showAndWait().ifPresent(bt -> {
                if (bt == btnResetNow) {
                    if (Launcher.resetAdminPassword()) {
                        txtUsername.setText("admin");
                        txtPassword.setText("admin123");
                        lblError.setManaged(false);
                        lblError.setVisible(false);
                        fUser.clearError();
                        fPass.clearError();
                        AlertUtils.showSuccess("Password Reset",
                                "Admin password reset to: admin123\nClick 'Sign In to POS' and set your new password.");
                    } else {
                        AlertUtils.showError("Reset Failed",
                                "Could not reset password. Close other POS windows and try Reset_Admin_Password.bat.");
                    }
                }
            });
        });

        Runnable showErrorMsg = () -> {
            lblError.setManaged(true);
            lblError.setVisible(true);
        };

        Runnable doLogin = () -> {
            fUser.clearError();
            fPass.clearError();
            lblError.setManaged(false);
            lblError.setVisible(false);

            String u = txtUsername.getText().trim();
            String p = txtPassword.getText().trim();
            if (u.isEmpty()) {
                fUser.setError("Username is required.");
                txtUsername.requestFocus();
                return;
            }
            if (p.isEmpty()) {
                fPass.setError("Password is required.");
                txtPassword.requestFocus();
                return;
            }
            if (authService.login(u, p)) {
                if ("admin123".equals(p) && !ChangePasswordDialog.forceChange(stage)) {
                    authService.logout();
                    lblError.setText("Please set a new password to continue.");
                    showErrorMsg.run();
                    return;
                }
                MainLayout mainLayout = new MainLayout(stage);
                mainLayout.show();
            } else {
                lblError.setText("Invalid username or password.");
                showErrorMsg.run();
                txtPassword.requestFocus();
            }
        };

        btnLogin.setOnAction(e -> doLogin.run());
        txtPassword.setOnAction(e -> doLogin.run());
        txtUsername.setOnAction(e -> txtPassword.requestFocus());

        HBox langRow = new HBox(LanguageButton.create());
        langRow.setAlignment(Pos.CENTER_RIGHT);

        VBox formBox = new VBox(12, fUser, fPass, lblError, btnLogin);
        formBox.setFillWidth(true);

        VBox footerBox = new VBox(4, demoHint, forgot);
        footerBox.setAlignment(Pos.CENTER);

        card.getChildren().addAll(langRow, headerBox, new Separator(), formBox, footerBox);

        StackPane root = new StackPane(card);
        root.getStyleClass().add("login-backdrop");
        root.setPadding(new Insets(32));

        Scene scene = new Scene(root, 1280, 768);
        ThemeManager.apply(scene);

        stage.setTitle("Annachi Supermarket - Sign In");
        stage.setScene(scene);
        stage.show();
        Platform.runLater(txtPassword::requestFocus);
    }
}
