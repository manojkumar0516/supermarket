package com.cooldrinks.erp.ui.views;

import com.cooldrinks.erp.model.DeliveryChallan;
import com.cooldrinks.erp.model.Route;
import com.cooldrinks.erp.model.Salesman;
import com.cooldrinks.erp.model.Vehicle;
import com.cooldrinks.erp.repository.RouteRepository;
import com.cooldrinks.erp.utils.FormatUtils;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

public class RouteDeliveryView {
    private final RouteRepository routeRepository = new RouteRepository();

    public Node getView() {
        VBox root = new VBox(15);
        root.setPadding(new Insets(10));

        TabPane tabPane = new TabPane();
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        // Tab 1: Delivery Challans
        Tab tabChallan = new Tab("Delivery Challans");
        tabChallan.setClosable(false);
        TableView<DeliveryChallan> tableChallan = new TableView<>();
        TableColumn<DeliveryChallan, String> cNo = new TableColumn<>("Challan No");
        cNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getChallanNo()));
        TableColumn<DeliveryChallan, String> cDate = new TableColumn<>("Date");
        cDate.setCellValueFactory(cell -> new SimpleStringProperty(FormatUtils.formatDate(cell.getValue().getDate())));
        TableColumn<DeliveryChallan, String> cCust = new TableColumn<>("Customer Name");
        cCust.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCustomerName()));
        cCust.setPrefWidth(200);
        TableColumn<DeliveryChallan, String> cSalesman = new TableColumn<>("Salesman");
        cSalesman.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getSalesmanName()));
        TableColumn<DeliveryChallan, String> cVeh = new TableColumn<>("Vehicle");
        cVeh.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVehicleNo()));
        TableColumn<DeliveryChallan, String> cStat = new TableColumn<>("Status");
        cStat.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus()));

        tableChallan.getColumns().addAll(java.util.List.of(cNo, cDate, cCust, cSalesman, cVeh, cStat));
        tableChallan.getItems().setAll(routeRepository.findAllDeliveryChallans());
        tabChallan.setContent(tableChallan);

        // Tab 2: Routes
        Tab tabRoutes = new Tab("Route Master");
        tabRoutes.setClosable(false);
        TableView<Route> tableRoutes = new TableView<>();
        TableColumn<Route, String> rName = new TableColumn<>("Route Name");
        rName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        rName.setPrefWidth(220);
        TableColumn<Route, String> rArea = new TableColumn<>("Area / Coverage");
        rArea.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getArea()));
        rArea.setPrefWidth(250);
        TableColumn<Route, String> rSalesman = new TableColumn<>("Assigned Salesman");
        rSalesman.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getSalesmanName()));
        TableColumn<Route, String> rVeh = new TableColumn<>("Assigned Vehicle");
        rVeh.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVehicleNo()));

        tableRoutes.getColumns().addAll(java.util.List.of(rName, rArea, rSalesman, rVeh));
        tableRoutes.getItems().setAll(routeRepository.findAllRoutes());
        tabRoutes.setContent(tableRoutes);

        // Tab 3: Salesmen
        Tab tabSalesmen = new Tab("Salesmen Roster");
        tabSalesmen.setClosable(false);
        TableView<Salesman> tableSalesmen = new TableView<>();
        TableColumn<Salesman, String> smName = new TableColumn<>("Salesman Name");
        smName.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getName()));
        smName.setPrefWidth(200);
        TableColumn<Salesman, String> smMobile = new TableColumn<>("Mobile No");
        smMobile.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getMobile()));
        TableColumn<Salesman, String> smRoute = new TableColumn<>("Assigned Route");
        smRoute.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getRouteName()));
        TableColumn<Salesman, String> smComm = new TableColumn<>("Commission %");
        smComm.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCommissionPercent() + "%"));

        tableSalesmen.getColumns().addAll(java.util.List.of(smName, smMobile, smRoute, smComm));
        tableSalesmen.getItems().setAll(routeRepository.findAllSalesmen());
        tabSalesmen.setContent(tableSalesmen);

        // Tab 4: Vehicles
        Tab tabVehicles = new Tab("Delivery Vehicles");
        tabVehicles.setClosable(false);
        TableView<Vehicle> tableVehicles = new TableView<>();
        TableColumn<Vehicle, String> vNo = new TableColumn<>("Vehicle Number");
        vNo.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVehicleNumber()));
        TableColumn<Vehicle, String> vType = new TableColumn<>("Vehicle Type");
        vType.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getVehicleType()));
        TableColumn<Vehicle, String> vDriver = new TableColumn<>("Driver Name");
        vDriver.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDriverName()));
        TableColumn<Vehicle, String> vCap = new TableColumn<>("Capacity");
        vCap.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getCapacity()));

        tableVehicles.getColumns().addAll(java.util.List.of(vNo, vType, vDriver, vCap));
        tableVehicles.getItems().setAll(routeRepository.findAllVehicles());
        tabVehicles.setContent(tableVehicles);

        tabPane.getTabs().addAll(tabChallan, tabRoutes, tabSalesmen, tabVehicles);

        root.getChildren().add(tabPane);
        return root;
    }
}
