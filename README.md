# Supermarket POS & Retail Billing Management System

> **Modern, Minimal & High-Speed Retail POS Application**  
> **100% Offline | Built with Java 17 LTS, JavaFX 21 & SQLite**

---

## 📋 Features

- **Fast POS Billing Counter**:
  - Unified smart search bar for barcode scanning, item codes (e.g. `101`, `102`), and live 1-letter product name filtering.
  - One-click **Piece Rate** vs. **Box/Bundle Rate** toggling directly in the billing cart.
  - Multi-lingual display: English and Tamil product names (தமிழ் பெயர்).
  - Inline customer selection & auto-lookup by mobile number with instant walk-in checkout.
  - Dual unit inventory auto-deduction (Pieces and Boxes).
  - Keyboard shortcuts (`F5` Pay, `Enter` to add item, `101b` to bill box directly).
- **Product Management & Visual Catalog**:
  - Stacked form fields for clear and responsive data entry.
  - Image upload support (`PNG`, `JPG`, `WEBP`) with live preview card and table thumbnails.
  - Pack size configuration with automated wholesale box rate calculation.
- **Enterprise Dashboard**:
  - Color-coded KPI cards for Today's Sales, Invoices, Total Products, and Low Stock Alerts.
  - Quick POS action toolbar (`New Bill`, `Add Product`, `Customers`, `Reports`, `Bill History`).
  - Recent sales invoice feed with payment mode badges (`CASH`, `UPI`, `CARD`).
  - Weekly sales bar chart.
- **Customer & Supplier Master**:
  - Full CRUD management with credit limit and balance tracking.
- **Reports & Print Engine**:
  - Thermal receipt printing and A4 invoice generation via OpenPDF.
  - Excel export/import support via Apache POI.

---

## 🛠️ Technology Stack

| Component | Technology |
| :--- | :--- |
| **Language & Runtime** | Java 17 LTS (OpenJDK) |
| **UI Framework** | JavaFX 21 (Controls, Graphics, FXML, Swing) |
| **Local Database** | SQLite 3 (`sqlite-jdbc 3.45.1.0`) with WAL mode |
| **Reports & PDF** | OpenPDF 1.3.39 |
| **Excel Export** | Apache POI 5.2.5 (`.xlsx`) |
| **Barcode Scanner** | ZXing 3.5.3 |
| **Logging** | SLF4J 2.0 + Logback 1.4 |

---

## 🚀 Build & Run Instructions

### 1. Prerequisites
- **JDK 17** or later.
- **Apache Maven 3.8+**.

### 2. Build Shaded Jar
```cmd
mvn clean package -DskipTests
```

### 3. Launch Application
Double-click `Run_Supermarket_POS.bat` or run:
```cmd
java -jar target/cooldrinks-erp-1.0.0.jar
```
