package com.cooldrinks.erp.utils;

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public class FormatUtils {
    private static final DecimalFormat CURRENCY_FORMATter = new DecimalFormat("#,##,##0.00");
    private static final DateTimeFormatter DISPLAY_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd-MMM-yyyy");

    public static String formatCurrency(double amount) {
        return "₹ " + CURRENCY_FORMATter.format(amount);
    }

    public static String formatTwoDecimals(double amount) {
        return String.format("%.2f", amount);
    }


    public static String formatInteger(int number) {
        return String.format("%,d", number);
    }

    public static String formatDate(String isoDateStr) {
        if (isoDateStr == null || isoDateStr.trim().isEmpty()) return "";
        try {
            LocalDate date = LocalDate.parse(isoDateStr);
            return date.format(DISPLAY_DATE_FORMATTER);
        } catch (Exception e) {
            return isoDateStr;
        }
    }

    public static String convertAmountToWords(double amount) {
        long rupees = (long) Math.floor(amount);
        long paise = Math.round((amount - rupees) * 100);

        String words = convertNumberToWords(rupees) + " Rupees";
        if (paise > 0) {
            words += " and " + convertNumberToWords(paise) + " Paise";
        }
        return words + " Only";
    }

    private static String convertNumberToWords(long n) {
        if (n == 0) return "Zero";
        String[] units = {"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
                "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
        String[] tens = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};

        if (n < 20) return units[(int) n];
        if (n < 100) return tens[(int) n / 10] + ((n % 10 != 0) ? " " + units[(int) n % 10] : "");
        if (n < 1000) return units[(int) n / 100] + " Hundred" + ((n % 100 != 0) ? " " + convertNumberToWords(n % 100) : "");
        if (n < 100000) return convertNumberToWords(n / 1000) + " Thousand" + ((n % 1000 != 0) ? " " + convertNumberToWords(n % 1000) : "");
        if (n < 10000000) return convertNumberToWords(n / 100000) + " Lakh" + ((n % 100000 != 0) ? " " + convertNumberToWords(n % 100000) : "");
        return convertNumberToWords(n / 10000000) + " Crore" + ((n % 10000000 != 0) ? " " + convertNumberToWords(n % 10000000) : "");
    }
}
