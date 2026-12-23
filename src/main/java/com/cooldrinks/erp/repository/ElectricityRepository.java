package com.cooldrinks.erp.repository;

import com.cooldrinks.erp.database.DatabaseManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Persistence and Tamil Nadu TNEB range-to-range slab tariff calculator for
 * Morning & Night electricity readings and auto-generated monthly EB bills.
 */
public class ElectricityRepository {
    private static final Logger logger = LoggerFactory.getLogger(ElectricityRepository.class);

    public static class TariffSlab {
        private int id;
        private String tariffType;
        private double fromUnit;
        private double toUnit; // -1 = unlimited above fromUnit
        private double ratePerUnit;
        private double fixedCharge;

        public TariffSlab() {}
        public TariffSlab(int id, String tariffType, double fromUnit, double toUnit, double ratePerUnit, double fixedCharge) {
            this.id = id;
            this.tariffType = tariffType;
            this.fromUnit = fromUnit;
            this.toUnit = toUnit;
            this.ratePerUnit = ratePerUnit;
            this.fixedCharge = fixedCharge;
        }
        public int getId() { return id; }
        public void setId(int id) { this.id = id; }
        public String getTariffType() { return tariffType; }
        public void setTariffType(String tariffType) { this.tariffType = tariffType; }
        public double getFromUnit() { return fromUnit; }
        public void setFromUnit(double fromUnit) { this.fromUnit = fromUnit; }
        public double getToUnit() { return toUnit; }
        public void setToUnit(double toUnit) { this.toUnit = toUnit; }
        public double getRatePerUnit() { return ratePerUnit; }
        public void setRatePerUnit(double ratePerUnit) { this.ratePerUnit = ratePerUnit; }
        public double getFixedCharge() { return fixedCharge; }
        public void setFixedCharge(double fixedCharge) { this.fixedCharge = fixedCharge; }
    }

    public record SlabCalculation(double totalUnits, double energyCost, double fixedCharge,
                                  double totalBill, double effectiveRate, String breakdownText) {}

    public static class DailyReading {
        private int id;
        private String readingDate;
        private double morningStart;
        private double morningEnd;
        private double morningUnits;
        private double eveningStart; // Night start
        private double eveningEnd;   // Night end
        private double eveningUnits; // Night units
        private double totalUnits;
        private double unitRate = 6.50;
        private double totalCost;
        private String notes;

        public int getId() { return id; }
        public void setId(int id) { this.id = id; }
        public String getReadingDate() { return readingDate; }
        public void setReadingDate(String readingDate) { this.readingDate = readingDate; }
        public double getMorningStart() { return morningStart; }
        public void setMorningStart(double morningStart) { this.morningStart = morningStart; }
        public double getMorningEnd() { return morningEnd; }
        public void setMorningEnd(double morningEnd) { this.morningEnd = morningEnd; }
        public double getMorningUnits() { return morningUnits; }
        public void setMorningUnits(double morningUnits) { this.morningUnits = morningUnits; }
        public double getEveningStart() { return eveningStart; }
        public void setEveningStart(double eveningStart) { this.eveningStart = eveningStart; }
        public double getEveningEnd() { return eveningEnd; }
        public void setEveningEnd(double eveningEnd) { this.eveningEnd = eveningEnd; }
        public double getEveningUnits() { return eveningUnits; }
        public void setEveningUnits(double eveningUnits) { this.eveningUnits = eveningUnits; }
        public double getTotalUnits() { return totalUnits; }
        public void setTotalUnits(double totalUnits) { this.totalUnits = totalUnits; }
        public double getUnitRate() { return unitRate; }
        public void setUnitRate(double unitRate) { this.unitRate = unitRate; }
        public double getTotalCost() { return totalCost; }
        public void setTotalCost(double totalCost) { this.totalCost = totalCost; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }

    public static class MonthlyBill {
        private int id;
        private String monthKey;
        private String billMonth;
        private String startDate;
        private String endDate;
        private double startReading;
        private double endReading;
        private double totalUnits;
        private double unitRate = 6.50;
        private double fixedCharge;
        private double totalAmount;
        private String status = "UNPAID";
        private String paidDate;
        private String tariffType = "COMMERCIAL";
        private String slabBreakdown;
        private String notes;

        public int getId() { return id; }
        public void setId(int id) { this.id = id; }
        public String getMonthKey() { return monthKey; }
        public void setMonthKey(String monthKey) { this.monthKey = monthKey; }
        public String getBillMonth() { return billMonth; }
        public void setBillMonth(String billMonth) { this.billMonth = billMonth; }
        public String getStartDate() { return startDate; }
        public void setStartDate(String startDate) { this.startDate = startDate; }
        public String getEndDate() { return endDate; }
        public void setEndDate(String endDate) { this.endDate = endDate; }
        public double getStartReading() { return startReading; }
        public void setStartReading(double startReading) { this.startReading = startReading; }
        public double getEndReading() { return endReading; }
        public void setEndReading(double endReading) { this.endReading = endReading; }
        public double getTotalUnits() { return totalUnits; }
        public void setTotalUnits(double totalUnits) { this.totalUnits = totalUnits; }
        public double getUnitRate() { return unitRate; }
        public void setUnitRate(double unitRate) { this.unitRate = unitRate; }
        public double getFixedCharge() { return fixedCharge; }
        public void setFixedCharge(double fixedCharge) { this.fixedCharge = fixedCharge; }
        public double getTotalAmount() { return totalAmount; }
        public void setTotalAmount(double totalAmount) { this.totalAmount = totalAmount; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getPaidDate() { return paidDate; }
        public void setPaidDate(String paidDate) { this.paidDate = paidDate; }
        public String getTariffType() { return tariffType; }
        public void setTariffType(String tariffType) { this.tariffType = tariffType; }
        public String getSlabBreakdown() { return slabBreakdown; }
        public void setSlabBreakdown(String slabBreakdown) { this.slabBreakdown = slabBreakdown; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }

    public List<TariffSlab> getSlabs(String tariffType) {
        List<TariffSlab> list = new ArrayList<>();
        String type = (tariffType == null || tariffType.isBlank()) ? "COMMERCIAL" : tariffType.toUpperCase();
        String sql = "SELECT * FROM electricity_tariff_slabs WHERE tariff_type = ? ORDER BY from_unit ASC;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, type);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new TariffSlab(
                            rs.getInt("id"),
                            rs.getString("tariff_type"),
                            rs.getDouble("from_unit"),
                            rs.getDouble("to_unit"),
                            rs.getDouble("rate_per_unit"),
                            rs.getDouble("fixed_charge")
                    ));
                }
            }
        } catch (SQLException e) {
            logger.error("Error loading TNEB tariff slabs", e);
        }
        if (list.isEmpty()) {
            if ("DOMESTIC".equals(type)) {
                list.add(new TariffSlab(0, "DOMESTIC", 0, 100, 0.00, 0));
                list.add(new TariffSlab(0, "DOMESTIC", 101, 200, 2.35, 0));
                list.add(new TariffSlab(0, "DOMESTIC", 201, 400, 4.70, 0));
                list.add(new TariffSlab(0, "DOMESTIC", 401, 500, 6.30, 0));
                list.add(new TariffSlab(0, "DOMESTIC", 501, -1, 8.40, 0));
            } else {
                list.add(new TariffSlab(0, "COMMERCIAL", 0, 100, 6.50, 150));
                list.add(new TariffSlab(0, "COMMERCIAL", 101, 500, 9.05, 0));
                list.add(new TariffSlab(0, "COMMERCIAL", 501, -1, 9.95, 0));
            }
        }
        return list;
    }

    public boolean saveSlabs(String tariffType, List<TariffSlab> slabs) {
        String type = tariffType.toUpperCase();
        try {
            DatabaseManager.executeTransaction(conn -> {
                try (PreparedStatement del = conn.prepareStatement("DELETE FROM electricity_tariff_slabs WHERE tariff_type = ?;")) {
                    del.setString(1, type);
                    del.executeUpdate();
                }
                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO electricity_tariff_slabs (tariff_type, from_unit, to_unit, rate_per_unit, fixed_charge) VALUES (?, ?, ?, ?, ?);")) {
                    for (TariffSlab s : slabs) {
                        ins.setString(1, type);
                        ins.setDouble(2, s.getFromUnit());
                        ins.setDouble(3, s.getToUnit());
                        ins.setDouble(4, s.getRatePerUnit());
                        ins.setDouble(5, s.getFixedCharge());
                        ins.addBatch();
                    }
                    ins.executeBatch();
                }
            });
            return true;
        } catch (SQLException e) {
            logger.error("Error saving TNEB tariff slabs", e);
            return false;
        }
    }

    /**
     * Calculates progressive Tamil Nadu TNEB slab billing across configured unit ranges.
     */
    public SlabCalculation calculateTnebBill(double totalUnits, String tariffType) {
        double units = Math.max(0, totalUnits);
        List<TariffSlab> slabs = getSlabs(tariffType);
        double energyCost = 0.0;
        double fixedCharge = 0.0;
        double coveredUpTo = 0.0;
        StringBuilder sb = new StringBuilder();

        for (TariffSlab s : slabs) {
            fixedCharge += Math.max(0, s.getFixedCharge());
            double lower = s.getFromUnit() <= 1 ? 0.0 : (s.getFromUnit() - 1.0);
            double upper = s.getToUnit() < 0 ? Double.POSITIVE_INFINITY : s.getToUnit();
            double start = Math.max(lower, coveredUpTo);
            if (units > start && upper > start) {
                double slice = Math.min(units, upper) - start;
                if (slice > 0) {
                    double sliceCost = slice * s.getRatePerUnit();
                    energyCost += sliceCost;
                    if (sb.length() > 0) sb.append(" | ");
                    String rangeLbl = (s.getToUnit() < 0)
                            ? (fmt(s.getFromUnit()) + "+")
                            : (fmt(s.getFromUnit()) + "-" + fmt(s.getToUnit()));
                    sb.append(String.format(Locale.ENGLISH, "%s: %.1f u × ₹%.2f = ₹%.2f", rangeLbl, slice, s.getRatePerUnit(), sliceCost));
                    coveredUpTo = Math.min(units, upper);
                }
            }
        }
        energyCost = round2(energyCost);
        fixedCharge = round2(fixedCharge);
        double totalBill = units <= 0 ? 0.0 : round2(energyCost + fixedCharge);
        double effRate = units > 0 ? round2(totalBill / units) : 0.0;
        if (fixedCharge > 0 && units > 0) {
            sb.append(String.format(Locale.ENGLISH, " | Fixed: ₹%.2f", fixedCharge));
        }
        return new SlabCalculation(round2(units), energyCost, fixedCharge, totalBill, effRate, sb.toString());
    }

    public boolean saveDailyReading(DailyReading r, String tariffType) {
        recomputeDaily(r);
        SlabCalculation dailyCalc = calculateTnebBill(r.getTotalUnits(), tariffType);
        // Use progressive cost unless custom rate override
        if (r.getTotalUnits() > 0) {
            double avgEnergyRate = dailyCalc.energyCost() / r.getTotalUnits();
            r.setUnitRate(round2(avgEnergyRate));
            r.setTotalCost(dailyCalc.energyCost());
        }
        String sql = """
            INSERT INTO electricity_readings (
                reading_date, morning_start, morning_end, morning_units,
                evening_start, evening_end, evening_units,
                total_units, unit_rate, total_cost, notes
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(reading_date) DO UPDATE SET
                morning_start = excluded.morning_start,
                morning_end = excluded.morning_end,
                morning_units = excluded.morning_units,
                evening_start = excluded.evening_start,
                evening_end = excluded.evening_end,
                evening_units = excluded.evening_units,
                total_units = excluded.total_units,
                unit_rate = excluded.unit_rate,
                total_cost = excluded.total_cost,
                notes = excluded.notes;
        """;
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, r.getReadingDate());
            ps.setDouble(2, r.getMorningStart());
            ps.setDouble(3, r.getMorningEnd());
            ps.setDouble(4, r.getMorningUnits());
            ps.setDouble(5, r.getEveningStart());
            ps.setDouble(6, r.getEveningEnd());
            ps.setDouble(7, r.getEveningUnits());
            ps.setDouble(8, r.getTotalUnits());
            ps.setDouble(9, r.getUnitRate());
            ps.setDouble(10, r.getTotalCost());
            ps.setString(11, r.getNotes());
            boolean ok = ps.executeUpdate() > 0;
            if (ok) {
                autoSyncMonthlyBills(tariffType);
            }
            return ok;
        } catch (SQLException e) {
            logger.error("Error saving daily electricity reading", e);
            return false;
        }
    }

    public static void recomputeDaily(DailyReading r) {
        double mUnits = r.getMorningEnd() > r.getMorningStart() ? (r.getMorningEnd() - r.getMorningStart()) : 0.0;
        double eUnits = r.getEveningEnd() > r.getEveningStart() ? (r.getEveningEnd() - r.getEveningStart()) : 0.0;
        mUnits = round2(mUnits);
        eUnits = round2(eUnits);
        double total = round2(mUnits + eUnits);
        double cost = round2(total * Math.max(0, r.getUnitRate()));
        r.setMorningUnits(mUnits);
        r.setEveningUnits(eUnits);
        r.setTotalUnits(total);
        r.setTotalCost(cost);
    }

    /**
     * Automatically generates / updates Monthly EB Bills from all Morning & Night daily readings,
     * applying Tamil Nadu TNEB range-to-range slab rates automatically.
     */
    public void autoSyncMonthlyBills(String tariffType) {
        String type = (tariffType == null || tariffType.isBlank()) ? "COMMERCIAL" : tariffType.toUpperCase();
        String sql = "SELECT * FROM electricity_readings ORDER BY reading_date ASC, id ASC;";
        Map<String, List<DailyReading>> byMonth = new LinkedHashMap<>();
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                DailyReading r = mapDaily(rs);
                if (r.getReadingDate() != null && r.getReadingDate().length() >= 7) {
                    byMonth.computeIfAbsent(r.getReadingDate().substring(0, 7), k -> new ArrayList<>()).add(r);
                }
            }
        } catch (SQLException e) {
            logger.error("Error grouping daily readings for auto monthly EB", e);
            return;
        }

        if (byMonth.isEmpty()) return;

        for (Map.Entry<String, List<DailyReading>> entry : byMonth.entrySet()) {
            String mk = entry.getKey();
            List<DailyReading> rows = entry.getValue();
            if (rows.isEmpty()) continue;

            String startDate = rows.get(0).getReadingDate();
            String endDate = rows.get(rows.size() - 1).getReadingDate();

            double firstStart = 0;
            for (DailyReading r : rows) {
                if (r.getMorningStart() > 0) { firstStart = r.getMorningStart(); break; }
                if (r.getEveningStart() > 0) { firstStart = r.getEveningStart(); break; }
            }
            double lastEnd = 0;
            for (int i = rows.size() - 1; i >= 0; i--) {
                DailyReading r = rows.get(i);
                if (r.getEveningEnd() > 0) { lastEnd = r.getEveningEnd(); break; }
                if (r.getMorningEnd() > 0) { lastEnd = r.getMorningEnd(); break; }
                if (r.getEveningStart() > 0) { lastEnd = r.getEveningStart(); break; }
            }

            double sumDailyUnits = rows.stream().mapToDouble(DailyReading::getTotalUnits).sum();
            double totalUnits = sumDailyUnits > 0 ? round2(sumDailyUnits) : round2(Math.max(0, lastEnd - firstStart));
            SlabCalculation calc = calculateTnebBill(totalUnits, type);

            String label;
            try {
                label = YearMonth.parse(mk).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH));
            } catch (Exception e) {
                label = mk;
            }

            try (Connection conn = DatabaseManager.getConnection()) {
                int existingId = 0;
                String existingStatus = "UNPAID";
                try (PreparedStatement check = conn.prepareStatement(
                        "SELECT id, status FROM electricity_monthly_bills WHERE month_key = ? OR bill_month = ? LIMIT 1;")) {
                    check.setString(1, mk);
                    check.setString(2, label);
                    try (ResultSet rs = check.executeQuery()) {
                        if (rs.next()) {
                            existingId = rs.getInt("id");
                            existingStatus = rs.getString("status");
                        }
                    }
                }
                if (existingId > 0 && "PAID".equalsIgnoreCase(existingStatus)) {
                    // Already marked PAID — do not overwrite finalized paid bill automatically
                    continue;
                }
                if (existingId > 0) {
                    try (PreparedStatement upd = conn.prepareStatement("""
                            UPDATE electricity_monthly_bills SET
                                month_key = ?, bill_month = ?, start_date = ?, end_date = ?,
                                start_reading = ?, end_reading = ?, total_units = ?,
                                unit_rate = ?, fixed_charge = ?, total_amount = ?,
                                tariff_type = ?, slab_breakdown = ?
                            WHERE id = ?;
                            """)) {
                        upd.setString(1, mk);
                        upd.setString(2, label);
                        upd.setString(3, startDate);
                        upd.setString(4, endDate);
                        upd.setDouble(5, firstStart);
                        upd.setDouble(6, lastEnd);
                        upd.setDouble(7, totalUnits);
                        upd.setDouble(8, calc.effectiveRate());
                        upd.setDouble(9, calc.fixedCharge());
                        upd.setDouble(10, calc.totalBill());
                        upd.setString(11, type);
                        upd.setString(12, calc.breakdownText());
                        upd.setInt(13, existingId);
                        upd.executeUpdate();
                    }
                } else {
                    try (PreparedStatement ins = conn.prepareStatement("""
                            INSERT INTO electricity_monthly_bills (
                                month_key, bill_month, start_date, end_date,
                                start_reading, end_reading, total_units, unit_rate, fixed_charge,
                                total_amount, status, tariff_type, slab_breakdown, notes
                            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'UNPAID', ?, ?, 'Auto-generated from Morning & Night readings');
                            """)) {
                        ins.setString(1, mk);
                        ins.setString(2, label);
                        ins.setString(3, startDate);
                        ins.setString(4, endDate);
                        ins.setDouble(5, firstStart);
                        ins.setDouble(6, lastEnd);
                        ins.setDouble(7, totalUnits);
                        ins.setDouble(8, calc.effectiveRate());
                        ins.setDouble(9, calc.fixedCharge());
                        ins.setDouble(10, calc.totalBill());
                        ins.setString(11, type);
                        ins.setString(12, calc.breakdownText());
                        ins.executeUpdate();
                    }
                }
            } catch (SQLException e) {
                logger.error("Error auto-syncing monthly EB bill for {}", mk, e);
            }
        }
    }

    public boolean markMonthlyBillPaid(int id, String paidDate) {
        String sql = "UPDATE electricity_monthly_bills SET status = 'PAID', paid_date = ? WHERE id = ?;";
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, paidDate);
            ps.setInt(2, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error marking EB bill {} paid", id, e);
            return false;
        }
    }

    public boolean deleteDailyReading(int id, String tariffType) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM electricity_readings WHERE id = ?;")) {
            ps.setInt(1, id);
            boolean ok = ps.executeUpdate() > 0;
            if (ok) autoSyncMonthlyBills(tariffType);
            return ok;
        } catch (SQLException e) {
            logger.error("Error deleting daily reading {}", id, e);
            return false;
        }
    }

    public List<DailyReading> findAllDailyReadings() {
        List<DailyReading> list = new ArrayList<>();
        String sql = "SELECT * FROM electricity_readings ORDER BY reading_date DESC, id DESC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) list.add(mapDaily(rs));
        } catch (SQLException e) {
            logger.error("Error loading daily electricity readings", e);
        }
        return list;
    }

    public double getLatestClosingReading() {
        String sql = "SELECT morning_start, morning_end, evening_start, evening_end FROM electricity_readings ORDER BY reading_date DESC, id DESC LIMIT 1;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            if (rs.next()) {
                double ee = rs.getDouble("evening_end");
                if (ee > 0) return ee;
                double es = rs.getDouble("evening_start");
                if (es > 0) return es;
                double me = rs.getDouble("morning_end");
                if (me > 0) return me;
                return rs.getDouble("morning_start");
            }
        } catch (SQLException e) {
            logger.error("Error reading latest meter closing", e);
        }
        return 0.0;
    }

    public boolean deleteMonthlyBill(int id) {
        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM electricity_monthly_bills WHERE id = ?;")) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            logger.error("Error deleting monthly bill {}", id, e);
            return false;
        }
    }

    public List<MonthlyBill> findAllMonthlyBills() {
        List<MonthlyBill> list = new ArrayList<>();
        String sql = "SELECT * FROM electricity_monthly_bills ORDER BY end_date DESC, id DESC;";
        try (Connection conn = DatabaseManager.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                MonthlyBill b = new MonthlyBill();
                b.setId(rs.getInt("id"));
                b.setMonthKey(rs.getString("month_key"));
                b.setBillMonth(rs.getString("bill_month"));
                b.setStartDate(rs.getString("start_date"));
                b.setEndDate(rs.getString("end_date"));
                b.setStartReading(rs.getDouble("start_reading"));
                b.setEndReading(rs.getDouble("end_reading"));
                b.setTotalUnits(rs.getDouble("total_units"));
                b.setUnitRate(rs.getDouble("unit_rate"));
                b.setFixedCharge(rs.getDouble("fixed_charge"));
                b.setTotalAmount(rs.getDouble("total_amount"));
                b.setStatus(rs.getString("status"));
                b.setPaidDate(rs.getString("paid_date"));
                b.setTariffType(rs.getString("tariff_type"));
                b.setSlabBreakdown(rs.getString("slab_breakdown"));
                b.setNotes(rs.getString("notes"));
                list.add(b);
            }
        } catch (SQLException e) {
            logger.error("Error loading monthly EB bills", e);
        }
        return list;
    }

    private DailyReading mapDaily(ResultSet rs) throws SQLException {
        DailyReading r = new DailyReading();
        r.setId(rs.getInt("id"));
        r.setReadingDate(rs.getString("reading_date"));
        r.setMorningStart(rs.getDouble("morning_start"));
        r.setMorningEnd(rs.getDouble("morning_end"));
        r.setMorningUnits(rs.getDouble("morning_units"));
        r.setEveningStart(rs.getDouble("evening_start"));
        r.setEveningEnd(rs.getDouble("evening_end"));
        r.setEveningUnits(rs.getDouble("evening_units"));
        r.setTotalUnits(rs.getDouble("total_units"));
        r.setUnitRate(rs.getDouble("unit_rate"));
        r.setTotalCost(rs.getDouble("total_cost"));
        r.setNotes(rs.getString("notes"));
        return r;
    }

    private static double round2(double v) { return Math.round(v * 100.0) / 100.0; }
    private static String fmt(double v) { return Math.abs(v - Math.rint(v)) < 0.01 ? String.valueOf((long) Math.rint(v)) : String.valueOf(v); }
}
