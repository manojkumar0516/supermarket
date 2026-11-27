package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.MainLayout;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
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

        Label brandIcon = new Label("🛒");
        brandIcon.setStyle("-fx-font-size: 38px;");

        Label titleLabel = new Label("SUPERMARKET POS");
        titleLabel.setStyle("-fx-font-size: 22px; -fx-font-weight: 800; -fx-text-fill: #0F172A;");

        Label subTitle = new Label("RETAIL BILLING & INVENTORY MANAGEMENT");
        subTitle.setStyle("-fx-font-size: 10px; -fx-font-weight: 700; -fx-text-fill: #2563EB; -fx-letter-spacing: 0.5px;");

        VBox headerBox = new VBox(4, brandIcon, titleLabel, subTitle);
        headerBox.setAlignment(Pos.CENTER);

        // Inputs
        TextField txtUsername = new TextField("admin");
        txtUsername.setPromptText("Username");
        txtUsername.setStyle("-fx-padding: 10px 14px; -fx-font-size: 14px; -fx-border-color: #CBD5E1; -fx-border-radius: 6px;");

        PasswordField txtPassword = new PasswordField();
        txtPassword.setText("admin123");
        txtPassword.setPromptText("Password");
        txtPassword.setStyle("-fx-padding: 10px 14px; -fx-font-size: 14px; -fx-border-color: #CBD5E1; -fx-border-radius: 6px;");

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

        Label demoHint = new Label("Demo Credentials: admin / admin123");
        demoHint.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");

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
                MainLayout mainLayout = new MainLayout(stage);
                mainLayout.show();
            } else {
                lblError.setText("Invalid credentials. Try admin / admin123");
                lblError.setManaged(true);
                lblError.setVisible(true);
            }
        };

        btnLogin.setOnAction(e -> doLogin.run());
        txtPassword.setOnAction(e -> doLogin.run());

        card.getChildren().addAll(headerBox, new Separator(), txtUsername, txtPassword, lblError, btnLogin, demoHint);

        StackPane root = new StackPane(card);
        root.setStyle("-fx-background-color: #F8FAFC;");
        root.setPadding(new Insets(40));

        Scene scene = new Scene(root, 1280, 768);
        try {
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}

        stage.setTitle("MALLIKA AGENCY - Sign In");
        stage.setScene(scene);
        stage.show();
    }
}
