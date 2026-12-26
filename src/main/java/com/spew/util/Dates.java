package com.spew.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/**
 * Date formatting and parsing utilities.
 * UI displays DD/MM/YYYY; SQLite stores ISO YYYY-MM-DD for exact sorting and range queries.
 */
public final class Dates {

    public static final DateTimeFormatter DISPLAY_FMT = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    public static final DateTimeFormatter DISPLAY_DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm");
    public static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ISO_LOCAL_DATE;

    private Dates() {
    }

    public static String todayDisplay() {
        return LocalDate.now().format(DISPLAY_FMT);
    }

    public static String todayIso() {
        return LocalDate.now().format(ISO_FMT);
    }

    public static String toDisplay(LocalDate date) {
        return date == null ? "" : date.format(DISPLAY_FMT);
    }

    public static String toDisplay(String isoDate) {
        if (isoDate == null || isoDate.isBlank()) {
            return "";
        }
        return LocalDate.parse(isoDate, ISO_FMT).format(DISPLAY_FMT);
    }

    public static String toDisplayDateTime(LocalDateTime dt) {
        return dt == null ? "" : dt.format(DISPLAY_DATETIME_FMT);
    }

    public static LocalDate parseDisplay(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Date is required");
        }
        String trimmed = text.trim();
        // Accept dd/MM/yyyy, d/M/yyyy, dd-MM-yyyy, or yyyy-MM-dd
        String normalized = trimmed.replace('-', '/');
        String[] parts = normalized.split("/");
        if (parts.length == 3) {
            if (parts[0].length() == 4) {
                return LocalDate.parse(trimmed.replace('/', '-'), ISO_FMT);
            }
            int d = Integer.parseInt(parts[0]);
            int m = Integer.parseInt(parts[1]);
            int y = Integer.parseInt(parts[2]);
            if (y < 100) {
                y += 2000;
            }
            return LocalDate.of(y, m, d);
        }
        try {
            return LocalDate.parse(trimmed, ISO_FMT);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid date (use DD/MM/YYYY): " + text);
        }
    }

    public static String toIso(String displayDate) {
        return parseDisplay(displayDate).format(ISO_FMT);
    }
}
