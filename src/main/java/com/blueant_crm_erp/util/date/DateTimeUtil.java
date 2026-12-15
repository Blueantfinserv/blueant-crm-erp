package com.blueant_crm_erp.util.date;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Objects;

/**
 * Utility class for Date-Time operations.
 *
 * Responsibilities:
 * - Current date & time
 * - Formatting
 * - Parsing
 * - Time difference
 * - Date calculations
 * - Zone conversion
 *
 * Default Time Zone:
 * Asia/Kolkata
 *
 * Used By:
 * - Authentication Module
 * - Audit Module
 * - Lead Module
 * - Meeting Module
 * - Client Module
 * - Service Request Module
 * - Transaction Module
 * - Dashboard Module
 *
 * @author BlueAnt CRM ERP
 * @version 1.0
 */
public final class DateTimeUtil {

    /**
     * Default application zone.
     */
    public static final ZoneId DEFAULT_ZONE =
            ZoneId.of("Asia/Kolkata");

    /**
     * Default formatter.
     */
    public static final DateTimeFormatter DEFAULT_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private DateTimeUtil() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * Current LocalDateTime.
     */
    public static LocalDateTime now() {
        return LocalDateTime.now(DEFAULT_ZONE);
    }

    /**
     * Current LocalDate.
     */
    public static LocalDate today() {
        return LocalDate.now(DEFAULT_ZONE);
    }

    /**
     * Current LocalTime.
     */
    public static LocalTime currentTime() {
        return LocalTime.now(DEFAULT_ZONE);
    }

    /**
     * Current Instant.
     */
    public static Instant instant() {
        return Instant.now();
    }

    /**
     * Current ZonedDateTime.
     */
    public static ZonedDateTime zonedNow() {
        return ZonedDateTime.now(DEFAULT_ZONE);
    }

    /**
     * Format LocalDateTime.
     */
    public static String format(LocalDateTime dateTime) {

        Objects.requireNonNull(dateTime, "DateTime cannot be null.");

        return dateTime.format(DEFAULT_FORMATTER);
    }

    /**
     * Format LocalDateTime using custom pattern.
     */
    public static String format(
            LocalDateTime dateTime,
            String pattern) {

        Objects.requireNonNull(dateTime);
        Objects.requireNonNull(pattern);

        return dateTime.format(
                DateTimeFormatter.ofPattern(pattern)
        );
    }

    /**
     * Parse LocalDateTime.
     */
    public static LocalDateTime parse(String value) {

        Objects.requireNonNull(value);

        return LocalDateTime.parse(
                value,
                DEFAULT_FORMATTER
        );
    }

    /**
     * Parse LocalDateTime using pattern.
     */
    public static LocalDateTime parse(
            String value,
            String pattern) {

        Objects.requireNonNull(value);
        Objects.requireNonNull(pattern);

        return LocalDateTime.parse(
                value,
                DateTimeFormatter.ofPattern(pattern)
        );
    }

    /**
     * Add days.
     */
    public static LocalDateTime plusDays(
            LocalDateTime dateTime,
            long days) {

        return dateTime.plusDays(days);
    }

    /**
     * Add hours.
     */
    public static LocalDateTime plusHours(
            LocalDateTime dateTime,
            long hours) {

        return dateTime.plusHours(hours);
    }

    /**
     * Add minutes.
     */
    public static LocalDateTime plusMinutes(
            LocalDateTime dateTime,
            long minutes) {

        return dateTime.plusMinutes(minutes);
    }

    /**
     * Minus days.
     */
    public static LocalDateTime minusDays(
            LocalDateTime dateTime,
            long days) {

        return dateTime.minusDays(days);
    }

    /**
     * Minutes between.
     */
    public static long minutesBetween(
            LocalDateTime start,
            LocalDateTime end) {

        return ChronoUnit.MINUTES.between(start, end);
    }

    /**
     * Hours between.
     */
    public static long hoursBetween(
            LocalDateTime start,
            LocalDateTime end) {

        return ChronoUnit.HOURS.between(start, end);
    }

    /**
     * Days between.
     */
    public static long daysBetween(
            LocalDateTime start,
            LocalDateTime end) {

        return ChronoUnit.DAYS.between(start, end);
    }

    /**
     * Check whether date is in future.
     */
    public static boolean isFuture(LocalDateTime dateTime) {

        return dateTime.isAfter(now());
    }

    /**
     * Check whether date is in past.
     */
    public static boolean isPast(LocalDateTime dateTime) {

        return dateTime.isBefore(now());
    }

    /**
     * Convert UTC to IST.
     */
    public static LocalDateTime utcToIst(LocalDateTime utcTime) {

        Objects.requireNonNull(utcTime);

        return utcTime
                .atZone(ZoneOffset.UTC)
                .withZoneSameInstant(DEFAULT_ZONE)
                .toLocalDateTime();
    }

    /**
     * Convert IST to UTC.
     */
    public static LocalDateTime istToUtc(LocalDateTime istTime) {

        Objects.requireNonNull(istTime);

        return istTime
                .atZone(DEFAULT_ZONE)
                .withZoneSameInstant(ZoneOffset.UTC)
                .toLocalDateTime();
    }

    /**
     * Current LocalDate in Asia/Kolkata using the supplied Clock (falls back to DEFAULT_ZONE).
     */
    public static LocalDate today(Clock clock) {
        return clock != null ? LocalDate.now(clock.withZone(DEFAULT_ZONE)) : today();
    }

    /**
     * Current LocalDateTime in Asia/Kolkata using the supplied Clock (falls back to DEFAULT_ZONE).
     */
    public static LocalDateTime now(Clock clock) {
        return clock != null ? LocalDateTime.now(clock.withZone(DEFAULT_ZONE)) : now();
    }

    /**
     * Overdue cutoff date: strictly earlier than today minus 15 calendar days.
     */
    public static LocalDate overdueCutoff15Days(LocalDate today) {
        Objects.requireNonNull(today, "today cannot be null.");
        return today.minusDays(15);
    }

    /**
     * Start of calendar week (Monday) containing the given date.
     */
    public static LocalDate startOfWeekMonday(LocalDate date) {
        Objects.requireNonNull(date, "date cannot be null.");
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /**
     * End of calendar week (Sunday) containing the given date.
     */
    public static LocalDate endOfWeekSunday(LocalDate date) {
        Objects.requireNonNull(date, "date cannot be null.");
        return date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
    }

    /**
     * Start date (inclusive) for the rolling 30-day window (today + preceding 29 calendar days).
     */
    public static LocalDate startOfLast30Days(LocalDate today) {
        Objects.requireNonNull(today, "today cannot be null.");
        return today.minusDays(29);
    }

    /**
     * Returns exactly 4 chronological calendar months: [currentMonth - 3 .. currentMonth].
     */
    public static List<YearMonth> last4CalendarMonths(LocalDate today) {
        Objects.requireNonNull(today, "today cannot be null.");
        YearMonth current = YearMonth.from(today);
        return List.of(
                current.minusMonths(3),
                current.minusMonths(2),
                current.minusMonths(1),
                current
        );
    }

}