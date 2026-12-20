package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.User;
import com.cooldrinks.erp.repository.UserRepository;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.components.PasswordEye;
import com.cooldrinks.erp.utils.PasswordUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/** Set a new password: forced after signing in with the default password, or any time from the user menu. */
public class ChangePasswordDialog {

    /** After signing in with admin123. Returns true if a new password was saved. */
    public static boolean forceChange(Window owner) {
        return show(owner, false);
    }

    /** "Change Password" from the user menu: asks for the current password first. */
    public static boolean change(Window owner) {
        return show(owner, true);
    }

    private static boolean show(Window owner, boolean askCurrent) {
        User user = AuthenticationService.getCurrentUser();
        if (user == null) return false;
        final boolean[] saved = {false};

        Stage stage = new Stage();
        stage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) stage.initOwner(owner);
        stage.setTitle(askCurrent ? "Change Password" : "Set a New Password");

        Label info = new Label(askCurrent
                ? "Change the password for " + user.getUsername() + "."
                : "You are using the default password (admin123).\nAnyone could sign in with it. Please set your own password.");
        info.setWrapText(true);
        PasswordField p0 = new PasswordField();
        p0.setPromptText("Current password");
        PasswordField p1 = new PasswordField();
        p1.setPromptText("New password (at least 6 characters)");
        PasswordField p2 = new PasswordField();
        p2.setPromptText("Type the new password again");
        Label err = new Label();
        err.setWrapText(true);
        err.setStyle("-fx-text-fill: #DC2626; -fx-font-weight: 700;");

        Button save = new Button("Save Password");
        save.getStyleClass().add("btn-primary");
        save.setDefaultButton(true);
        save.setOnAction(e -> {
            String a = p1.getText(), b = p2.getText();
            if (askCurrent) {
                User fresh = new UserRepository().findByUsername(user.getUsername()).orElse(user);
                if (!PasswordUtils.verifyPassword(p0.getText(), fresh.getPasswordHash())) {
                    err.setText("Current password is wrong."); return;
                }
            }
            if (a.length() < 6) { err.setText("Password must be at least 6 characters."); return; }
            if (!a.equals(b)) { err.setText("The two new passwords do not match."); return; }
            if ("admin123".equals(a)) { err.setText("Please choose a different password."); return; }
            if (new UserRepository().updatePassword(user.getId(), PasswordUtils.hashPassword(a))) {
                saved[0] = true;
                stage.close();
            } else {
                err.setText("Could not save the password.");
            }
        });
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("btn-subtle");
        cancel.setOnAction(e -> stage.close());
        HBox buttons = new HBox(10, cancel, save);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        VBox root = new VBox(10, info);
        if (askCurrent) root.getChildren().add(PasswordEye.wrap(p0));
        root.getChildren().addAll(PasswordEye.wrap(p1), PasswordEye.wrap(p2), err, buttons);
        root.setPadding(new Insets(20));
        root.getStyleClass().add("dialog-body");
        Scene scene = new Scene(root, 460, askCurrent ? 340 : 300);
        try {
            scene.getStylesheets().add(ChangePasswordDialog.class.getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignored) {}
        stage.setScene(scene);
        stage.showAndWait();
        return saved[0];
    }
}
