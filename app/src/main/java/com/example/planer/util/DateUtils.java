package com.example.planer.util;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

public final class DateUtils {
    public static final Locale RU = Locale.forLanguageTag("ru-RU");
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMMM", RU);
    private static final DateTimeFormatter DAY_MONTH_SHORT = DateTimeFormatter.ofPattern("d MMM", RU);
    private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", RU);
    private static final DateTimeFormatter DAY_NAME = DateTimeFormatter.ofPattern("EEEE", RU);
    private static final DateTimeFormatter DAY_NAME_SHORT = DateTimeFormatter.ofPattern("EE", RU);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", RU);

    private DateUtils() {
    }

    public static LocalDate today() {
        return LocalDate.now();
    }

    public static LocalDate parseDate(String value) {
        if (value == null || value.isEmpty()) return null;
        try {
            return LocalDate.parse(value);
        } catch (Exception e) {
            return null;
        }
    }

    public static LocalTime parseTime(String value) {
        if (value == null || value.isEmpty()) return null;
        try {
            return LocalTime.parse(value, TIME);
        } catch (Exception e) {
            return null;
        }
    }

    public static String formatDate(LocalDate date) {
        return date == null ? "" : date.format(DAY_MONTH);
    }

    public static String formatDateShort(LocalDate date) {
        return date == null ? "" : date.format(DAY_MONTH_SHORT);
    }

    public static String formatDateWithYear(LocalDate date) {
        return date == null ? "" : date.format(DAY_MONTH_YEAR);
    }

    public static String formatTime(LocalTime time) {
        return time == null ? "" : time.format(TIME);
    }

    public static String monthYearLabel(YearMonth month) {
        return capitalize(month.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, RU))
                + " " + month.getYear();
    }

    public static String formatRelativeDate(LocalDate date) {
        if (date == null) return "";
        LocalDate today = today();
        if (date.equals(today)) return "Сегодня";
        if (date.equals(today.plusDays(1))) return "Завтра";
        if (date.equals(today.minusDays(1))) return "Вчера";
        if (date.getYear() != today.getYear()) return formatDateWithYear(date);
        return formatDate(date);
    }

    public static String formatRelativeDateTime(LocalDate date, LocalTime time) {
        if (date == null) return "";
        String base = formatRelativeDate(date);
        return time == null ? base : base + ", " + formatTime(time);
    }

    public static String dayName(LocalDate date) {
        return capitalize(date.format(DAY_NAME));
    }

    public static String dayShort(LocalDate date) {
        return date.format(DAY_NAME_SHORT).toUpperCase(RU);
    }

    public static LocalDate mondayOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public static String weekRangeLabel(LocalDate monday) {
        LocalDate sunday = monday.plusDays(6);
        if (monday.getYear() != sunday.getYear()) {
            return formatDateWithYear(monday) + " — " + formatDateWithYear(sunday);
        }
        if (monday.getMonthValue() == sunday.getMonthValue()) {
            return monday.getDayOfMonth() + " — " + sunday.getDayOfMonth() + " " + monthGenitive(monday);
        }
        return formatDate(monday) + " — " + formatDate(sunday);
    }

    private static String monthGenitive(LocalDate date) {
        return date.format(DAY_MONTH).replace(String.valueOf(date.getDayOfMonth()) + " ", "");
    }

    public static String formatDateTime(long epochMillis) {
        LocalDateTime dateTime = Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault())
                .toLocalDateTime();
        return dateTime.format(DAY_MONTH_SHORT) + ", " + dateTime.format(TIME);
    }

    public static LocalDateTime toLocalDateTime(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDateTime();
    }

    public static long nowMillis() {
        return System.currentTimeMillis();
    }

    public static String capitalize(String value) {
        if (value == null || value.isEmpty()) return "";
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}
