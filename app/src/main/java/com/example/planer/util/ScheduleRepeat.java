package com.example.planer.util;

import com.example.planer.data.ScheduleEntry;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public final class ScheduleRepeat {
    public static final int[] OPTIONS = {1, 2, 3, 4, 5, 6, 7, 8};

    private ScheduleRepeat() {
    }

    public static String label(int weeks) {
        if (weeks <= 1) return "Каждую неделю";
        return "Раз в " + weeks + " " + weekWord(weeks);
    }

    public static String lowerLabel(int weeks) {
        if (weeks <= 1) return "каждую неделю";
        return "раз в " + weeks + " " + weekWord(weeks);
    }

    private static String weekWord(int weeks) {
        int mod10 = weeks % 10;
        int mod100 = weeks % 100;
        if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return "недели";
        return "недель";
    }

    public static boolean occursOn(ScheduleEntry entry, LocalDate date) {
        return occursOn(entry.repeatWeeks, entry.anchorDate, date);
    }

    public static boolean occursOn(int repeatWeeks, String anchorDate, LocalDate date) {
        if (repeatWeeks <= 1) return true;
        LocalDate anchor = DateUtils.parseDate(anchorDate);
        if (anchor == null) return true;
        if (date.isBefore(anchor)) return false;
        long weeks = ChronoUnit.WEEKS.between(
                DateUtils.mondayOf(anchor), DateUtils.mondayOf(date));
        return weeks >= 0 && weeks % repeatWeeks == 0;
    }

    public static LocalDate nextOccurrence(int dayOfWeek, LocalDate from) {
        int target = dayOfWeek;
        if (target < 1 || target > 7) target = 1;
        int diff = (target - from.getDayOfWeek().getValue() + 7) % 7;
        return from.plusDays(diff);
    }
}
