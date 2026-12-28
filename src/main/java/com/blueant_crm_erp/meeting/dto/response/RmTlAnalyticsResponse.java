package com.blueant_crm_erp.meeting.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Strongly typed, read-only RM_TL Calendar-Year Dashboard Analytics response.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RmTlAnalyticsResponse {

    private ScopeMetadata scope;
    private DataCoverageMetadata dataCoverage;
    private List<String> warnings;

    private ConvertedLeadsSummary convertedLeads;
    private List<ConvertedLeadMonthlyPoint> clientTrendMonthly;
    private List<ContactCoverageMonthlyPoint> contactCoverageMonthly;
    private BusinessGeneratedSummary businessGenerated;
    private List<SipTrendMonthlyPoint> sipTrendMonthly;
    private List<BusinessTrendMonthlyPoint> businessTrendMonthly;
    private List<MeetingConductedMonthlyPoint> meetingConductedTrendMonthly;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScopeMetadata {
        private Long callerUserId;
        private String callerEmployeeCode;
        private String callerName;
        private String scopeMode; // ENTIRE_TEAM | SELECTED_RM | SELECTED_SC | SELECTED_MEMBERS | EMPTY
        private List<Long> effectiveMemberIds;
        private int activeRmCount;
        private int activeScCount;
        private int calendarYear;
        private String timeZone;
        private LocalDate anchorDate;
        private LocalDate wtdFromDate;
        private LocalDate wtdToDate;
        private LocalDate ytdFromDate;
        private LocalDate ytdToDate;
        private LocalDate businessDataStartDate;
        private boolean businessDataPeriodStarted;
        private List<String> appliedMeetingModes;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DataCoverageMetadata {
        private LocalDate earliestAssignmentHistoryDate;
        private long totalActiveClients;
        private long activeClientsWithHistory;
        private long activeClientsWithoutHistory;
        private boolean assignmentHistoryCompleteForCurrentDate;
        private String conversionFallbackPolicy;
        private long unsplitMultiCategoryLegacyVerifications;
        private boolean businessDataPeriodStarted;
        private boolean businessDataComplete;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConvertedLeadsSummary {
        private long thisWeek;
        private long thisMonth;
        private long lastMonth;
        private long exactConvertedAtCount;
        private long meetingDateFallbackCount;
        private long leadUpdatedAtFallbackCount;
        private long unattributedLegacyCount;
        private List<ConvertedLeadMonthlyTrendItem> monthlyTrend;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConvertedLeadMonthlyTrendItem {
        private String month;
        private String label;
        @JsonProperty("isFuture")
        private boolean isFuture;
        private Long count;
        private Long exactConvertedAtCount;
        private Long meetingDateFallbackCount;
        private Long leadUpdatedAtFallbackCount;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConvertedLeadMonthlyPoint {
        private String month;
        private String label;
        @JsonProperty("isFuture")
        private boolean isFuture;
        private Long distinctConvertedLeads;
        private Long exactConvertedAtCount;
        private Long meetingDateFallbackCount;
        private Long leadUpdatedAtFallbackCount;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ContactCoverageMonthlyPoint {
        private String month;
        private String label;
        @JsonProperty("isFuture")
        private boolean isFuture;
        private boolean coverageComplete;
        private String dataStatus; // COMPLETE | INCOMPLETE_HISTORY | FUTURE
        private Long totalMeetings;
        private Long uniqueClientsMet;
        private Long clientsNotMet;
        private Long physicalUniqueClients;
        private Long phoneUniqueClients;
        private Long eligibleClients;
        private Long contactedClients;
        private BigDecimal coveragePercent;
        private long missingBaselineClientCount;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BusinessGeneratedSummary {
        private BusinessPeriodCategories wtd;
        private BusinessPeriodCategories ytd;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BusinessPeriodCategories {
        private LocalDate fromDate;
        private LocalDate toDate;
        private boolean dataPeriodStarted;
        private BusinessCategoryMetric sipStart;
        private BusinessCategoryMetric sipStop;
        private BusinessCategoryMetric lumpsum;
        private BusinessCategoryMetric changeOfBroker;
        private BusinessCategoryMetric redeem;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @Schema(description = "Null/zero semantics: 0 rows -> amount=0.00, isComplete=true; "
            + "all rows NULL -> amount=null, isComplete=false; "
            + "partial NULL -> amount=sum of non-null values, missingAmountCount>0, isComplete=false.")
    public static class BusinessCategoryMetric {
        private BigDecimal amount;
        private long itemCount;
        private long missingAmountCount;
        @JsonProperty("isComplete")
        private boolean isComplete;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SipTrendMonthlyPoint {
        private String month;
        private String label;
        @JsonProperty("isFuture")
        private boolean isFuture;
        private BusinessCategoryMetric sipStart;
        private BusinessCategoryMetric sipStop;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BusinessTrendMonthlyPoint {
        private String month;
        private String label;
        @JsonProperty("isFuture")
        private boolean isFuture;
        private BusinessCategoryMetric lumpsum;
        private BusinessCategoryMetric changeOfBroker;
        private BusinessCategoryMetric redeem;
    }

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MeetingConductedMonthlyPoint {
        private String month;
        private String label;
        @JsonProperty("isFuture")
        private boolean isFuture;
        private Long distinctClientMeetings;
        private Long distinctLeadMeetings;
        private Long distinctCombinedMeetings;
    }
}
