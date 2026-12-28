package com.blueant_crm_erp.meeting.service.impl;

import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.meeting.dto.request.RmTlAnalyticsRequest;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.BusinessCategoryMetric;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.BusinessGeneratedSummary;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.BusinessPeriodCategories;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.BusinessTrendMonthlyPoint;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ContactCoverageMonthlyPoint;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ConvertedLeadMonthlyPoint;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ConvertedLeadMonthlyTrendItem;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ConvertedLeadsSummary;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.DataCoverageMetadata;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.MeetingConductedMonthlyPoint;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ScopeMetadata;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.SipTrendMonthlyPoint;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.AssignmentHistoryBaselineStats;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.ConvertedLeadBucketRow;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.MonthWindow;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.MonthlyBusinessCategoryRow;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.MonthlyContactCoverageRow;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.MonthlyMeetingConductedRow;
import com.blueant_crm_erp.meeting.service.RmTlAnalyticsService;
import com.blueant_crm_erp.meeting.service.SalesHierarchyScopeResolver;
import com.blueant_crm_erp.meeting.service.SalesHierarchyScopeResolver.ResolvedHierarchyScope;
import com.blueant_crm_erp.meeting.specification.SalesDashboardCriteria;
import com.blueant_crm_erp.util.date.DateTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class RmTlAnalyticsServiceImpl implements RmTlAnalyticsService {

    public static final LocalDate BUSINESS_DATA_START_DATE = LocalDate.of(2026, 11, 28);
    private static final DateTimeFormatter MONTH_LABEL_FORMATTER =
            DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private static final String CAT_SIP_START = "SIP_START";
    private static final String CAT_SIP_STOP = "SIP_STOP";
    private static final String CAT_LUMPSUM = "LUMPSUM";
    private static final String CAT_CHANGE_OF_BROKER = "CHANGE_OF_BROKER";
    private static final String CAT_REDEEM = "REDEEM";

    private static final String SRC_EXACT = "EXACT";
    private static final String SRC_MEETING_DATE = "MEETING_DATE_FALLBACK";
    private static final String SRC_LEAD_UPDATED_AT = "LEAD_UPDATED_AT_FALLBACK";

    private final SalesHierarchyScopeResolver scopeResolver;
    private final RmTlAnalyticsRepository analyticsRepository;
    private final Clock applicationClock;

    @Override
    @Transactional(readOnly = true)
    public RmTlAnalyticsResponse getAnalytics(RmTlAnalyticsRequest request) {
        long startMs = System.currentTimeMillis();
        RmTlAnalyticsRequest req = request != null ? request : new RmTlAnalyticsRequest();

        validateMeetingModes(req.getMeetingModes());
        LocalDate anchorDate = req.getAnchorDate() != null
                ? req.getAnchorDate()
                : DateTimeUtil.today(applicationClock);
        int calendarYear = req.getYear() != null ? req.getYear() : anchorDate.getYear();
        if (calendarYear < 2000 || calendarYear > 2100) {
            throw new BadRequestException("Year must be between 2000 and 2100.");
        }

        ResolvedHierarchyScope scope = scopeResolver.resolveScope(
                null, null,
                null, null,
                req.getRmEmployeeId(), req.getRmEmployeeIds(),
                req.getScEmployeeId(), req.getScEmployeeIds()
        );
        if (!scope.isRmTlCaller()) {
            throw new AccessDeniedException(
                    "Only authenticated RM_TL users are authorized to access RM_TL analytics."
            );
        }

        Set<Long> scopedRmScIds = resolveRmScMemberIds(scope);
        List<String> eligibleModes = SalesDashboardCriteria.resolveEligibleModeNames(req.getMeetingModes());
        YearMonth anchorYm = YearMonth.from(anchorDate);
        LocalDate yearStart = LocalDate.of(calendarYear, 1, 1);
        LocalDate yearEnd = LocalDate.of(calendarYear, 12, 31);

        LocalDate wtdRawStart = DateTimeUtil.startOfWeekMonday(anchorDate);
        boolean wtdPeriodStarted = !anchorDate.isBefore(BUSINESS_DATA_START_DATE);
        LocalDate wtdFrom = wtdPeriodStarted
                ? (wtdRawStart.isBefore(BUSINESS_DATA_START_DATE) ? BUSINESS_DATA_START_DATE : wtdRawStart)
                : null;
        LocalDate wtdTo = wtdPeriodStarted ? anchorDate : null;

        LocalDate ytdRawEnd = calendarYear < anchorDate.getYear()
                ? yearEnd
                : (calendarYear == anchorDate.getYear() ? anchorDate : null);
        LocalDate ytdRawStart = yearStart.isBefore(BUSINESS_DATA_START_DATE) ? BUSINESS_DATA_START_DATE : yearStart;
        boolean ytdPeriodStarted = ytdRawEnd != null && !ytdRawEnd.isBefore(ytdRawStart);
        LocalDate ytdFrom = ytdPeriodStarted ? ytdRawStart : null;
        LocalDate ytdTo = ytdPeriodStarted ? ytdRawEnd : null;

        boolean businessDataPeriodStarted = wtdPeriodStarted || ytdPeriodStarted;
        LocalDate bizQueryStart = null;
        LocalDate bizQueryEnd = null;
        if (wtdPeriodStarted) {
            bizQueryStart = wtdFrom;
            bizQueryEnd = wtdTo;
        }
        if (ytdPeriodStarted) {
            bizQueryStart = (bizQueryStart == null || ytdFrom.isBefore(bizQueryStart)) ? ytdFrom : bizQueryStart;
            bizQueryEnd = (bizQueryEnd == null || ytdTo.isAfter(bizQueryEnd)) ? ytdTo : bizQueryEnd;
        }

        List<YearMonth> yearMonths = new ArrayList<>(12);
        List<MonthWindow> nonFutureWindows = new ArrayList<>(12);
        for (int m = 1; m <= 12; m++) {
            YearMonth ym = YearMonth.of(calendarYear, m);
            yearMonths.add(ym);
            if (!ym.isAfter(anchorYm)) {
                LocalDate mStart = ym.atDay(1);
                LocalDate mEnd = ym.equals(anchorYm) ? anchorDate : ym.atEndOfMonth();
                nonFutureWindows.add(new MonthWindow(ym.toString(), ym, mStart, mEnd));
            }
        }

        LocalDate meetingQueryEnd = nonFutureWindows.isEmpty()
                ? yearStart.minusDays(1)
                : nonFutureWindows.get(nonFutureWindows.size() - 1).endDate();

        List<String> warnings = new ArrayList<>();

        // Q1: Assignment history baseline + month-end contact coverage
        AssignmentHistoryBaselineStats baselineStats =
                analyticsRepository.findAssignmentHistoryBaselineStats(anchorDate);
        Map<String, MonthlyContactCoverageRow> coverageByMonth = new LinkedHashMap<>();
        if (!scopedRmScIds.isEmpty() && !nonFutureWindows.isEmpty()) {
            for (MonthlyContactCoverageRow row : analyticsRepository.aggregateMonthlyContactCoverage(
                    scopedRmScIds, nonFutureWindows, eligibleModes)) {
                coverageByMonth.put(row.monthKey(), row);
            }
        }

        // Q2: Category-wise verified business (WTD, YTD, monthly) + unsplit legacy count
        Map<String, Map<String, MonthlyBusinessCategoryRow>> bizByMonthAndCat = new LinkedHashMap<>();
        Map<String, CategoryAccumulator> wtdAcc = newCategoryAccumulatorMap();
        Map<String, CategoryAccumulator> ytdAcc = newCategoryAccumulatorMap();
        long unsplitLegacyVerifications = 0L;
        if (!scopedRmScIds.isEmpty() && bizQueryStart != null && bizQueryEnd != null && !bizQueryEnd.isBefore(bizQueryStart)) {
            List<MonthlyBusinessCategoryRow> bizRows = analyticsRepository.aggregateBusinessByMonthAndCategory(
                    scopedRmScIds, bizQueryStart, bizQueryEnd, wtdFrom, wtdTo, ytdFrom, ytdTo, eligibleModes);
            for (MonthlyBusinessCategoryRow r : bizRows) {
                bizByMonthAndCat
                        .computeIfAbsent(r.monthKey(), k -> new LinkedHashMap<>())
                        .put(r.category(), r);
                CategoryAccumulator w = wtdAcc.get(r.category());
                if (w != null) {
                    w.add(r.wtdItemCount(), r.wtdMissingCount(), r.wtdNonNullSum());
                }
                CategoryAccumulator y = ytdAcc.get(r.category());
                if (y != null) {
                    y.add(r.ytdItemCount(), r.ytdMissingCount(), r.ytdNonNullSum());
                }
            }
            unsplitLegacyVerifications = analyticsRepository.countUnsplitMultiCategoryLegacyVerifications(
                    scopedRmScIds, bizQueryStart, bizQueryEnd, eligibleModes);
        }

        // Q3: Converted leads summary + 12 monthly buckets (Decision B fallback chain)
        LocalDate weekStart = DateTimeUtil.startOfWeekMonday(anchorDate);
        LocalDate thisMonthStart = anchorYm.atDay(1);
        YearMonth lastYm = anchorYm.minusMonths(1);
        LocalDate lastMonthStart = lastYm.atDay(1);
        LocalDate lastMonthEnd = lastYm.atEndOfMonth();

        long convThisWeek = 0L;
        long convThisMonth = 0L;
        long convLastMonth = 0L;
        long totalExact = 0L;
        long totalMeetingFallback = 0L;
        long totalLeadUpdatedFallback = 0L;
        long totalUnattributed = 0L;
        Map<String, long[]> convByMonth = new LinkedHashMap<>(); // [exact, meetingFallback, leadUpdatedFallback]

        if (!scopedRmScIds.isEmpty()) {
            List<ConvertedLeadBucketRow> convRows = analyticsRepository.aggregateConvertedLeads(
                    scopedRmScIds, yearStart, meetingQueryEnd.isBefore(yearStart) ? yearEnd : meetingQueryEnd,
                    weekStart, anchorDate, thisMonthStart, anchorDate, lastMonthStart, lastMonthEnd);
            for (ConvertedLeadBucketRow r : convRows) {
                convThisWeek += r.weekCount();
                convThisMonth += r.thisMonthCount();
                convLastMonth += r.lastMonthCount();
                totalUnattributed += r.unattributedCount();

                if (!"__OUTSIDE__".equals(r.monthKey())) {
                    long[] arr = convByMonth.computeIfAbsent(r.monthKey(), k -> new long[3]);
                    switch (r.sourceType()) {
                        case SRC_EXACT -> {
                            arr[0] += r.monthCount();
                            totalExact += r.monthCount();
                        }
                        case SRC_MEETING_DATE -> {
                            arr[1] += r.monthCount();
                            totalMeetingFallback += r.monthCount();
                        }
                        case SRC_LEAD_UPDATED_AT -> {
                            arr[2] += r.monthCount();
                            totalLeadUpdatedFallback += r.monthCount();
                        }
                        default -> {
                            // UNATTRIBUTED counted in totalUnattributed above
                        }
                    }
                }
            }
        }

        // Q4: Source-aware conducted meeting trend (Lead + Client + Combined)
        Map<String, MonthlyMeetingConductedRow> meetingsByMonth = new LinkedHashMap<>();
        if (!scopedRmScIds.isEmpty() && !meetingQueryEnd.isBefore(yearStart)) {
            for (MonthlyMeetingConductedRow r : analyticsRepository.aggregateConductedMeetingsMonthly(
                    scopedRmScIds, yearStart, meetingQueryEnd, eligibleModes)) {
                meetingsByMonth.put(r.monthKey(), r);
            }
        }

        // Build 12 monthly buckets across all trend series
        List<ContactCoverageMonthlyPoint> contactCoverageMonthly = new ArrayList<>(12);
        List<ConvertedLeadMonthlyPoint> clientTrendMonthly = new ArrayList<>(12);
        List<ConvertedLeadMonthlyTrendItem> convertedLeadsMonthlyTrend = new ArrayList<>(12);
        List<SipTrendMonthlyPoint> sipTrendMonthly = new ArrayList<>(12);
        List<BusinessTrendMonthlyPoint> businessTrendMonthly = new ArrayList<>(12);
        List<MeetingConductedMonthlyPoint> meetingConductedMonthly = new ArrayList<>(12);

        boolean anyIncompleteHistoryMonth = false;
        boolean anyIncompleteBusinessAmount = false;

        for (YearMonth ym : yearMonths) {
            String key = ym.toString();
            String label = ym.format(MONTH_LABEL_FORMATTER);
            boolean isFuture = ym.isAfter(anchorYm);

            if (isFuture) {
                contactCoverageMonthly.add(ContactCoverageMonthlyPoint.builder()
                        .month(key).label(label).isFuture(true)
                        .coverageComplete(false).dataStatus("FUTURE")
                        .totalMeetings(null).uniqueClientsMet(null).clientsNotMet(null)
                        .physicalUniqueClients(null).phoneUniqueClients(null)
                        .eligibleClients(null).contactedClients(null).coveragePercent(null)
                        .missingBaselineClientCount(0L)
                        .build());
                clientTrendMonthly.add(ConvertedLeadMonthlyPoint.builder()
                        .month(key).label(label).isFuture(true)
                        .distinctConvertedLeads(null)
                        .exactConvertedAtCount(null)
                        .meetingDateFallbackCount(null)
                        .leadUpdatedAtFallbackCount(null)
                        .build());
                convertedLeadsMonthlyTrend.add(ConvertedLeadMonthlyTrendItem.builder()
                        .month(key).label(label).isFuture(true)
                        .count(null)
                        .exactConvertedAtCount(null)
                        .meetingDateFallbackCount(null)
                        .leadUpdatedAtFallbackCount(null)
                        .build());
                sipTrendMonthly.add(SipTrendMonthlyPoint.builder()
                        .month(key).label(label).isFuture(true)
                        .sipStart(null).sipStop(null)
                        .build());
                businessTrendMonthly.add(BusinessTrendMonthlyPoint.builder()
                        .month(key).label(label).isFuture(true)
                        .lumpsum(null).changeOfBroker(null).redeem(null)
                        .build());
                meetingConductedMonthly.add(MeetingConductedMonthlyPoint.builder()
                        .month(key).label(label).isFuture(true)
                        .distinctClientMeetings(null)
                        .distinctLeadMeetings(null)
                        .distinctCombinedMeetings(null)
                        .build());
                continue;
            }

            // Contact coverage point
            LocalDate monthEnd = ym.equals(anchorYm) ? anchorDate : ym.atEndOfMonth();
            MonthlyContactCoverageRow cov = coverageByMonth.get(key);
            long missingBaseline = cov != null ? cov.missingBaselineClientCount() : baselineStats.activeClientsWithoutHistory();
            boolean histComplete = baselineStats.earliestAssignmentHistoryDate() != null
                    && !monthEnd.isBefore(baselineStats.earliestAssignmentHistoryDate())
                    && missingBaseline == 0L;
            if (!histComplete) {
                anyIncompleteHistoryMonth = true;
                contactCoverageMonthly.add(ContactCoverageMonthlyPoint.builder()
                        .month(key).label(label).isFuture(false)
                        .coverageComplete(false).dataStatus("INCOMPLETE_HISTORY")
                        .totalMeetings(null).uniqueClientsMet(null).clientsNotMet(null)
                        .physicalUniqueClients(null).phoneUniqueClients(null)
                        .eligibleClients(null).contactedClients(null).coveragePercent(null)
                        .missingBaselineClientCount(missingBaseline)
                        .build());
            } else {
                long elig = cov != null ? cov.eligibleClients() : 0L;
                long cont = cov != null ? cov.contactedClients() : 0L;
                long notMet = Math.max(0L, elig - cont);
                long totalMtgs = cov != null ? cov.totalMeetings() : 0L;
                long physicalUnique = cov != null ? cov.physicalUniqueClients() : 0L;
                long phoneUnique = cov != null ? cov.phoneUniqueClients() : 0L;
                BigDecimal pct = elig > 0
                        ? BigDecimal.valueOf(cont).multiply(BigDecimal.valueOf(100))
                                .divide(BigDecimal.valueOf(elig), 2, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                contactCoverageMonthly.add(ContactCoverageMonthlyPoint.builder()
                        .month(key).label(label).isFuture(false)
                        .coverageComplete(true).dataStatus("COMPLETE")
                        .totalMeetings(totalMtgs)
                        .uniqueClientsMet(cont)
                        .clientsNotMet(notMet)
                        .physicalUniqueClients(physicalUnique)
                        .phoneUniqueClients(phoneUnique)
                        .eligibleClients(elig).contactedClients(cont).coveragePercent(pct)
                        .missingBaselineClientCount(0L)
                        .build());
            }

            // Converted leads point
            long[] convArr = convByMonth.getOrDefault(key, new long[3]);
            long totalMonthConv = convArr[0] + convArr[1] + convArr[2];
            clientTrendMonthly.add(ConvertedLeadMonthlyPoint.builder()
                    .month(key).label(label).isFuture(false)
                    .distinctConvertedLeads(totalMonthConv)
                    .exactConvertedAtCount(convArr[0])
                    .meetingDateFallbackCount(convArr[1])
                    .leadUpdatedAtFallbackCount(convArr[2])
                    .build());
            convertedLeadsMonthlyTrend.add(ConvertedLeadMonthlyTrendItem.builder()
                    .month(key).label(label).isFuture(false)
                    .count(totalMonthConv)
                    .exactConvertedAtCount(convArr[0])
                    .meetingDateFallbackCount(convArr[1])
                    .leadUpdatedAtFallbackCount(convArr[2])
                    .build());

            // Business category points
            Map<String, MonthlyBusinessCategoryRow> catMap = bizByMonthAndCat.getOrDefault(key, Map.of());
            BusinessCategoryMetric sipStart = toMetricFromRow(catMap.get(CAT_SIP_START));
            BusinessCategoryMetric sipStop = toMetricFromRow(catMap.get(CAT_SIP_STOP));
            BusinessCategoryMetric lumpsum = toMetricFromRow(catMap.get(CAT_LUMPSUM));
            BusinessCategoryMetric cob = toMetricFromRow(catMap.get(CAT_CHANGE_OF_BROKER));
            BusinessCategoryMetric redeem = toMetricFromRow(catMap.get(CAT_REDEEM));
            if (!sipStart.isComplete() || !sipStop.isComplete() || !lumpsum.isComplete()
                    || !cob.isComplete() || !redeem.isComplete()) {
                anyIncompleteBusinessAmount = true;
            }

            sipTrendMonthly.add(SipTrendMonthlyPoint.builder()
                    .month(key).label(label).isFuture(false)
                    .sipStart(sipStart).sipStop(sipStop)
                    .build());
            businessTrendMonthly.add(BusinessTrendMonthlyPoint.builder()
                    .month(key).label(label).isFuture(false)
                    .lumpsum(lumpsum).changeOfBroker(cob).redeem(redeem)
                    .build());

            // Meeting conducted point
            MonthlyMeetingConductedRow mr = meetingsByMonth.get(key);
            meetingConductedMonthly.add(MeetingConductedMonthlyPoint.builder()
                    .month(key).label(label).isFuture(false)
                    .distinctClientMeetings(mr != null ? mr.distinctClientMeetings() : 0L)
                    .distinctLeadMeetings(mr != null ? mr.distinctLeadMeetings() : 0L)
                    .distinctCombinedMeetings(mr != null ? mr.distinctCombinedMeetings() : 0L)
                    .build());
        }

        // Build WTD / YTD summaries
        BusinessPeriodCategories wtdCategories = BusinessPeriodCategories.builder()
                .fromDate(wtdFrom)
                .toDate(wtdTo)
                .dataPeriodStarted(wtdPeriodStarted)
                .sipStart(wtdAcc.get(CAT_SIP_START).toMetric())
                .sipStop(wtdAcc.get(CAT_SIP_STOP).toMetric())
                .lumpsum(wtdAcc.get(CAT_LUMPSUM).toMetric())
                .changeOfBroker(wtdAcc.get(CAT_CHANGE_OF_BROKER).toMetric())
                .redeem(wtdAcc.get(CAT_REDEEM).toMetric())
                .build();
        BusinessPeriodCategories ytdCategories = BusinessPeriodCategories.builder()
                .fromDate(ytdFrom)
                .toDate(ytdTo)
                .dataPeriodStarted(ytdPeriodStarted)
                .sipStart(ytdAcc.get(CAT_SIP_START).toMetric())
                .sipStop(ytdAcc.get(CAT_SIP_STOP).toMetric())
                .lumpsum(ytdAcc.get(CAT_LUMPSUM).toMetric())
                .changeOfBroker(ytdAcc.get(CAT_CHANGE_OF_BROKER).toMetric())
                .redeem(ytdAcc.get(CAT_REDEEM).toMetric())
                .build();

        if (anyIncompleteHistoryMonth) {
            warnings.add("INCOMPLETE_ASSIGNMENT_HISTORY: One or more months lack complete client_assignment_histories baseline records; affected coverage points are returned as null with dataStatus=INCOMPLETE_HISTORY.");
        }
        if (totalMeetingFallback > 0 || totalLeadUpdatedFallback > 0) {
            warnings.add("LEGACY_CONVERSION_DATE_FALLBACK_USED: No dedicated workflowUpdatedAt column exists in the schema; legacy CONVERTED leads without converted_at use matching conversion meeting_date followed by leads.updated_at.");
        }
        if (totalUnattributed > 0) {
            warnings.add("UNATTRIBUTED_LEGACY_CONVERSIONS: Some legacy CONVERTED leads lack converted_at, conversion meeting_date, and updated_at.");
        }
        if (anyIncompleteBusinessAmount || !allComplete(wtdCategories) || !allComplete(ytdCategories)) {
            warnings.add("INCOMPLETE_BUSINESS_AMOUNTS: One or more qualifying business items have NULL amounts; missingAmountCount and isComplete=false are reported without fabricating zero values.");
        }
        if (unsplitLegacyVerifications > 0) {
            warnings.add("UNSPLIT_LEGACY_MULTI_CATEGORY_VERIFICATIONS: " + unsplitLegacyVerifications
                    + " legacy verified meeting(s) have multiple comma-separated categories without item-level rows and are excluded from per-category sums to avoid double counting or fabrication.");
        }
        if (!businessDataPeriodStarted) {
            warnings.add("BUSINESS_PERIOD_NOT_STARTED: Business data tracking begins on " + BUSINESS_DATA_START_DATE + " (IST); the requested period ends prior to that date.");
        }
        if (yearStart.isBefore(BUSINESS_DATA_START_DATE)) {
            warnings.add("BUSINESS_DATA_START_DATE_APPLIED: Business generation aggregates begin on " + BUSINESS_DATA_START_DATE + " (IST).");
        }

        String scopeMode = resolveScopeMode(req, scopedRmScIds);
        log.info("RM_TL analytics executed: callerId={}, scopeMode={}, scopedMembers={}, year={}, durationMs={}",
                scope.caller().id(), scopeMode, scopedRmScIds.size(), calendarYear,
                System.currentTimeMillis() - startMs);

        return RmTlAnalyticsResponse.builder()
                .scope(ScopeMetadata.builder()
                        .callerUserId(scope.caller().id())
                        .callerEmployeeCode(scope.caller().employeeCode())
                        .callerName(scope.caller().getFullName())
                        .scopeMode(scopeMode)
                        .effectiveMemberIds(new ArrayList<>(scopedRmScIds))
                        .activeRmCount(scope.effectiveRms().size())
                        .activeScCount(scope.effectiveScs().size())
                        .calendarYear(calendarYear)
                        .timeZone(DateTimeUtil.DEFAULT_ZONE.getId())
                        .anchorDate(anchorDate)
                        .wtdFromDate(wtdFrom)
                        .wtdToDate(wtdTo)
                        .ytdFromDate(ytdFrom)
                        .ytdToDate(ytdTo)
                        .businessDataStartDate(BUSINESS_DATA_START_DATE)
                        .businessDataPeriodStarted(businessDataPeriodStarted)
                        .appliedMeetingModes(eligibleModes)
                        .build())
                .dataCoverage(DataCoverageMetadata.builder()
                        .earliestAssignmentHistoryDate(baselineStats.earliestAssignmentHistoryDate())
                        .totalActiveClients(baselineStats.totalActiveClients())
                        .activeClientsWithHistory(baselineStats.activeClientsWithHistory())
                        .activeClientsWithoutHistory(baselineStats.activeClientsWithoutHistory())
                        .assignmentHistoryCompleteForCurrentDate(
                                baselineStats.earliestAssignmentHistoryDate() != null
                                        && baselineStats.activeClientsWithoutHistory() == 0L)
                        .conversionFallbackPolicy("converted_at -> conversion_meeting.meeting_date -> lead.updated_at (no workflowUpdatedAt column exists)")
                        .unsplitMultiCategoryLegacyVerifications(unsplitLegacyVerifications)
                        .businessDataPeriodStarted(businessDataPeriodStarted)
                        .businessDataComplete(!anyIncompleteBusinessAmount
                                && allComplete(wtdCategories)
                                && allComplete(ytdCategories)
                                && unsplitLegacyVerifications == 0L)
                        .build())
                .warnings(warnings)
                .convertedLeads(ConvertedLeadsSummary.builder()
                        .thisWeek(convThisWeek)
                        .thisMonth(convThisMonth)
                        .lastMonth(convLastMonth)
                        .exactConvertedAtCount(totalExact)
                        .meetingDateFallbackCount(totalMeetingFallback)
                        .leadUpdatedAtFallbackCount(totalLeadUpdatedFallback)
                        .unattributedLegacyCount(totalUnattributed)
                        .monthlyTrend(convertedLeadsMonthlyTrend)
                        .build())
                .clientTrendMonthly(clientTrendMonthly)
                .contactCoverageMonthly(contactCoverageMonthly)
                .businessGenerated(BusinessGeneratedSummary.builder()
                        .wtd(wtdCategories)
                        .ytd(ytdCategories)
                        .build())
                .sipTrendMonthly(sipTrendMonthly)
                .businessTrendMonthly(businessTrendMonthly)
                .meetingConductedTrendMonthly(meetingConductedMonthly)
                .build();
    }

    private Set<Long> resolveRmScMemberIds(ResolvedHierarchyScope scope) {
        Set<Long> ids = new LinkedHashSet<>();
        ids.addAll(scope.effectiveRmIds());
        ids.addAll(scope.effectiveScIds());
        if (scope.caller() != null && scope.caller().id() != null) {
            ids.remove(scope.caller().id());
        }
        return ids;
    }

    private String resolveScopeMode(RmTlAnalyticsRequest req, Set<Long> scopedRmScIds) {
        if (scopedRmScIds.isEmpty()) {
            return "EMPTY";
        }
        boolean hasRm = req.getRmEmployeeId() != null
                || (req.getRmEmployeeIds() != null && !req.getRmEmployeeIds().isEmpty());
        boolean hasSc = req.getScEmployeeId() != null
                || (req.getScEmployeeIds() != null && !req.getScEmployeeIds().isEmpty());
        if (!hasRm && !hasSc) {
            return "ENTIRE_TEAM";
        }
        if (hasRm && !hasSc && scopedRmScIds.size() == 1) {
            return "SELECTED_RM";
        }
        if (hasSc && !hasRm && scopedRmScIds.size() == 1) {
            return "SELECTED_SC";
        }
        return "SELECTED_MEMBERS";
    }

    private void validateMeetingModes(List<MeetingMode> modes) {
        if (modes == null || modes.isEmpty()) {
            return;
        }
        for (MeetingMode mode : modes) {
            if (mode == null || !SalesDashboardCriteria.ELIGIBLE_MEETING_MODES.contains(mode)) {
                throw new BadRequestException("Unsupported meeting mode filter value: " + mode);
            }
        }
    }

    private Map<String, CategoryAccumulator> newCategoryAccumulatorMap() {
        Map<String, CategoryAccumulator> map = new LinkedHashMap<>();
        map.put(CAT_SIP_START, new CategoryAccumulator());
        map.put(CAT_SIP_STOP, new CategoryAccumulator());
        map.put(CAT_LUMPSUM, new CategoryAccumulator());
        map.put(CAT_CHANGE_OF_BROKER, new CategoryAccumulator());
        map.put(CAT_REDEEM, new CategoryAccumulator());
        return map;
    }

    private BusinessCategoryMetric toMetricFromRow(MonthlyBusinessCategoryRow row) {
        if (row == null) {
            return toMetric(0L, 0L, BigDecimal.ZERO);
        }
        return toMetric(row.monthItemCount(), row.monthMissingCount(), row.monthNonNullSum());
    }

    private BusinessCategoryMetric toMetric(long itemCount, long missingCount, BigDecimal nonNullSum) {
        if (itemCount == 0L) {
            return BusinessCategoryMetric.builder()
                    .amount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                    .itemCount(0L)
                    .missingAmountCount(0L)
                    .isComplete(true)
                    .build();
        }
        if (missingCount == itemCount) {
            return BusinessCategoryMetric.builder()
                    .amount(null)
                    .itemCount(itemCount)
                    .missingAmountCount(missingCount)
                    .isComplete(false)
                    .build();
        }
        BigDecimal scaled = (nonNullSum == null ? BigDecimal.ZERO : nonNullSum)
                .setScale(2, RoundingMode.HALF_UP);
        return BusinessCategoryMetric.builder()
                .amount(scaled)
                .itemCount(itemCount)
                .missingAmountCount(missingCount)
                .isComplete(missingCount == 0L)
                .build();
    }

    private boolean allComplete(BusinessPeriodCategories c) {
        return c.getSipStart().isComplete()
                && c.getSipStop().isComplete()
                && c.getLumpsum().isComplete()
                && c.getChangeOfBroker().isComplete()
                && c.getRedeem().isComplete();
    }

    private final class CategoryAccumulator {
        private long itemCount;
        private long missingCount;
        private BigDecimal nonNullSum = BigDecimal.ZERO;

        private void add(long items, long missing, BigDecimal sum) {
            this.itemCount += items;
            this.missingCount += missing;
            if (sum != null) {
                this.nonNullSum = this.nonNullSum.add(sum);
            }
        }

        private BusinessCategoryMetric toMetric() {
            return RmTlAnalyticsServiceImpl.this.toMetric(itemCount, missingCount, nonNullSum);
        }
    }
}
