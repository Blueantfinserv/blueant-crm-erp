package com.blueant_crm_erp.meeting.specification;

import com.blueant_crm_erp.lead.enums.DuplicateLeadStatus;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Shared business-rule constants and normalization helpers for Sales Dashboard
 * prospect eligibility, meeting mode eligibility, and drill-down parity.
 */
public final class SalesDashboardCriteria {

    /**
     * All eligible Prospect Meeting modes included across completed-meeting metrics,
     * monthly trends, 30-day contact status, 4+ completed meetings, and drill-downs.
     */
    public static final Set<MeetingMode> ELIGIBLE_MEETING_MODES = Collections.unmodifiableSet(
            EnumSet.of(MeetingMode.PHYSICAL, MeetingMode.ONLINE, MeetingMode.PHONE)
    );

    public static final List<String> ELIGIBLE_MEETING_MODE_NAMES = List.of(
            MeetingMode.PHYSICAL.name(),
            MeetingMode.ONLINE.name(),
            MeetingMode.PHONE.name()
    );

    /**
     * Prospect LeadStatuses excluded from all active/eligible pipeline counts and drill-downs.
     */
    public static final Set<LeadStatus> EXCLUDED_PROSPECT_STATUSES = Collections.unmodifiableSet(
            EnumSet.of(
                    LeadStatus.CONVERTED,
                    LeadStatus.ALREADY_CLIENT,
                    LeadStatus.REMOVED,
                    LeadStatus.NOT_INTERESTED,
                    LeadStatus.LOST,
                    LeadStatus.DUPLICATE
            )
    );

    public static final List<String> EXCLUDED_PROSPECT_STATUS_NAMES = List.of(
            LeadStatus.CONVERTED.name(),
            LeadStatus.ALREADY_CLIENT.name(),
            LeadStatus.REMOVED.name(),
            LeadStatus.NOT_INTERESTED.name(),
            LeadStatus.LOST.name(),
            LeadStatus.DUPLICATE.name()
    );

    public static final String EXCLUDED_DUPLICATE_STATUS_NAME = DuplicateLeadStatus.DUPLICATE.name();

    /**
     * Authoritative start date (IST) for SM-TL Weekly Client Created and Weekly
     * Meeting Conducted trend series.
     */
    public static final LocalDate WEEKLY_TREND_START_DATE = LocalDate.of(2026, 11, 1);

    public static final int MIN_CUMULATIVE_MEETING_THRESHOLD = 1;
    public static final int MAX_CUMULATIVE_MEETING_THRESHOLD = 10;

    public static final int MIN_NOT_MET_WEEKS = 1;
    public static final int MAX_NOT_MET_WEEKS = 104;
    public static final int DEFAULT_NOT_MET_WEEKS = 8;

    private SalesDashboardCriteria() {
    }

    /**
     * Resolves the rolling contact-recency threshold in weeks, defaulting to
     * {@link #DEFAULT_NOT_MET_WEEKS} when omitted and validating [1..104].
     */
    public static int resolveNotMetWeeks(Integer requestedWeeks) {
        if (requestedWeeks == null) {
            return DEFAULT_NOT_MET_WEEKS;
        }
        if (requestedWeeks < MIN_NOT_MET_WEEKS || requestedWeeks > MAX_NOT_MET_WEEKS) {
            throw new IllegalArgumentException(
                    "notMetWeeks must be between " + MIN_NOT_MET_WEEKS + " and " + MAX_NOT_MET_WEEKS + ".");
        }
        return requestedWeeks;
    }

    /**
     * Resolves effective eligible meeting mode names from an optional user filter.
     * Any requested mode outside {@link #ELIGIBLE_MEETING_MODES} is ignored; if no
     * filter is supplied, all eligible modes are returned.
     */
    public static List<String> resolveEligibleModeNames(Collection<MeetingMode> requestedModes) {
        if (requestedModes == null || requestedModes.isEmpty()) {
            return ELIGIBLE_MEETING_MODE_NAMES;
        }
        List<String> resolved = requestedModes.stream()
                .filter(ELIGIBLE_MEETING_MODES::contains)
                .map(MeetingMode::name)
                .distinct()
                .toList();
        return resolved.isEmpty() ? List.of("__NONE__") : resolved;
    }

    public static Set<MeetingMode> resolveEligibleModes(Collection<MeetingMode> requestedModes) {
        if (requestedModes == null || requestedModes.isEmpty()) {
            return ELIGIBLE_MEETING_MODES;
        }
        EnumSet<MeetingMode> resolved = EnumSet.noneOf(MeetingMode.class);
        for (MeetingMode mode : requestedModes) {
            if (mode != null && ELIGIBLE_MEETING_MODES.contains(mode)) {
                resolved.add(mode);
            }
        }
        return resolved;
    }
}
