package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.DeliveryChallan;
import com.cooldrinks.erp.model.Route;
import com.cooldrinks.erp.model.Salesman;
import com.cooldrinks.erp.model.Vehicle;
import com.cooldrinks.erp.repository.RouteRepository;
import com.cooldrinks.erp.ui.components.DataTable;
import com.cooldrinks.erp.ui.components.PageHeader;
import com.cooldrinks.erp.ui.components.StatusBadge;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.List;

public class RouteDeliveryView {
    private final RouteRepository routeRepository = new RouteRepository();

    public Node getView() {
        VBox root = new VBox(16);
        root.getStyleClass().add("page-container");

        PageHeader header = new PageHeader(
                "Delivery Routes & Fleet",
                "View delivery challans, routes, salesmen roster, and vehicles");

        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabPane.getStyleClass().add("surface-card");
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        // Tab 1: Delivery Challans
        DataTable<DeliveryChallan> dtChallan = new DataTable<DeliveryChallan>().setEntityName("challans");
        dtChallan.setEmpty("truck", "No delivery challans", "No delivery challans recorded yet.");
        TableColumn<DeliveryChallan, String> cNo = new TableColumn<>("Challan No");
        cNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getChallanNo()));
        cNo.setPrefWidth(130);
        cNo.setStyle("-fx-font-weight: 700; -fx-text-fill: #2563EB;");
        TableColumn<DeliveryChallan, String> cDate = new TableColumn<>("Date");
        cDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getDate())));
        cDate.setPrefWidth(110);
        TableColumn<DeliveryChallan, String> cCust = new TableColumn<>("Customer Name");
        cCust.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCustomerName()));
        cCust.setPrefWidth(220);
        TableColumn<DeliveryChallan, String> cSalesman = new TableColumn<>("Salesman");
        cSalesman.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getSalesmanName()));
        cSalesman.setPrefWidth(150);
        TableColumn<DeliveryChallan, String> cVeh = new TableColumn<>("Vehicle");
        cVeh.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVehicleNo()));
        cVeh.setPrefWidth(130);
        TableColumn<DeliveryChallan, String> cStat = DataTable.badgeColumn(
                "Status",
                120,
                dc -> dc.getStatus() != null && !dc.getStatus().isBlank() ? dc.getStatus().toUpperCase() : "ACTIVE",
                dc -> "DELIVERED".equalsIgnoreCase(dc.getStatus()) ? StatusBadge.Tone.SUCCESS : StatusBadge.Tone.INFO);
        dtChallan.getTable().getColumns().addAll(List.of(cNo, cDate, cCust, cSalesman, cVeh, cStat));
        dtChallan.setItems(routeRepository.findAllDeliveryChallans());
        Tab tabChallan = new Tab("Delivery Challans", wrapPad(dtChallan));

        // Tab 2: Routes
        DataTable<Route> dtRoutes = new DataTable<Route>().setEntityName("routes");
        dtRoutes.setEmpty("truck", "No routes", "No delivery routes configured yet.");
        TableColumn<Route, String> rName = new TableColumn<>("Route Name");
        rName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        rName.setPrefWidth(220);
        rName.setStyle("-fx-font-weight: 700;");
        TableColumn<Route, String> rArea = new TableColumn<>("Area / Coverage");
        rArea.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getArea()));
        rArea.setPrefWidth(260);
        TableColumn<Route, String> rSalesman = new TableColumn<>("Assigned Salesman");
        rSalesman.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getSalesmanName()));
        rSalesman.setPrefWidth(160);
        TableColumn<Route, String> rVeh = new TableColumn<>("Assigned Vehicle");
        rVeh.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVehicleNo()));
        rVeh.setPrefWidth(150);
        dtRoutes.getTable().getColumns().addAll(List.of(rName, rArea, rSalesman, rVeh));
        dtRoutes.setItems(routeRepository.findAllRoutes());
        Tab tabRoutes = new Tab("Route Master", wrapPad(dtRoutes));

        // Tab 3: Salesmen
        DataTable<Salesman> dtSalesmen = new DataTable<Salesman>().setEntityName("salesmen");
        dtSalesmen.setEmpty("users", "No salesmen", "No salesmen registered yet.");
        TableColumn<Salesman, String> smName = new TableColumn<>("Salesman Name");
        smName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        smName.setPrefWidth(220);
        smName.setStyle("-fx-font-weight: 700;");
        TableColumn<Salesman, String> smMobile = new TableColumn<>("Mobile No");
        smMobile.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getMobile()));
        smMobile.setPrefWidth(140);
        TableColumn<Salesman, String> smRoute = new TableColumn<>("Assigned Route");
        smRoute.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getRouteName()));
        smRoute.setPrefWidth(200);
        TableColumn<Salesman, String> smComm = new TableColumn<>("Commission %");
        smComm.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCommissionPercent() + "%"));
        smComm.setPrefWidth(120);
        smComm.setStyle("-fx-alignment: CENTER-RIGHT;");
        dtSalesmen.getTable().getColumns().addAll(List.of(smName, smMobile, smRoute, smComm));
        dtSalesmen.setItems(routeRepository.findAllSalesmen());
        Tab tabSalesmen = new Tab("Salesmen Roster", wrapPad(dtSalesmen));

        // Tab 4: Vehicles
        DataTable<Vehicle> dtVehicles = new DataTable<Vehicle>().setEntityName("vehicles");
        dtVehicles.setEmpty("truck", "No vehicles", "No delivery vehicles registered yet.");
        TableColumn<Vehicle, String> vNo = new TableColumn<>("Vehicle Number");
        vNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVehicleNumber()));
        vNo.setPrefWidth(170);
        vNo.setStyle("-fx-font-weight: 700;");
        TableColumn<Vehicle, String> vType = new TableColumn<>("Vehicle Type");
        vType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVehicleType()));
        vType.setPrefWidth(160);
        TableColumn<Vehicle, String> vDriver = new TableColumn<>("Driver Name");
        vDriver.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDriverName()));
        vDriver.setPrefWidth(200);
        TableColumn<Vehicle, String> vCap = new TableColumn<>("Capacity");
        vCap.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCapacity()));
        vCap.setPrefWidth(140);
        dtVehicles.getTable().getColumns().addAll(List.of(vNo, vType, vDriver, vCap));
        dtVehicles.setItems(routeRepository.findAllVehicles());
        Tab tabVehicles = new Tab("Delivery Vehicles", wrapPad(dtVehicles));

        tabPane.getTabs().addAll(tabChallan, tabRoutes, tabSalesmen, tabVehicles);
        root.getChildren().addAll(header, tabPane);
        return root;
    }

    private VBox wrapPad(DataTable<?> dt) {
        VBox box = new VBox(dt);
        box.setPadding(new javafx.geometry.Insets(14));
        VBox.setVgrow(dt, Priority.ALWAYS);
        return box;
    }
}
