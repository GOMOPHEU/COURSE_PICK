package com.coursepick.places;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class OfficialHoursText {

    private static final String[] DAY_NAMES = {"월", "화", "수", "목", "금", "토", "일"};

    private OfficialHoursText() {
    }

    public static String describe(JsonNode facility, LocalDate visitDate) {
        if (facility == null || visitDate == null) {
            return "";
        }
        JsonNode weekly = facility.path("hours").path("weekly");
        if (!weekly.isArray()) {
            return "";
        }
        String closedWord = facility.path("researchLabel").asText("").endsWith("궁") ? "휴궁" : "휴관";
        List<Integer> closedWeekdays = new ArrayList<>();
        for (JsonNode day : facility.path("closedDays").path("isoWeekdays")) {
            int d = day.asInt();
            if (d >= 1 && d <= 7 && !closedWeekdays.contains(d)) {
                closedWeekdays.add(d);
            }
        }
        closedWeekdays.sort(Integer::compareTo);
        if (closedWeekdays.size() == 7) {
            return "운영하지 않음";
        }
        String regularClosed = closedWeekdays.isEmpty() ? "" : weekdayNames(closedWeekdays) + "요일 " + closedWord;

        int isoDay = visitDate.getDayOfWeek().getValue();
        if (closedWeekdays.contains(isoDay) || isExceptionDay(facility, visitDate)) {
            String usual = hoursOn(weekly, visitDate.getMonthValue(), null);
            List<String> parts = new ArrayList<>();
            parts.add("방문일 " + closedWord);
            if (!usual.isEmpty()) {
                parts.add("평소 " + usual);
            }
            if (!regularClosed.isEmpty()) {
                parts.add(regularClosed);
            }
            return String.join(" · ", parts);
        }

        String hours = hoursOn(weekly, visitDate.getMonthValue(), isoDay);
        if (hours.isEmpty()) {
            return "방문일 " + closedWord;
        }
        if (hours.equals("상시 개방") || regularClosed.isEmpty()) {
            return hours;
        }
        return hours + " · " + regularClosed;
    }

    private static String hoursOn(JsonNode weekly, int month, Integer isoDay) {
        List<String> texts = new ArrayList<>();
        for (JsonNode entry : weekly) {
            if (!inMonth(entry.path("months"), month)) {
                continue;
            }
            if (isoDay != null && !contains(entry.path("days"), isoDay)) {
                continue;
            }
            String text = entryText(entry);
            if (text != null && !texts.contains(text)) {
                texts.add(text);
            }
        }
        if (texts.contains("상시 개방")) {
            return "상시 개방";
        }
        return String.join(", ", texts);
    }

    private static String entryText(JsonNode entry) {
        Integer open = minuteOfDay(entry.path("open").asText(null));
        Integer close = minuteOfDay(entry.path("close").asText(null));
        if (open == null || close == null) {
            return null;
        }
        if (open.equals(close)) {
            return "상시 개방";
        }
        String text = clock(open) + "~" + (close < open ? "익일 " : "") + clock(close);
        Integer lastEntry = minuteOfDay(entry.path("lastEntry").asText(null));
        if (lastEntry != null) {
            text += " (입장 마감 " + clock(lastEntry) + ")";
        }
        return text;
    }

    private static boolean isExceptionDay(JsonNode facility, LocalDate visitDate) {
        String date = visitDate.toString();
        for (JsonNode exception : facility.path("closedDays").path("exceptions")) {
            String value = exception.isTextual() ? exception.asText() : exception.path("date").asText("");
            if (date.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static String weekdayNames(List<Integer> days) {
        List<String> names = new ArrayList<>();
        for (int d : days) {
            names.add(DAY_NAMES[d - 1]);
        }
        return String.join("·", names);
    }

    private static boolean inMonth(JsonNode months, int month) {
        if (!months.isArray() || months.isEmpty()) {
            return true;
        }
        return contains(months, month);
    }

    private static boolean contains(JsonNode values, int target) {
        for (JsonNode v : values) {
            if (v.asInt() == target) {
                return true;
            }
        }
        return false;
    }

    private static String clock(int minutes) {
        int m = minutes % 1440;
        return String.format("%02d:%02d", m / 60, m % 60);
    }

    private static Integer minuteOfDay(String text) {
        if (text == null) {
            return null;
        }
        String[] parts = text.split(":");
        if (parts.length != 2) {
            return null;
        }
        try {
            return Integer.parseInt(parts[0].trim()) * 60 + Integer.parseInt(parts[1].trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
