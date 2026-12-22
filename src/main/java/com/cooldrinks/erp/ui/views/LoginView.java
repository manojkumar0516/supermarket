package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.MainLayout;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

public class LoginView {
    private final Stage stage;
    private final AuthenticationService authService = new AuthenticationService();

    public LoginView(Stage stage) {
        this.stage = stage;
    }

    public void show() {
        VBox card = new VBox(20);
        card.setAlignment(Pos.CENTER);
        card.setPadding(new Insets(35, 40, 35, 40));
        card.setMaxWidth(420);
        card.setStyle("""
            -fx-background-color: #FFFFFF;
            -fx-background-radius: 12px;
            -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.15), 15, 0, 0, 5);
        """);

        javafx.scene.Node brandIcon;
        javafx.scene.image.ImageView logoView = com.cooldrinks.erp.config.AppConfig.createLogoView(
                new com.cooldrinks.erp.repository.SettingsRepository().getCompanySettings().getLogoPath(), 150, 125);
        if (logoView != null) {
            brandIcon = logoView;
        } else {
            javafx.scene.Node fallbackIcon = com.cooldrinks.erp.ui.IconFactory.createIcon("cart", "#2563EB", 1.8);
            brandIcon = fallbackIcon;
        }

        Label titleLabel = new Label("ANNACHI SUPERMARKET");
        titleLabel.setWrapText(true);
        titleLabel.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        titleLabel.setStyle("-fx-font-size: 21px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        Label subTitle = new Label("RETAIL BILLING & INVENTORY MANAGEMENT");
        subTitle.setStyle("-fx-font-size: 10px; -fx-font-weight: 700; -fx-text-fill: #2563EB; -fx-letter-spacing: 0.5px;");

        VBox headerBox = new VBox(4, brandIcon, titleLabel, subTitle);
        headerBox.setAlignment(Pos.CENTER);

        // Inputs
        TextField txtUsername = new TextField("admin");
        txtUsername.setPromptText("Username");
        txtUsername.setStyle("-fx-padding: 10px 14px; -fx-font-size: 14px; -fx-border-color: #CBD5E1; -fx-border-radius: 6px;");

        PasswordField txtPassword = new PasswordField();
        txtPassword.setPromptText("Password");
        txtPassword.setStyle("-fx-padding: 10px 14px; -fx-font-size: 14px; -fx-border-color: #CBD5E1; -fx-border-radius: 7px; -fx-background-radius: 7px;");

        Label lblError = new Label();
        lblError.setStyle("-fx-text-fill: #EF4444; -fx-font-weight: bold; -fx-font-size: 12px;");
        lblError.setManaged(false);
        lblError.setVisible(false);

        Button btnLogin = new Button("SIGN IN TO POS");
        btnLogin.setMaxWidth(Double.MAX_VALUE);
        btnLogin.setStyle("""
            -fx-background-color: #2563EB;
            -fx-text-fill: #FFFFFF;
            -fx-font-weight: bold;
            -fx-font-size: 14px;
            -fx-padding: 12px;
            -fx-background-radius: 6px;
            -fx-cursor: hand;
        """);

        Label demoHint = new Label("First time? Sign in as admin and set a new password.");
        demoHint.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        demoHint.setWrapText(true);
        demoHint.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);

        Hyperlink forgot = new Hyperlink("Forgot password?");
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
            try {
                var css = LoginView.class.getResource("/css/styles.css");
                if (css != null) a.getDialogPane().getStylesheets().add(css.toExternalForm());
            } catch (Exception ignored) {}
            a.showAndWait().ifPresent(bt -> {
                if (bt == btnResetNow) {
                    if (com.cooldrinks.erp.Launcher.resetAdminPassword()) {
                        txtUsername.setText("admin");
                        txtPassword.setText("admin123");
                        lblError.setManaged(false);
                        lblError.setVisible(false);
                        com.cooldrinks.erp.utils.AlertUtils.showSuccess("Password Reset",
                                "Admin password reset to: admin123\nClick 'SIGN IN TO POS' and set your new password.");
                    } else {
                        com.cooldrinks.erp.utils.AlertUtils.showError("Reset Failed",
                                "Could not reset password. Close other POS windows and try Reset_Admin_Password.bat.");
                    }
                }
            });
        });

        Runnable doLogin = () -> {
            String u = txtUsername.getText().trim();
            String p = txtPassword.getText().trim();
            if (u.isEmpty() || p.isEmpty()) {
                lblError.setText("Please enter username and password");
                lblError.setManaged(true);
                lblError.setVisible(true);
                return;
            }
            if (authService.login(u, p)) {
                if ("admin123".equals(p) && !com.cooldrinks.erp.ui.views.ChangePasswordDialog.forceChange(stage)) {
                    authService.logout();
                    lblError.setText("Please set a new password to continue.");
                    lblError.setManaged(true);
                    lblError.setVisible(true);
                    return;
                }
                MainLayout mainLayout = new MainLayout(stage);
                mainLayout.show();
            } else {
                lblError.setText("Wrong username or password.");
                lblError.setManaged(true);
                lblError.setVisible(true);
            }
        };

        btnLogin.setOnAction(e -> doLogin.run());
        txtPassword.setOnAction(e -> doLogin.run());

        javafx.scene.layout.HBox langRow = new javafx.scene.layout.HBox(com.cooldrinks.erp.ui.components.LanguageButton.create());
        langRow.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        card.getChildren().addAll(langRow, headerBox, new Separator(), txtUsername, com.cooldrinks.erp.ui.components.PasswordEye.wrap(txtPassword), lblError, btnLogin, demoHint, forgot);

        StackPane root = new StackPane(card);
        root.setStyle("-fx-background-color: #F8FAFC;");
        root.setPadding(new Insets(40));

        Scene scene = new Scene(root, 1280, 768);
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        stage.setTitle("Annachi Supermarket - Sign In");
        stage.setScene(scene);
        stage.show();
        javafx.application.Platform.runLater(txtPassword::requestFocus);
    }
}
