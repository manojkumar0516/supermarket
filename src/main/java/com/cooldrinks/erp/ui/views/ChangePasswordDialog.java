package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.User;
import com.cooldrinks.erp.repository.UserRepository;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.components.AppDialog;
import com.cooldrinks.erp.ui.components.FormField;
import com.cooldrinks.erp.ui.components.PasswordEye;
import com.cooldrinks.erp.utils.PasswordUtils;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;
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

        AppDialog dialog = new AppDialog(
                owner,
                askCurrent ? "Change Password" : "Set a New Password",
                askCurrent
                        ? "Update the account password for " + user.getUsername() + "."
                        : "You signed in with the default password (admin123). Please set your own password.",
                AppDialog.Size.SMALL
        );

        PasswordField p0 = new PasswordField();
        p0.setPromptText("Enter current password");
        FormField fCurrent = new FormField("Current Password", true, PasswordEye.wrap(p0));

        PasswordField p1 = new PasswordField();
        p1.setPromptText("At least 6 characters");
        FormField fNew = new FormField("New Password", true, PasswordEye.wrap(p1));

        PasswordField p2 = new PasswordField();
        p2.setPromptText("Re-enter new password");
        FormField fConfirm = new FormField("Confirm New Password", true, PasswordEye.wrap(p2));

        VBox content = new VBox(12);
        if (askCurrent) content.getChildren().add(fCurrent);
        content.getChildren().addAll(fNew, fConfirm);
        dialog.setContent(content);

        Runnable doSave = () -> {
            fCurrent.clearError();
            fNew.clearError();
            fConfirm.clearError();
            String a = p1.getText();
            String b = p2.getText();

            if (askCurrent) {
                User fresh = new UserRepository().findByUsername(user.getUsername()).orElse(user);
                if (!PasswordUtils.verifyPassword(p0.getText(), fresh.getPasswordHash())) {
                    fCurrent.setError("Current password is incorrect.");
                    p0.requestFocus();
                    return;
                }
            }
            if (a.length() < 6) {
                fNew.setError("Password must be at least 6 characters.");
                p1.requestFocus();
                return;
            }
            if ("admin123".equals(a)) {
                fNew.setError("Please choose a stronger password than admin123.");
                p1.requestFocus();
                return;
            }
            if (!a.equals(b)) {
                fConfirm.setError("The two new passwords do not match.");
                p2.requestFocus();
                return;
            }
            if (new UserRepository().updatePassword(user.getId(), PasswordUtils.hashPassword(a))) {
                saved[0] = true;
                dialog.closeForce();
            } else {
                fConfirm.setError("Could not save the new password.");
            }
        };

        p2.setOnAction(e -> doSave.run());
        dialog.getFooter().addCancel("Cancel", dialog::closeForce);
        Button btnSave = dialog.getFooter().addPrimary("Save Password", doSave);
        btnSave.setDefaultButton(true);

        Platform.runLater((askCurrent ? p0 : p1)::requestFocus);
        dialog.showAndWait();
        return saved[0];
    }
}
