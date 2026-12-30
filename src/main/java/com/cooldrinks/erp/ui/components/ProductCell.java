package com.cooldrinks.erp.ui.components;

import com.cooldrinks.erp.model.Product;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.io.File;

/**
 * One product row in a suggestion list: code badge, picture, English + Tamil name,
 * tags, stock, and piece / box price. Styled from styles.css (product-cell-*).
 */
public class ProductCell extends ListCell<Product> {
    private final boolean showImage;

    public ProductCell(boolean showImage) {
        this.showImage = showImage;
    }

    @Override
    protected void updateItem(Product item, boolean empty) {
        super.updateItem(item, empty);
        if (empty || item == null) {
            setText(null);
            setGraphic(null);
            return;
        }
        setText(null);
        setGraphic(build(item, showImage));
    }

    public static HBox build(Product item, boolean showImage) {
        return build(item, showImage, false);
    }

    public static HBox build(Product item, boolean showImage, boolean wholesaleMode) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("product-cell");

        Label code = new Label(item.getCode());
        code.getStyleClass().add("product-cell-code");
        row.getChildren().add(code);

        if (showImage) {
            ImageView thumb = thumbnail(item, 34);
            if (thumb != null) row.getChildren().add(thumb);
        }

        VBox info = new VBox(1);
        Label name = new Label(item.getName());
        name.getStyleClass().add("product-cell-name");
        info.getChildren().add(name);
        if (item.getNameTamil() != null && !item.getNameTamil().isBlank()) {
            Label ta = new Label(item.getNameTamil());
            ta.getStyleClass().add("product-cell-tamil");
            info.getChildren().add(ta);
        }
        int pack = item.getPackSize() > 0 ? item.getPackSize() : 1;
        String metaText = "Stock: " + item.getCurrentStock() + " pc" + (pack > 1 ? "   •   1 Box=" + pack + " pc" : "");
        if (item.getTags() != null && !item.getTags().isBlank()) metaText += "   #" + item.getTags().replace(" ", " #");
        Label meta = new Label(metaText);
        meta.getStyleClass().add(item.getCurrentStock() <= item.getMinStock() ? "product-cell-meta-low" : "product-cell-meta");
        info.getChildren().add(meta);

        // Names shrink with "..." so price and buttons always stay visible
        info.setMinWidth(0);
        HBox.setHgrow(info, Priority.ALWAYS);
        info.setMaxWidth(Double.MAX_VALUE);
        for (javafx.scene.Node n : info.getChildren()) ((Label) n).setMinWidth(0);
        code.setMinWidth(Region.USE_PREF_SIZE);

        VBox prices = new VBox(1);
        prices.setAlignment(Pos.CENTER_RIGHT);
        if (wholesaleMode && item.getWholesaleRate() > 0) {
            Label ws = new Label("WS ₹" + FormatUtils.formatTwoDecimals(item.getWholesaleRate()));
            ws.getStyleClass().add("product-cell-ws-price");
            prices.getChildren().add(ws);

            Label pc = new Label("Retail ₹" + FormatUtils.formatTwoDecimals(item.getSellingRate()));
            pc.getStyleClass().add("product-cell-meta");
            prices.getChildren().add(pc);
        } else {
            Label pc = new Label("₹" + FormatUtils.formatTwoDecimals(item.getSellingRate()));
            pc.getStyleClass().add("product-cell-price");
            prices.getChildren().add(pc);
            if (item.getWholesaleRate() > 0) {
                Label ws = new Label("WS ₹" + FormatUtils.formatTwoDecimals(item.getWholesaleRate()));
                ws.getStyleClass().add("product-cell-ws-tag");
                prices.getChildren().add(ws);
            }
        }
        if (item.getPackSize() > 1 && item.getBoxSellingPrice() > 0) {
            Label box = new Label("Box(" + item.getPackSize() + ") ₹" + String.format("%,.0f", item.getBoxSellingPrice()));
            box.setTooltip(new javafx.scene.control.Tooltip("1 Box = " + item.getPackSize() + " pcs = " + FormatUtils.formatCurrency(item.getBoxSellingPrice())));
            box.getStyleClass().add("product-cell-box-price");
            prices.getChildren().add(box);
        }

        prices.setMinWidth(Region.USE_PREF_SIZE);
        row.getChildren().addAll(info, prices);
        return row;
    }

    private static final java.util.Map<String, Image> IMAGE_CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    public static ImageView thumbnail(Product item, double size) {
        if (item == null || item.getImagePath() == null || item.getImagePath().isBlank()) return null;
        try {
            File f = new File(item.getImagePath().trim());
            if (!f.exists()) {
                // Fallback to app images directory by filename (handles moved/cross-OS Windows<->Mac paths)
                String raw = item.getImagePath().trim().replace("\\", "/");
                String baseName = raw.substring(raw.lastIndexOf('/') + 1);
                File inAppDir = new File(com.cooldrinks.erp.config.AppConfig.getImagesDirectory(), baseName);
                if (inAppDir.exists()) f = inAppDir;
                else return null;
            }
            String key = f.getAbsolutePath() + "@" + (int) size;
            Image img = IMAGE_CACHE.get(key);
            if (img == null) {
                img = new Image(f.toURI().toString(), size, size, true, true, true);
                if (img.isError()) return null;
                if (IMAGE_CACHE.size() > 200) IMAGE_CACHE.clear();
                IMAGE_CACHE.put(key, img);
            }
            ImageView iv = new ImageView(img);
            iv.setFitWidth(size);
            iv.setFitHeight(size);
            iv.setPreserveRatio(true);
            return iv;
        } catch (Exception e) {
            return null;
        }
    }
}
