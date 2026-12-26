package com.spew.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Money utilities storing all amounts as whole paise (1 rupee = 100 paise)
 * to avoid floating-point rounding errors.
 */
public final class Money {

    private static final DecimalFormat INDIAN_FORMAT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.of("en", "IN"));
        INDIAN_FORMAT = new DecimalFormat("#,##,##0.00", symbols);
    }

    private Money() {
    }

    /**
     * Parses a user-entered rupee string (e.g. "1250", "1,250.50", "₹500") into whole paise.
     * Throws IllegalArgumentException if invalid.
     */
    public static long parsePaise(String text) {
        if (text == null || text.trim().isEmpty()) {
            return 0L;
        }
        String cleaned = text.trim()
                .replace("₹", "")
                .replace(",", "")
                .replace(" ", "");
        BigDecimal rupees = new BigDecimal(cleaned);
        return rupees.multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    /**
     * Formats paise as Indian Rupee string, e.g. "₹12,500.00" or "-₹500.00".
     */
    public static String format(long paise) {
        boolean negative = paise < 0;
        long abs = Math.abs(paise);
        BigDecimal rupees = BigDecimal.valueOf(abs).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        String formatted = formatIndian(rupees);
        return negative ? "-₹" + formatted : "₹" + formatted;
    }

    /**
     * Formats paise as plain decimal rupees without currency symbol, e.g. "12500.00".
     */
    public static String formatPlain(long paise) {
        BigDecimal rupees = BigDecimal.valueOf(paise).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        return rupees.toPlainString();
    }

    private static String formatIndian(BigDecimal amount) {
        String plain = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
        int dotIdx = plain.indexOf('.');
        String intPart = plain.substring(0, dotIdx);
        String decPart = plain.substring(dotIdx);

        if (intPart.length() <= 3) {
            return intPart + decPart;
        }
        String lastThree = intPart.substring(intPart.length() - 3);
        String rest = intPart.substring(0, intPart.length() - 3);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rest.length(); i++) {
            if (i > 0 && (rest.length() - i) % 2 == 0) {
                sb.append(',');
            }
            sb.append(rest.charAt(i));
        }
        sb.append(',').append(lastThree).append(decPart);
        return sb.toString();
    }
}
