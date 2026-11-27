package com.cooldrinks.erp.model;

public class LedgerEntry {
    private int id;
    private int entityId;
    private String date;
    private String particular;
    private String voucherType;
    private String voucherNo;
    private double debit;
    private double credit;
    private double balance;

    public LedgerEntry() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getEntityId() { return entityId; }
    public void setEntityId(int entityId) { this.entityId = entityId; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public String getParticular() { return particular; }
    public void setParticular(String particular) { this.particular = particular; }

    public String getVoucherType() { return voucherType; }
    public void setVoucherType(String voucherType) { this.voucherType = voucherType; }

    public String getVoucherNo() { return voucherNo; }
    public void setVoucherNo(String voucherNo) { this.voucherNo = voucherNo; }

    public double getDebit() { return debit; }
    public void setDebit(double debit) { this.debit = debit; }

    public double getCredit() { return credit; }
    public void setCredit(double credit) { this.credit = credit; }

    public double getBalance() { return balance; }
    public void setBalance(double balance) { this.balance = balance; }
}
