package com.cooldrinks.erp.utils;

/** Indian mobile number checks used at billing. */
public final class MobileUtils {
    private MobileUtils() {}

    /** Keeps digits only and drops a leading +91 / 91 / 0, e.g. "+91 98765 43210" -> "9876543210". */
    public static String clean(String raw) {
        if (raw == null) return "";
        String d = raw.replaceAll("\\D", "");
        if (d.length() == 12 && d.startsWith("91")) d = d.substring(2);
        if (d.length() == 11 && d.startsWith("0")) d = d.substring(1);
        return d;
    }

    /** 10 digits, starts with 6-9, and not a dummy like 9999999999. */
    public static boolean isValid(String raw) {
        String d = clean(raw);
        if (!d.matches("[6-9]\\d{9}")) return false;
        return !d.chars().allMatch(ch -> ch == d.charAt(0)) && !d.equals("9876543210") && !d.equals("1234567890");
    }
}
