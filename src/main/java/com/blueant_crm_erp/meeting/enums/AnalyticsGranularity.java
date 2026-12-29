package com.blueant_crm_erp.meeting.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

/**
 * Dynamic reporting bucket granularity for RM_TL Analytics.
 * All buckets are evaluated in Asia/Kolkata (IST).
 */
public enum AnalyticsGranularity {

    /** Calendar days in Asia/Kolkata. */
    DAILY,

    /** Monday-Sunday weeks in Asia/Kolkata (partial first/last buckets preserved). */
    WEEKLY,

    /** Calendar months in Asia/Kolkata (partial first/last buckets preserved). */
    MONTHLY;

    @JsonCreator
    public static AnalyticsGranularity fromValue(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        for (AnalyticsGranularity g : values()) {
            if (g.name().equals(normalized)) {
                return g;
            }
        }
        throw new IllegalArgumentException(
                "Unsupported granularity: '" + value + "'. Supported values: DAILY, WEEKLY, MONTHLY."
        );
    }
}
