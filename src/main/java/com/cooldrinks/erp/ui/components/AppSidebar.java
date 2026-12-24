package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.config.AppConfig;
import com.cooldrinks.erp.model.User;
import com.cooldrinks.erp.service.AuthenticationService;
import com.cooldrinks.erp.ui.IconFactory;
import com.cooldrinks.erp.ui.TextSize;
import com.cooldrinks.erp.ui.design.DesignTokens;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Modern Light collapsible Enterprise Blue sidebar with organized module groups:
 * OVERVIEW, SALES, INVENTORY, BUSINESS, FINANCE, SYSTEM.
 */
public class AppSidebar extends VBox {
    private final VBox menuBox = new VBox(2);
    private final List<Label> sectionLabels = new ArrayList<>();
    private final Map<String, Button> navButtons = new LinkedHashMap<>();
    private final VBox userCard = new VBox(2);
    private final Label lblBrandTitle = new Label("ANNACHI");
    private final Label lblBrandBadge = new Label("POS");
    private final Button btnSignOut = new Button("Sign Out");

    private Button selectedButton;
    private boolean collapsed = false;

    public AppSidebar(Runnable onLogout) {
        getStyleClass().addAll("app-sidebar", TextSize.SKIP_CLASS);
        setPrefWidth(DesignTokens.SIDEBAR_EXPANDED_W);
        setMinWidth(DesignTokens.SIDEBAR_EXPANDED_W);

        // Brand Header
        ImageView sideLogo = AppConfig.createLogoView(null, 28, 28);
        lblBrandTitle.getStyleClass().addAll("app-sidebar-title", "no-translate");
        lblBrandBadge.getStyleClass().addAll("app-sidebar-subtitle", "no-translate");
        HBox brandRow = new HBox(8);
        brandRow.setAlignment(Pos.CENTER_LEFT);
        if (sideLogo != null) brandRow.getChildren().add(sideLogo);
        brandRow.getChildren().addAll(lblBrandTitle, lblBrandBadge);
        HBox brandBox = new HBox(brandRow);
        brandBox.getStyleClass().add("app-sidebar-brand");

        // Scrollable Menu
        menuBox.setPadding(new Insets(8, 10, 12, 10));
        ScrollPane scroll = new ScrollPane(menuBox);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("app-sidebar-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        // Footer: User card + Sign Out
        User cur = AuthenticationService.getCurrentUser();
        String uName = cur != null ? cur.getFullName() : "Cashier";
        String uRole = cur != null ? cur.getRole() : "CASHIER";
        Label lblUser = new Label(uName);
        lblUser.getStyleClass().add("app-sidebar-user-name");
        Label lblRole = new Label(uRole);
        lblRole.getStyleClass().add("app-sidebar-user-role");
        userCard.getStyleClass().add("app-sidebar-user-card");
        userCard.getChildren().addAll(lblUser, lblRole);

        btnSignOut.setGraphic(IconFactory.createSidebarIcon("logout", DesignTokens.SIDEBAR_TEXT));
        btnSignOut.setMaxWidth(Double.MAX_VALUE);
        btnSignOut.getStyleClass().add("app-sidebar-signout");
        btnSignOut.setOnAction(e -> { if (onLogout != null) onLogout.run(); });

        VBox footer = new VBox(8, userCard, btnSignOut);
        footer.getStyleClass().add("app-sidebar-footer");

        getChildren().addAll(brandBox, scroll, footer);
    }

    public void addSection(String title) {
        Label lbl = new Label(title);
        lbl.getStyleClass().add("app-sidebar-section");
        sectionLabels.add(lbl);
        menuBox.getChildren().add(lbl);
    }

    public Button addItem(String key, String label, String iconName, Runnable action) {
        Button btn = new Button(label);
        btn.setGraphic(IconFactory.createSidebarIcon(iconName, DesignTokens.SIDEBAR_TEXT));
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.getStyleClass().add("app-nav-item");
        btn.setUserData(label);
        btn.getProperties().put("iconName", iconName);
        btn.setOnAction(e -> {
            setActive(key);
            if (action != null) action.run();
        });
        navButtons.put(key, btn);
        menuBox.getChildren().add(btn);
        return btn;
    }

    public void setActive(String key) {
        Button btn = navButtons.get(key);
        if (btn == null) return;
        if (selectedButton != null) {
            selectedButton.getStyleClass().remove("active");
            String prevIcon = (String) selectedButton.getProperties().get("iconName");
            if (prevIcon != null) {
                selectedButton.setGraphic(IconFactory.createSidebarIcon(prevIcon, DesignTokens.SIDEBAR_TEXT));
            }
        }
        btn.getStyleClass().add("active");
        String activeIcon = (String) btn.getProperties().get("iconName");
        if (activeIcon != null) {
            btn.setGraphic(IconFactory.createSidebarIcon(activeIcon, DesignTokens.SIDEBAR_ACTIVE_TEXT));
        }
        selectedButton = btn;
    }

    public void setCollapsed(boolean collapse) {
        this.collapsed = collapse;
        double targetW = collapse ? DesignTokens.SIDEBAR_COLLAPSED_W : DesignTokens.SIDEBAR_EXPANDED_W;
        setPrefWidth(targetW);
        setMinWidth(targetW);
        setMaxWidth(targetW);

        lblBrandTitle.setVisible(!collapse);
        lblBrandTitle.setManaged(!collapse);
        lblBrandBadge.setVisible(!collapse);
        lblBrandBadge.setManaged(!collapse);
        userCard.setVisible(!collapse);
        userCard.setManaged(!collapse);

        for (Label sl : sectionLabels) {
            sl.setVisible(!collapse);
            sl.setManaged(!collapse);
        }
        for (Button b : navButtons.values()) {
            String title = (String) b.getUserData();
            b.setText(collapse ? "" : title);
            b.setTooltip(collapse ? new Tooltip(title) : null);
            b.setAlignment(collapse ? Pos.CENTER : Pos.CENTER_LEFT);
        }
        btnSignOut.setText(collapse ? "" : "Sign Out");
        btnSignOut.setTooltip(collapse ? new Tooltip("Sign Out") : null);
        btnSignOut.setAlignment(collapse ? Pos.CENTER : Pos.CENTER_LEFT);
    }

    public boolean isCollapsed() { return collapsed; }
}
