package com.blueant_crm_erp.meeting.specification;

import com.blueant_crm_erp.util.date.DateTimeUtil;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Dashboard-owned IST Monday-to-Sunday calendar week helpers for
 * SM-TL weekly trends and Future 7 Days task calculations.
 */
public final class SalesDashboardDateUtil {

    private static final DateTimeFormatter DAY_FORMATTER = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH);
    private static final DateTimeFormatter FULL_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private SalesDashboardDateUtil() {
    }

    /**
     * Previous calendar week Monday (inclusive) relative to {@code today}.
     */
    public static LocalDate previousWeekMonday(LocalDate today) {
        Objects.requireNonNull(today, "today cannot be null.");
        return DateTimeUtil.startOfWeekMonday(today).minusWeeks(1);
    }

    /**
     * Previous calendar week Sunday (inclusive) relative to {@code today}.
     */
    public static LocalDate previousWeekSunday(LocalDate today) {
        Objects.requireNonNull(today, "today cannot be null.");
        return previousWeekMonday(today).plusDays(6);
    }

    /**
     * Inclusive rolling start date for {@code weeks} weeks ending on {@code today}:
     * {@code today.minusDays((weeks * 7L) - 1L)} so 4w=28 days, 8w=56 days, 12w=84 days, 16w=112 days.
     */
    public static LocalDate notMetFromDate(LocalDate today, int weeks) {
        Objects.requireNonNull(today, "today cannot be null.");
        if (weeks < SalesDashboardCriteria.MIN_NOT_MET_WEEKS
                || weeks > SalesDashboardCriteria.MAX_NOT_MET_WEEKS) {
            throw new IllegalArgumentException(
                    "weeks must be between " + SalesDashboardCriteria.MIN_NOT_MET_WEEKS
                            + " and " + SalesDashboardCriteria.MAX_NOT_MET_WEEKS + ".");
        }
        return today.minusDays((weeks * 7L) - 1L);
    }

    /**
     * Inclusive start date for Last 2 Months calendar period: first day of the previous month
     * relative to {@code today} (evaluating {@code [last2MonthsStart .. today]}).
     */
    public static LocalDate last2MonthsStartDate(LocalDate today) {
        Objects.requireNonNull(today, "today cannot be null.");
        return today.minusMonths(1).withDayOfMonth(1);
    }

    /**
     * Generates chronological Monday-to-Sunday calendar week windows starting
     * from {@code startDate} (handling a partial first week and partial current
     * week capped at {@code today}). Returns empty list when {@code today < startDate}.
     */
    public static List<WeekWindow> calendarWeeksFrom(LocalDate startDate, LocalDate today) {
        Objects.requireNonNull(startDate, "startDate cannot be null.");
        Objects.requireNonNull(today, "today cannot be null.");
        if (today.isBefore(startDate)) {
            return List.of();
        }
        List<WeekWindow> weeks = new ArrayList<>();
        LocalDate cursor = startDate;
        while (!cursor.isAfter(today)) {
            LocalDate weekSunday = DateTimeUtil.endOfWeekSunday(cursor);
            LocalDate weekEnd = weekSunday.isAfter(today) ? today : weekSunday;
            String label = cursor.equals(weekEnd)
                    ? cursor.format(FULL_FORMATTER)
                    : cursor.format(DAY_FORMATTER) + " - " + weekEnd.format(FULL_FORMATTER);
            weeks.add(new WeekWindow(cursor, weekEnd, label));
            cursor = weekSunday.plusDays(1);
        }
        return weeks;
    }

    public record WeekWindow(LocalDate weekStart, LocalDate weekEnd, String label) {
    }
}
