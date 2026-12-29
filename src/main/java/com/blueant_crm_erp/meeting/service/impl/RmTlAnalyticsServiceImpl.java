package com.blueant_crm_erp.meeting.service.impl;

import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.meeting.dto.request.RmTlAnalyticsRequest;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.BusinessCategoryMetric;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.BusinessGeneratedSummary;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.BusinessPeriodCategories;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.BusinessTrendMonthlyPoint;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ClientCreatedMetric;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ConductedMeetingsMetric;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ContactCoverageMonthlyPoint;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ConvertedLeadMonthlyPoint;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ConvertedLeadMonthlyTrendItem;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ConvertedLeadsBucketMetric;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ConvertedLeadsSummary;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.DataCoverageMetadata;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.DynamicAnalyticsBucket;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.DynamicRangeSummary;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.MeetingConductedMonthlyPoint;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.ScopeMetadata;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse.SipTrendMonthlyPoint;
import com.blueant_crm_erp.meeting.enums.AnalyticsGranularity;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.AssignmentHistoryBaselineStats;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.ConvertedLeadBucketRow;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.DataAvailabilityBounds;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.DynamicBusinessBucketRow;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.DynamicClientCreatedRow;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository.DynamicConvertedLeadBucketRow;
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
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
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

    private static final DateTimeFormatter MONTH_LABEL_FORMATTER =
            DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_LABEL_FORMATTER =
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private static final String CAT_SIP_START = "SIP_START";
    private static final String CAT_SIP_STOP = "SIP_STOP";
    private static final String CAT_LUMPSUM = "LUMPSUM";
    private static final String CAT_CHANGE_OF_BROKER = "CHANGE_OF_BROKER";
    private static final String CAT_REDEEM = "REDEEM";
    private static final String CAT_UNSPLIT_LEGACY = "__UNSPLIT_LEGACY__";

    private static final String SRC_EXACT = "EXACT";
    private static final String SRC_MEETING_DATE = "MEETING_DATE_FALLBACK";
    private static final String SRC_LEAD_UPDATED_AT = "LEAD_UPDATED_AT_FALLBACK";

    private static final String CONVERSION_POLICY =
            "converted_at -> conversion_meeting.meeting_date -> lead.updated_at (no workflowUpdatedAt column exists)";
    private static final String COVERAGE_STATUS_UNVERIFIED = "UNVERIFIED";
    private static final String STATUS_INCOMPLETE_BOTH = "INCOMPLETE_AMOUNTS_AND_UNVERIFIED_HISTORY";
    private static final String STATUS_UNVERIFIED_HISTORY = "HISTORICAL_COVERAGE_UNVERIFIED";
    private static final String STATUS_INCOMPLETE_AMOUNTS = "INCOMPLETE_AMOUNTS";
    private static final String STATUS_COMPLETE = "COMPLETE";

    private final SalesHierarchyScopeResolver scopeResolver;
    private final RmTlAnalyticsRepository analyticsRepository;
    private final Clock applicationClock;

    @Override
    @Transactional(readOnly = true)
    public RmTlAnalyticsResponse getAnalytics(RmTlAnalyticsRequest request) {
        long startMs = System.currentTimeMillis();
        RmTlAnalyticsRequest req = request != null ? request : new RmTlAnalyticsRequest();

        validateMeetingModes(req.getMeetingModes());

        boolean dynamicMode = req.getFromDate() != null
                || req.getToDate() != null
                || req.getGranularity() != null;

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

        if (dynamicMode) {
            return handleDynamicAnalytics(req, scope, scopedRmScIds, eligibleModes, startMs);
        }
        return handleLegacyAnalytics(req, scope, scopedRmScIds, eligibleModes, startMs);
    }

    /**
     * Fully dynamic mode: frontend controls [fromDate, toDate] and granularity (DAILY/WEEKLY/MONTHLY).
     * Zero hardcoded bucket counts, durations, WTD/YTD periods, or business tracking start dates.
     */
    private RmTlAnalyticsResponse handleDynamicAnalytics(
            RmTlAnalyticsRequest req,
            ResolvedHierarchyScope scope,
            Set<Long> scopedRmScIds,
            List<String> eligibleModes,
            long startMs) {
        LocalDate fromDate = req.getFromDate();
        LocalDate toDate = req.getToDate();
        AnalyticsGranularity granularity = req.getGranularity();

        if (fromDate == null) {
            throw new BadRequestException("fromDate is required for dynamic analytics requests.");
        }
        if (toDate == null) {
            throw new BadRequestException("toDate is required for dynamic analytics requests.");
        }
        if (granularity == null) {
            throw new BadRequestException("granularity is required for dynamic analytics requests (DAILY, WEEKLY, MONTHLY).");
        }
        if (fromDate.isAfter(toDate)) {
            throw new BadRequestException("fromDate must not be after toDate.");
        }

        LocalDate todayIst = DateTimeUtil.today(applicationClock);
        boolean periodStarted = !fromDate.isAfter(todayIst);
        LocalDate queryEnd = toDate.isAfter(todayIst) ? todayIst : toDate;

        List<DynamicBucketWindow> bucketWindows = generateBuckets(fromDate, toDate, granularity, todayIst);
        List<YearMonth> overlappingMonths = listOverlappingMonths(fromDate, toDate);
        YearMonth todayYm = YearMonth.from(todayIst);
        List<MonthWindow> nonFutureMonthWindows = buildClampedMonthWindows(overlappingMonths, fromDate, toDate, todayIst);

        AssignmentHistoryBaselineStats baselineStats =
                analyticsRepository.findAssignmentHistoryBaselineStats(queryEnd);
        DataAvailabilityBounds bounds = analyticsRepository.findDataAvailabilityBounds();

        Map<String, DynamicClientCreatedRow> clientCreatedByKey = new LinkedHashMap<>();
        Map<String, Map<String, CategoryAccumulator>> bizByBucketAndCat = new LinkedHashMap<>();
        Map<String, CategoryAccumulator> rangeBizAcc = newCategoryAccumulatorMap();
        long unsplitLegacyVerifications = 0L;

        Map<String, MonthlyMeetingConductedRow> meetingsByBucketKey = new LinkedHashMap<>();
        MonthlyMeetingConductedRow meetingTotalRow = new MonthlyMeetingConductedRow("TOTAL", 0L, 0L, 0L);

        Map<String, long[]> convByBucketKey = new LinkedHashMap<>(); // [exact, meetingFallback, leadUpdatedFallback]
        long totalExact = 0L;
        long totalMeetingFallback = 0L;
        long totalLeadUpdatedFallback = 0L;
        long totalUnattributed = 0L;

        Map<String, MonthlyContactCoverageRow> coverageByMonth = new LinkedHashMap<>();
        Map<String, Map<String, CategoryAccumulator>> bizByMonthAndCat = new LinkedHashMap<>();
        Map<String, MonthlyMeetingConductedRow> meetingsByMonth = new LinkedHashMap<>();
        Map<String, long[]> convByMonth = new LinkedHashMap<>();

        if (!scopedRmScIds.isEmpty() && periodStarted && !queryEnd.isBefore(fromDate)) {
            for (DynamicClientCreatedRow r : analyticsRepository.aggregateClientCreatedByBucket(
                    scopedRmScIds, fromDate, queryEnd, granularity)) {
                clientCreatedByKey.put(r.bucketKey(), r);
            }

            for (DynamicBusinessBucketRow r : analyticsRepository.aggregateBusinessByBucketAndCategory(
                    scopedRmScIds, fromDate, queryEnd, granularity, eligibleModes)) {
                if (CAT_UNSPLIT_LEGACY.equals(r.category())) {
                    unsplitLegacyVerifications += r.itemCount();
                    continue;
                }
                bizByBucketAndCat
                        .computeIfAbsent(r.bucketKey(), k -> newCategoryAccumulatorMap())
                        .computeIfAbsent(r.category(), k -> new CategoryAccumulator())
                        .add(r.itemCount(), r.missingCount(), r.nonNullSum());

                CategoryAccumulator rangeCat = rangeBizAcc.get(r.category());
                if (rangeCat != null) {
                    rangeCat.add(r.itemCount(), r.missingCount(), r.nonNullSum());
                }
            }

            for (MonthlyMeetingConductedRow r : analyticsRepository.aggregateConductedMeetingsByBucket(
                    scopedRmScIds, fromDate, queryEnd, granularity, eligibleModes)) {
                meetingsByBucketKey.put(r.monthKey(), r);
            }
            meetingTotalRow = analyticsRepository.countConductedMeetingsTotal(
                    scopedRmScIds, fromDate, queryEnd, eligibleModes);

            for (DynamicConvertedLeadBucketRow r : analyticsRepository.aggregateConvertedLeadsByBucket(
                    scopedRmScIds, fromDate, queryEnd, granularity)) {
                totalUnattributed += r.unattributedCount();
                if (!"__OUTSIDE__".equals(r.bucketKey())) {
                    long[] arr = convByBucketKey.computeIfAbsent(r.bucketKey(), k -> new long[3]);
                    switch (r.sourceType()) {
                        case SRC_EXACT -> {
                            arr[0] += r.count();
                            totalExact += r.count();
                        }
                        case SRC_MEETING_DATE -> {
                            arr[1] += r.count();
                            totalMeetingFallback += r.count();
                        }
                        case SRC_LEAD_UPDATED_AT -> {
                            arr[2] += r.count();
                            totalLeadUpdatedFallback += r.count();
                        }
                        default -> {
                            // UNATTRIBUTED counted above
                        }
                    }
                }
            }

            if (!nonFutureMonthWindows.isEmpty()) {
                for (MonthlyContactCoverageRow r : analyticsRepository.aggregateMonthlyContactCoverage(
                        scopedRmScIds, nonFutureMonthWindows, eligibleModes)) {
                    coverageByMonth.put(r.monthKey(), r);
                }
            }

            // Populate monthly trend views from bucket results (exact for DAILY/MONTHLY, queried for WEEKLY spanning multiple months)
            if (granularity == AnalyticsGranularity.MONTHLY) {
                bizByMonthAndCat.putAll(bizByBucketAndCat);
                meetingsByMonth.putAll(meetingsByBucketKey);
                convByMonth.putAll(convByBucketKey);
            } else {
                for (DynamicBusinessBucketRow r : analyticsRepository.aggregateBusinessByBucketAndCategory(
                        scopedRmScIds, fromDate, queryEnd, AnalyticsGranularity.MONTHLY, eligibleModes)) {
                    if (!CAT_UNSPLIT_LEGACY.equals(r.category())) {
                        bizByMonthAndCat
                                .computeIfAbsent(r.bucketKey(), k -> newCategoryAccumulatorMap())
                                .computeIfAbsent(r.category(), k -> new CategoryAccumulator())
                                .add(r.itemCount(), r.missingCount(), r.nonNullSum());
                    }
                }
                for (MonthlyMeetingConductedRow r : analyticsRepository.aggregateConductedMeetingsByBucket(
                        scopedRmScIds, fromDate, queryEnd, AnalyticsGranularity.MONTHLY, eligibleModes)) {
                    meetingsByMonth.put(r.monthKey(), r);
                }
                for (DynamicConvertedLeadBucketRow r : analyticsRepository.aggregateConvertedLeadsByBucket(
                        scopedRmScIds, fromDate, queryEnd, AnalyticsGranularity.MONTHLY)) {
                    if (!"__OUTSIDE__".equals(r.bucketKey())) {
                        long[] arr = convByMonth.computeIfAbsent(r.bucketKey(), k -> new long[3]);
                        switch (r.sourceType()) {
                            case SRC_EXACT -> arr[0] += r.count();
                            case SRC_MEETING_DATE -> arr[1] += r.count();
                            case SRC_LEAD_UPDATED_AT -> arr[2] += r.count();
                            default -> {
                                // ignored
                            }
                        }
                    }
                }
            }
        }

        // Build dynamic buckets + accumulate range client creation totals
        List<DynamicAnalyticsBucket> buckets = new ArrayList<>(bucketWindows.size());
        long rangeClientsCreated = 0L;
        long rangeMissingClientOwners = 0L;
        boolean anyIncompleteBusinessAmount = false;

        for (DynamicBucketWindow bw : bucketWindows) {
            if (bw.isFuture()) {
                buckets.add(DynamicAnalyticsBucket.builder()
                        .bucketKey(bw.bucketKey())
                        .label(bw.label())
                        .startDate(bw.startDate())
                        .endDate(bw.endDate())
                        .isPartial(bw.isPartial())
                        .isFuture(true)
                        .clientCreated(ClientCreatedMetric.builder()
                                .count(null).missingOwnershipCount(0L)
                                .isComplete(false).dataStatus("FUTURE").build())
                        .meetingsConducted(ConductedMeetingsMetric.builder()
                                .clientMeetingsConducted(null)
                                .leadMeetingsConducted(null)
                                .combinedMeetingsConducted(null).build())
                        .convertedLeads(ConvertedLeadsBucketMetric.builder()
                                .count(null).exactConvertedAtCount(null)
                                .meetingDateFallbackCount(null).leadUpdatedAtFallbackCount(null).build())
                        .sipStart(null).sipStop(null).lumpsum(null)
                        .changeOfBroker(null).redeem(null)
                        .businessGeneratedTotal(null)
                        .build());
                continue;
            }

            DynamicClientCreatedRow cc = clientCreatedByKey.get(bw.lookupKey());
            long ccCount = cc != null ? cc.scopedClientCount() : 0L;
            long ccMissing = cc != null ? cc.missingOwnershipCount() : 0L;
            rangeClientsCreated += ccCount;
            rangeMissingClientOwners += ccMissing;

            MonthlyMeetingConductedRow mr = meetingsByBucketKey.get(bw.lookupKey());
            long cmCnt = mr != null ? mr.distinctClientMeetings() : 0L;
            long lmCnt = mr != null ? mr.distinctLeadMeetings() : 0L;
            long combCnt = mr != null ? mr.distinctCombinedMeetings() : 0L;

            long[] convArr = convByBucketKey.getOrDefault(bw.lookupKey(), new long[3]);
            long convTotal = convArr[0] + convArr[1] + convArr[2];

            Map<String, CategoryAccumulator> catMap = bizByBucketAndCat.getOrDefault(bw.lookupKey(), Map.of());
            BusinessCategoryMetric sipStart = applyUnverifiedHistoricalCoverage(toMetricFromAcc(catMap.get(CAT_SIP_START)));
            BusinessCategoryMetric sipStop = applyUnverifiedHistoricalCoverage(toMetricFromAcc(catMap.get(CAT_SIP_STOP)));
            BusinessCategoryMetric lumpsum = applyUnverifiedHistoricalCoverage(toMetricFromAcc(catMap.get(CAT_LUMPSUM)));
            BusinessCategoryMetric cob = applyUnverifiedHistoricalCoverage(toMetricFromAcc(catMap.get(CAT_CHANGE_OF_BROKER)));
            BusinessCategoryMetric redeem = applyUnverifiedHistoricalCoverage(toMetricFromAcc(catMap.get(CAT_REDEEM)));
            BusinessCategoryMetric bizTotal = applyUnverifiedHistoricalCoverage(rollupCategoryTotal(catMap));

            if (!sipStart.isComplete() || !sipStop.isComplete() || !lumpsum.isComplete()
                    || !cob.isComplete() || !redeem.isComplete()) {
                anyIncompleteBusinessAmount = true;
            }

            buckets.add(DynamicAnalyticsBucket.builder()
                    .bucketKey(bw.bucketKey())
                    .label(bw.label())
                    .startDate(bw.startDate())
                    .endDate(bw.endDate())
                    .isPartial(bw.isPartial())
                    .isFuture(false)
                    .clientCreated(ClientCreatedMetric.builder()
                            .count(ccCount)
                            .missingOwnershipCount(ccMissing)
                            .isComplete(ccMissing == 0L)
                            .dataStatus(ccMissing == 0L ? "COMPLETE" : "INCOMPLETE_OWNERSHIP")
                            .build())
                    .meetingsConducted(ConductedMeetingsMetric.builder()
                            .clientMeetingsConducted(cmCnt)
                            .leadMeetingsConducted(lmCnt)
                            .combinedMeetingsConducted(combCnt)
                            .build())
                    .convertedLeads(ConvertedLeadsBucketMetric.builder()
                            .count(convTotal)
                            .exactConvertedAtCount(convArr[0])
                            .meetingDateFallbackCount(convArr[1])
                            .leadUpdatedAtFallbackCount(convArr[2])
                            .build())
                    .sipStart(sipStart)
                    .sipStop(sipStop)
                    .lumpsum(lumpsum)
                    .changeOfBroker(cob)
                    .redeem(redeem)
                    .businessGeneratedTotal(bizTotal)
                    .build());
        }

        // Build overlapping monthly trend views (no hardcoded 12-month assumption)
        List<ContactCoverageMonthlyPoint> contactCoverageMonthly = new ArrayList<>(overlappingMonths.size());
        List<ConvertedLeadMonthlyPoint> clientTrendMonthly = new ArrayList<>(overlappingMonths.size());
        List<ConvertedLeadMonthlyTrendItem> convertedLeadsMonthlyTrend = new ArrayList<>(overlappingMonths.size());
        List<SipTrendMonthlyPoint> sipTrendMonthly = new ArrayList<>(overlappingMonths.size());
        List<BusinessTrendMonthlyPoint> businessTrendMonthly = new ArrayList<>(overlappingMonths.size());
        List<MeetingConductedMonthlyPoint> meetingConductedMonthly = new ArrayList<>(overlappingMonths.size());
        boolean anyIncompleteHistoryMonth = false;

        for (YearMonth ym : overlappingMonths) {
            String key = ym.toString();
            String label = ym.format(MONTH_LABEL_FORMATTER);
            boolean isFuture = ym.isAfter(todayYm);

            if (isFuture) {
                addFutureMonthlyPoints(key, label, contactCoverageMonthly, clientTrendMonthly,
                        convertedLeadsMonthlyTrend, sipTrendMonthly, businessTrendMonthly, meetingConductedMonthly);
                continue;
            }

            LocalDate clampedEnd = ym.atEndOfMonth().isAfter(queryEnd) ? queryEnd : ym.atEndOfMonth();
            MonthlyContactCoverageRow cov = coverageByMonth.get(key);
            long missingBaseline = cov != null ? cov.missingBaselineClientCount() : baselineStats.activeClientsWithoutHistory();
            boolean histComplete = baselineStats.earliestAssignmentHistoryDate() != null
                    && !clampedEnd.isBefore(baselineStats.earliestAssignmentHistoryDate())
                    && missingBaseline == 0L;
            if (!histComplete) {
                anyIncompleteHistoryMonth = true;
            }
            contactCoverageMonthly.add(buildCoveragePoint(key, label, cov, missingBaseline, histComplete));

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

            Map<String, CategoryAccumulator> mCat = bizByMonthAndCat.getOrDefault(key, Map.of());
            sipTrendMonthly.add(SipTrendMonthlyPoint.builder()
                    .month(key).label(label).isFuture(false)
                    .sipStart(applyUnverifiedHistoricalCoverage(toMetricFromAcc(mCat.get(CAT_SIP_START))))
                    .sipStop(applyUnverifiedHistoricalCoverage(toMetricFromAcc(mCat.get(CAT_SIP_STOP))))
                    .build());
            businessTrendMonthly.add(BusinessTrendMonthlyPoint.builder()
                    .month(key).label(label).isFuture(false)
                    .lumpsum(applyUnverifiedHistoricalCoverage(toMetricFromAcc(mCat.get(CAT_LUMPSUM))))
                    .changeOfBroker(applyUnverifiedHistoricalCoverage(toMetricFromAcc(mCat.get(CAT_CHANGE_OF_BROKER))))
                    .redeem(applyUnverifiedHistoricalCoverage(toMetricFromAcc(mCat.get(CAT_REDEEM))))
                    .build());

            MonthlyMeetingConductedRow mr = meetingsByMonth.get(key);
            meetingConductedMonthly.add(MeetingConductedMonthlyPoint.builder()
                    .month(key).label(label).isFuture(false)
                    .distinctClientMeetings(mr != null ? mr.distinctClientMeetings() : 0L)
                    .distinctLeadMeetings(mr != null ? mr.distinctLeadMeetings() : 0L)
                    .distinctCombinedMeetings(mr != null ? mr.distinctCombinedMeetings() : 0L)
                    .build());
        }

        // Build range summary (NO fixed WTD/YTD imposed in dynamic mode).
        // No independent coverage watermark table exists in the schema, so historical business coverage
        // is ALWAYS UNVERIFIED (never inferred as COMPLETE from MIN(meeting_date)).
        LocalDate earliestBiz = bounds.earliestVerifiedBusinessDate();
        boolean historicalBusinessCoverageComplete = false;
        BusinessCategoryMetric rSipStart = periodStarted ? applyUnverifiedHistoricalCoverage(rangeBizAcc.get(CAT_SIP_START).toMetric()) : null;
        BusinessCategoryMetric rSipStop = periodStarted ? applyUnverifiedHistoricalCoverage(rangeBizAcc.get(CAT_SIP_STOP).toMetric()) : null;
        BusinessCategoryMetric rLumpsum = periodStarted ? applyUnverifiedHistoricalCoverage(rangeBizAcc.get(CAT_LUMPSUM).toMetric()) : null;
        BusinessCategoryMetric rCob = periodStarted ? applyUnverifiedHistoricalCoverage(rangeBizAcc.get(CAT_CHANGE_OF_BROKER).toMetric()) : null;
        BusinessCategoryMetric rRedeem = periodStarted ? applyUnverifiedHistoricalCoverage(rangeBizAcc.get(CAT_REDEEM).toMetric()) : null;
        BusinessCategoryMetric rTotal = periodStarted ? applyUnverifiedHistoricalCoverage(rollupCategoryTotal(rangeBizAcc)) : null;

        BusinessPeriodCategories rangePeriod = BusinessPeriodCategories.builder()
                .fromDate(fromDate)
                .toDate(toDate)
                .dataPeriodStarted(periodStarted)
                .sipStart(rSipStart)
                .sipStop(rSipStop)
                .lumpsum(rLumpsum)
                .changeOfBroker(rCob)
                .redeem(rRedeem)
                .total(rTotal)
                .build();

        long convRangeTotal = totalExact + totalMeetingFallback + totalLeadUpdatedFallback;
        DynamicRangeSummary rangeSummary = DynamicRangeSummary.builder()
                .fromDate(fromDate)
                .toDate(toDate)
                .granularity(granularity)
                .bucketCount(buckets.size())
                .clientCreated(ClientCreatedMetric.builder()
                        .count(periodStarted ? rangeClientsCreated : null)
                        .missingOwnershipCount(rangeMissingClientOwners)
                        .isComplete(periodStarted && rangeMissingClientOwners == 0L)
                        .dataStatus(!periodStarted ? "FUTURE" : (rangeMissingClientOwners == 0L ? "COMPLETE" : "INCOMPLETE_OWNERSHIP"))
                        .build())
                .meetingsConducted(ConductedMeetingsMetric.builder()
                        .clientMeetingsConducted(periodStarted ? meetingTotalRow.distinctClientMeetings() : null)
                        .leadMeetingsConducted(periodStarted ? meetingTotalRow.distinctLeadMeetings() : null)
                        .combinedMeetingsConducted(periodStarted ? meetingTotalRow.distinctCombinedMeetings() : null)
                        .build())
                .convertedLeads(ConvertedLeadsBucketMetric.builder()
                        .count(periodStarted ? convRangeTotal : null)
                        .exactConvertedAtCount(periodStarted ? totalExact : null)
                        .meetingDateFallbackCount(periodStarted ? totalMeetingFallback : null)
                        .leadUpdatedAtFallbackCount(periodStarted ? totalLeadUpdatedFallback : null)
                        .build())
                .sipStart(rSipStart)
                .sipStop(rSipStop)
                .lumpsum(rLumpsum)
                .changeOfBroker(rCob)
                .redeem(rRedeem)
                .businessGeneratedTotal(rTotal)
                .build();

        List<String> warnings = new ArrayList<>();
        if (anyIncompleteHistoryMonth) {
            warnings.add("INCOMPLETE_ASSIGNMENT_HISTORY: One or more months lack complete client_assignment_histories baseline records; affected coverage points are returned as null with dataStatus=INCOMPLETE_HISTORY.");
        }
        if (rangeMissingClientOwners > 0L) {
            warnings.add("INCOMPLETE_CLIENT_CREATION_OWNERSHIP: " + rangeMissingClientOwners
                    + " client(s) created in the requested range lack client_assignment_histories at creation date and created_by_sales_person_id; ownership is not fabricated from current sales_person_id.");
        }
        if (periodStarted) {
            if (earliestBiz == null) {
                warnings.add("HISTORICAL_BUSINESS_COVERAGE_UNVERIFIED: No verified business records exist in the database, and no independent coverage metadata exists to confirm zero activity.");
            } else {
                warnings.add("HISTORICAL_BUSINESS_COVERAGE_UNVERIFIED: No independent coverage watermark or retention metadata exists in the database to confirm complete business-data history; earliest observed verified business date (" + earliestBiz + ") is informational only and does not prove completeness on or after that date.");
            }
        }
        if (totalMeetingFallback > 0 || totalLeadUpdatedFallback > 0) {
            warnings.add("LEGACY_CONVERSION_DATE_FALLBACK_USED: No dedicated workflowUpdatedAt column exists in the schema; legacy CONVERTED leads without converted_at use matching conversion meeting_date followed by leads.updated_at.");
        }
        if (totalUnattributed > 0) {
            warnings.add("UNATTRIBUTED_LEGACY_CONVERSIONS: Some legacy CONVERTED leads lack converted_at, conversion meeting_date, and updated_at.");
        }
        if (anyIncompleteBusinessAmount || (periodStarted && !allComplete(rangePeriod))) {
            warnings.add("INCOMPLETE_BUSINESS_AMOUNTS: One or more qualifying business items have NULL amounts or incomplete historical coverage; missingAmountCount and isComplete=false are reported without fabricating zero values.");
        }
        if (unsplitLegacyVerifications > 0) {
            warnings.add("UNSPLIT_LEGACY_MULTI_CATEGORY_VERIFICATIONS: " + unsplitLegacyVerifications
                    + " legacy verified meeting(s) have multiple comma-separated categories without item-level rows and are excluded from per-category sums to avoid double counting or fabrication.");
        }
        if (!periodStarted) {
            warnings.add("FUTURE_REPORTING_PERIOD: The requested fromDate is after current IST date (" + todayIst + "); bucket metrics are returned as null.");
        }

        String scopeMode = resolveScopeMode(req, scopedRmScIds);
        log.info("RM_TL dynamic analytics executed: callerId={}, scopeMode={}, scopedMembers={}, from={}, to={}, granularity={}, buckets={}, durationMs={}",
                scope.caller().id(), scopeMode, scopedRmScIds.size(), fromDate, toDate, granularity, buckets.size(),
                System.currentTimeMillis() - startMs);

        return RmTlAnalyticsResponse.builder()
                .fromDate(fromDate)
                .toDate(toDate)
                .granularity(granularity)
                .rangeSummary(rangeSummary)
                .buckets(buckets)
                .scope(ScopeMetadata.builder()
                        .requestMode("DYNAMIC")
                        .fromDate(fromDate)
                        .toDate(toDate)
                        .granularity(granularity)
                        .callerUserId(scope.caller().id())
                        .callerEmployeeCode(scope.caller().employeeCode())
                        .callerName(scope.caller().getFullName())
                        .scopeMode(scopeMode)
                        .effectiveMemberIds(new ArrayList<>(scopedRmScIds))
                        .activeRmCount(scope.effectiveRms().size())
                        .activeScCount(scope.effectiveScs().size())
                        .calendarYear(null)
                        .timeZone(DateTimeUtil.DEFAULT_ZONE.getId())
                        .anchorDate(todayIst)
                        .wtdFromDate(null)
                        .wtdToDate(null)
                        .ytdFromDate(null)
                        .ytdToDate(null)
                        .businessDataStartDate(null)
                        .businessDataPeriodStarted(periodStarted)
                        .appliedMeetingModes(eligibleModes)
                        .build())
                .dataCoverage(DataCoverageMetadata.builder()
                        .earliestAssignmentHistoryDate(baselineStats.earliestAssignmentHistoryDate())
                        .earliestVerifiedBusinessDate(bounds.earliestVerifiedBusinessDate())
                        .earliestClientCreatedDate(bounds.earliestClientCreatedDate())
                        .totalActiveClients(baselineStats.totalActiveClients())
                        .activeClientsWithHistory(baselineStats.activeClientsWithHistory())
                        .activeClientsWithoutHistory(baselineStats.activeClientsWithoutHistory())
                        .assignmentHistoryCompleteForCurrentDate(
                                baselineStats.earliestAssignmentHistoryDate() != null
                                        && baselineStats.activeClientsWithoutHistory() == 0L)
                        .clientCreationOwnershipComplete(rangeMissingClientOwners == 0L)
                        .missingClientCreationOwnershipCount(rangeMissingClientOwners)
                        .historicalBusinessCoverageComplete(historicalBusinessCoverageComplete)
                        .historicalBusinessCoverageStatus(COVERAGE_STATUS_UNVERIFIED)
                        .conversionFallbackPolicy(CONVERSION_POLICY)
                        .unsplitMultiCategoryLegacyVerifications(unsplitLegacyVerifications)
                        .businessDataPeriodStarted(periodStarted)
                        .businessDataComplete(periodStarted
                                && historicalBusinessCoverageComplete
                                && !anyIncompleteBusinessAmount
                                && allComplete(rangePeriod)
                                && unsplitLegacyVerifications == 0L)
                        .build())
                .warnings(warnings)
                .convertedLeads(ConvertedLeadsSummary.builder()
                        .thisWeek(0L)
                        .thisMonth(0L)
                        .lastMonth(0L)
                        .exactConvertedAtCount(totalExact)
                        .meetingDateFallbackCount(totalMeetingFallback)
                        .leadUpdatedAtFallbackCount(totalLeadUpdatedFallback)
                        .unattributedLegacyCount(totalUnattributed)
                        .monthlyTrend(convertedLeadsMonthlyTrend)
                        .build())
                .clientTrendMonthly(clientTrendMonthly)
                .contactCoverageMonthly(contactCoverageMonthly)
                .businessGenerated(BusinessGeneratedSummary.builder()
                        .wtd(null)
                        .ytd(null)
                        .range(rangePeriod)
                        .build())
                .sipTrendMonthly(sipTrendMonthly)
                .businessTrendMonthly(businessTrendMonthly)
                .meetingConductedTrendMonthly(meetingConductedMonthly)
                .build();
    }

    /**
     * Backward-compatible legacy calendar-year mode ({year, anchorDate}).
     * Hardcoded 2026-11-28 business cutoff has been completely removed.
     */
    private RmTlAnalyticsResponse handleLegacyAnalytics(
            RmTlAnalyticsRequest req,
            ResolvedHierarchyScope scope,
            Set<Long> scopedRmScIds,
            List<String> eligibleModes,
            long startMs) {
        LocalDate anchorDate = req.getAnchorDate() != null
                ? req.getAnchorDate()
                : DateTimeUtil.today(applicationClock);
        int calendarYear = req.getYear() != null ? req.getYear() : anchorDate.getYear();
        if (calendarYear < 2000 || calendarYear > 2100) {
            throw new BadRequestException("Year must be between 2000 and 2100.");
        }

        YearMonth anchorYm = YearMonth.from(anchorDate);
        LocalDate yearStart = LocalDate.of(calendarYear, 1, 1);
        LocalDate yearEnd = LocalDate.of(calendarYear, 12, 31);

        LocalDate wtdFrom = DateTimeUtil.startOfWeekMonday(anchorDate);
        LocalDate wtdTo = anchorDate;
        boolean wtdPeriodStarted = !wtdTo.isBefore(wtdFrom);

        LocalDate ytdTo = calendarYear < anchorDate.getYear()
                ? yearEnd
                : (calendarYear == anchorDate.getYear() ? anchorDate : null);
        LocalDate ytdFrom = yearStart;
        boolean ytdPeriodStarted = ytdTo != null && !ytdTo.isBefore(ytdFrom);

        boolean businessDataPeriodStarted = wtdPeriodStarted || ytdPeriodStarted;
        LocalDate bizQueryStart = wtdFrom;
        LocalDate bizQueryEnd = wtdTo;
        if (ytdPeriodStarted) {
            bizQueryStart = ytdFrom.isBefore(bizQueryStart) ? ytdFrom : bizQueryStart;
            bizQueryEnd = ytdTo.isAfter(bizQueryEnd) ? ytdTo : bizQueryEnd;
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

        AssignmentHistoryBaselineStats baselineStats =
                analyticsRepository.findAssignmentHistoryBaselineStats(anchorDate);
        DataAvailabilityBounds bounds = analyticsRepository.findDataAvailabilityBounds();

        Map<String, MonthlyContactCoverageRow> coverageByMonth = new LinkedHashMap<>();
        if (!scopedRmScIds.isEmpty() && !nonFutureWindows.isEmpty()) {
            for (MonthlyContactCoverageRow row : analyticsRepository.aggregateMonthlyContactCoverage(
                    scopedRmScIds, nonFutureWindows, eligibleModes)) {
                coverageByMonth.put(row.monthKey(), row);
            }
        }

        Map<String, Map<String, MonthlyBusinessCategoryRow>> bizByMonthAndCat = new LinkedHashMap<>();
        Map<String, CategoryAccumulator> wtdAcc = newCategoryAccumulatorMap();
        Map<String, CategoryAccumulator> ytdAcc = newCategoryAccumulatorMap();
        long unsplitLegacyVerifications = 0L;
        if (!scopedRmScIds.isEmpty() && !bizQueryEnd.isBefore(bizQueryStart)) {
            List<MonthlyBusinessCategoryRow> bizRows = analyticsRepository.aggregateBusinessByMonthAndCategory(
                    scopedRmScIds, bizQueryStart, bizQueryEnd,
                    wtdFrom, wtdTo,
                    ytdPeriodStarted ? ytdFrom : null,
                    ytdPeriodStarted ? ytdTo : null,
                    eligibleModes);
            for (MonthlyBusinessCategoryRow r : bizRows) {
                if (CAT_UNSPLIT_LEGACY.equals(r.category())) {
                    unsplitLegacyVerifications += r.monthItemCount();
                    continue;
                }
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
        }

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
        Map<String, long[]> convByMonth = new LinkedHashMap<>();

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
                            // UNATTRIBUTED counted above
                        }
                    }
                }
            }
        }

        Map<String, MonthlyMeetingConductedRow> meetingsByMonth = new LinkedHashMap<>();
        if (!scopedRmScIds.isEmpty() && !meetingQueryEnd.isBefore(yearStart)) {
            for (MonthlyMeetingConductedRow r : analyticsRepository.aggregateConductedMeetingsMonthly(
                    scopedRmScIds, yearStart, meetingQueryEnd, eligibleModes)) {
                meetingsByMonth.put(r.monthKey(), r);
            }
        }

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
                addFutureMonthlyPoints(key, label, contactCoverageMonthly, clientTrendMonthly,
                        convertedLeadsMonthlyTrend, sipTrendMonthly, businessTrendMonthly, meetingConductedMonthly);
                continue;
            }

            LocalDate monthEnd = ym.equals(anchorYm) ? anchorDate : ym.atEndOfMonth();
            MonthlyContactCoverageRow cov = coverageByMonth.get(key);
            long missingBaseline = cov != null ? cov.missingBaselineClientCount() : baselineStats.activeClientsWithoutHistory();
            boolean histComplete = baselineStats.earliestAssignmentHistoryDate() != null
                    && !monthEnd.isBefore(baselineStats.earliestAssignmentHistoryDate())
                    && missingBaseline == 0L;
            if (!histComplete) {
                anyIncompleteHistoryMonth = true;
            }
            contactCoverageMonthly.add(buildCoveragePoint(key, label, cov, missingBaseline, histComplete));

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

            MonthlyMeetingConductedRow mr = meetingsByMonth.get(key);
            meetingConductedMonthly.add(MeetingConductedMonthlyPoint.builder()
                    .month(key).label(label).isFuture(false)
                    .distinctClientMeetings(mr != null ? mr.distinctClientMeetings() : 0L)
                    .distinctLeadMeetings(mr != null ? mr.distinctLeadMeetings() : 0L)
                    .distinctCombinedMeetings(mr != null ? mr.distinctCombinedMeetings() : 0L)
                    .build());
        }

        BusinessPeriodCategories wtdCategories = BusinessPeriodCategories.builder()
                .fromDate(wtdFrom)
                .toDate(wtdTo)
                .dataPeriodStarted(wtdPeriodStarted)
                .sipStart(wtdAcc.get(CAT_SIP_START).toMetric())
                .sipStop(wtdAcc.get(CAT_SIP_STOP).toMetric())
                .lumpsum(wtdAcc.get(CAT_LUMPSUM).toMetric())
                .changeOfBroker(wtdAcc.get(CAT_CHANGE_OF_BROKER).toMetric())
                .redeem(wtdAcc.get(CAT_REDEEM).toMetric())
                .total(rollupCategoryTotal(wtdAcc))
                .build();
        BusinessPeriodCategories ytdCategories = BusinessPeriodCategories.builder()
                .fromDate(ytdPeriodStarted ? ytdFrom : null)
                .toDate(ytdPeriodStarted ? ytdTo : null)
                .dataPeriodStarted(ytdPeriodStarted)
                .sipStart(ytdAcc.get(CAT_SIP_START).toMetric())
                .sipStop(ytdAcc.get(CAT_SIP_STOP).toMetric())
                .lumpsum(ytdAcc.get(CAT_LUMPSUM).toMetric())
                .changeOfBroker(ytdAcc.get(CAT_CHANGE_OF_BROKER).toMetric())
                .redeem(ytdAcc.get(CAT_REDEEM).toMetric())
                .total(rollupCategoryTotal(ytdAcc))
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

        boolean legacyHistBizComplete = false;
        warnings.add(bounds.earliestVerifiedBusinessDate() == null
                ? "HISTORICAL_BUSINESS_COVERAGE_UNVERIFIED: No verified business records exist in the database, and no independent coverage metadata exists to confirm zero activity."
                : "HISTORICAL_BUSINESS_COVERAGE_UNVERIFIED: No independent coverage watermark or retention metadata exists in the database to confirm complete business-data history; earliest observed verified business date (" + bounds.earliestVerifiedBusinessDate() + ") is informational only and does not prove completeness on or after that date.");

        String scopeMode = resolveScopeMode(req, scopedRmScIds);
        log.info("RM_TL legacy analytics executed: callerId={}, scopeMode={}, scopedMembers={}, year={}, durationMs={}",
                scope.caller().id(), scopeMode, scopedRmScIds.size(), calendarYear,
                System.currentTimeMillis() - startMs);

        return RmTlAnalyticsResponse.builder()
                .fromDate(yearStart)
                .toDate(yearEnd)
                .granularity(null)
                .rangeSummary(null)
                .buckets(null)
                .scope(ScopeMetadata.builder()
                        .requestMode("LEGACY")
                        .fromDate(yearStart)
                        .toDate(yearEnd)
                        .granularity(null)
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
                        .ytdFromDate(ytdPeriodStarted ? ytdFrom : null)
                        .ytdToDate(ytdPeriodStarted ? ytdTo : null)
                        .businessDataStartDate(null)
                        .businessDataPeriodStarted(businessDataPeriodStarted)
                        .appliedMeetingModes(eligibleModes)
                        .build())
                .dataCoverage(DataCoverageMetadata.builder()
                        .earliestAssignmentHistoryDate(baselineStats.earliestAssignmentHistoryDate())
                        .earliestVerifiedBusinessDate(bounds.earliestVerifiedBusinessDate())
                        .earliestClientCreatedDate(bounds.earliestClientCreatedDate())
                        .totalActiveClients(baselineStats.totalActiveClients())
                        .activeClientsWithHistory(baselineStats.activeClientsWithHistory())
                        .activeClientsWithoutHistory(baselineStats.activeClientsWithoutHistory())
                        .assignmentHistoryCompleteForCurrentDate(
                                baselineStats.earliestAssignmentHistoryDate() != null
                                        && baselineStats.activeClientsWithoutHistory() == 0L)
                        .clientCreationOwnershipComplete(true)
                        .missingClientCreationOwnershipCount(0L)
                        .historicalBusinessCoverageComplete(legacyHistBizComplete)
                        .historicalBusinessCoverageStatus(COVERAGE_STATUS_UNVERIFIED)
                        .conversionFallbackPolicy(CONVERSION_POLICY)
                        .unsplitMultiCategoryLegacyVerifications(unsplitLegacyVerifications)
                        .businessDataPeriodStarted(businessDataPeriodStarted)
                        .businessDataComplete(legacyHistBizComplete
                                && !anyIncompleteBusinessAmount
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
                        .range(null)
                        .build())
                .sipTrendMonthly(sipTrendMonthly)
                .businessTrendMonthly(businessTrendMonthly)
                .meetingConductedTrendMonthly(meetingConductedMonthly)
                .build();
    }

    /**
     * Generates Asia/Kolkata dynamic reporting buckets strictly covering [fromDate, toDate],
     * including partial first and last buckets, with zero hardcoded bucket counts.
     */
    public List<DynamicBucketWindow> generateBuckets(
            LocalDate fromDate,
            LocalDate toDate,
            AnalyticsGranularity granularity,
            LocalDate todayIst) {
        List<DynamicBucketWindow> buckets = new ArrayList<>();
        LocalDate cur = fromDate;
        while (!cur.isAfter(toDate)) {
            LocalDate bucketEnd;
            String bucketKey;
            String lookupKey;
            String label;
            boolean partial;

            switch (granularity) {
                case DAILY -> {
                    bucketEnd = cur;
                    bucketKey = cur.toString();
                    lookupKey = cur.toString();
                    label = cur.format(DAY_LABEL_FORMATTER);
                    partial = false;
                }
                case WEEKLY -> {
                    LocalDate monday = cur.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                    LocalDate sunday = cur.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
                    bucketEnd = sunday.isAfter(toDate) ? toDate : sunday;
                    bucketKey = cur + "_" + bucketEnd;
                    lookupKey = monday.toString();
                    label = cur.format(DAY_LABEL_FORMATTER) + " - " + bucketEnd.format(DAY_LABEL_FORMATTER);
                    partial = cur.getDayOfWeek() != DayOfWeek.MONDAY || bucketEnd.getDayOfWeek() != DayOfWeek.SUNDAY;
                }
                case MONTHLY -> {
                    YearMonth ym = YearMonth.from(cur);
                    LocalDate monthEnd = ym.atEndOfMonth();
                    bucketEnd = monthEnd.isAfter(toDate) ? toDate : monthEnd;
                    bucketKey = ym.toString();
                    lookupKey = ym.toString();
                    label = ym.format(MONTH_LABEL_FORMATTER);
                    partial = cur.getDayOfMonth() != 1 || bucketEnd.getDayOfMonth() != ym.lengthOfMonth();
                }
                default -> throw new BadRequestException("Unsupported granularity: " + granularity);
            }

            boolean isFuture = cur.isAfter(todayIst);
            buckets.add(new DynamicBucketWindow(bucketKey, lookupKey, label, cur, bucketEnd, partial, isFuture));
            cur = bucketEnd.plusDays(1);
        }
        return buckets;
    }

    private List<YearMonth> listOverlappingMonths(LocalDate fromDate, LocalDate toDate) {
        List<YearMonth> months = new ArrayList<>();
        YearMonth cur = YearMonth.from(fromDate);
        YearMonth end = YearMonth.from(toDate);
        while (!cur.isAfter(end)) {
            months.add(cur);
            cur = cur.plusMonths(1);
        }
        return months;
    }

    private List<MonthWindow> buildClampedMonthWindows(
            List<YearMonth> months, LocalDate fromDate, LocalDate toDate, LocalDate todayIst) {
        YearMonth todayYm = YearMonth.from(todayIst);
        List<MonthWindow> windows = new ArrayList<>();
        for (YearMonth ym : months) {
            if (ym.isAfter(todayYm)) {
                continue;
            }
            LocalDate start = ym.atDay(1).isBefore(fromDate) ? fromDate : ym.atDay(1);
            LocalDate end = ym.atEndOfMonth().isAfter(toDate) ? toDate : ym.atEndOfMonth();
            if (end.isAfter(todayIst)) {
                end = todayIst;
            }
            if (!end.isBefore(start)) {
                windows.add(new MonthWindow(ym.toString(), ym, start, end));
            }
        }
        return windows;
    }

    private void addFutureMonthlyPoints(
            String key,
            String label,
            List<ContactCoverageMonthlyPoint> contactCoverageMonthly,
            List<ConvertedLeadMonthlyPoint> clientTrendMonthly,
            List<ConvertedLeadMonthlyTrendItem> convertedLeadsMonthlyTrend,
            List<SipTrendMonthlyPoint> sipTrendMonthly,
            List<BusinessTrendMonthlyPoint> businessTrendMonthly,
            List<MeetingConductedMonthlyPoint> meetingConductedMonthly) {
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
    }

    private ContactCoverageMonthlyPoint buildCoveragePoint(
            String key, String label, MonthlyContactCoverageRow cov, long missingBaseline, boolean histComplete) {
        if (!histComplete) {
            return ContactCoverageMonthlyPoint.builder()
                    .month(key).label(label).isFuture(false)
                    .coverageComplete(false).dataStatus("INCOMPLETE_HISTORY")
                    .totalMeetings(null).uniqueClientsMet(null).clientsNotMet(null)
                    .physicalUniqueClients(null).phoneUniqueClients(null)
                    .eligibleClients(null).contactedClients(null).coveragePercent(null)
                    .missingBaselineClientCount(missingBaseline)
                    .build();
        }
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
        return ContactCoverageMonthlyPoint.builder()
                .month(key).label(label).isFuture(false)
                .coverageComplete(true).dataStatus("COMPLETE")
                .totalMeetings(totalMtgs)
                .uniqueClientsMet(cont)
                .clientsNotMet(notMet)
                .physicalUniqueClients(physicalUnique)
                .phoneUniqueClients(phoneUnique)
                .eligibleClients(elig).contactedClients(cont).coveragePercent(pct)
                .missingBaselineClientCount(0L)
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

    private BusinessCategoryMetric toMetricFromAcc(CategoryAccumulator acc) {
        if (acc == null) {
            return toMetric(0L, 0L, BigDecimal.ZERO);
        }
        return acc.toMetric();
    }

    private BusinessCategoryMetric rollupCategoryTotal(Map<String, CategoryAccumulator> catMap) {
        long items = 0L;
        long missing = 0L;
        BigDecimal sum = BigDecimal.ZERO;
        for (String cat : new String[]{CAT_SIP_START, CAT_SIP_STOP, CAT_LUMPSUM, CAT_CHANGE_OF_BROKER, CAT_REDEEM}) {
            CategoryAccumulator acc = catMap.get(cat);
            if (acc != null) {
                items += acc.itemCount;
                missing += acc.missingCount;
                if (acc.nonNullSum != null) {
                    sum = sum.add(acc.nonNullSum);
                }
            }
        }
        return toMetric(items, missing, sum);
    }

    /**
     * Marks a business metric with {@code historicalCoverageStatus = UNVERIFIED} because no independent
     * coverage watermark or retention metadata exists in the schema to prove complete history from
     * any date (including {@code MIN(meeting_date)}). Never converts unknown history into {@code 0.00}
     * and never hides missing amounts behind historical uncertainty.
     */
    private BusinessCategoryMetric applyUnverifiedHistoricalCoverage(BusinessCategoryMetric metric) {
        if (metric == null) {
            return null;
        }
        boolean hasMissingAmounts = metric.getMissingAmountCount() > 0L;
        BigDecimal effectiveAmount = metric.getItemCount() == 0L ? null : metric.getAmount();
        return BusinessCategoryMetric.builder()
                .amount(effectiveAmount)
                .itemCount(metric.getItemCount())
                .missingAmountCount(metric.getMissingAmountCount())
                .amountsComplete(!hasMissingAmounts)
                .historicalCoverageStatus(COVERAGE_STATUS_UNVERIFIED)
                .isComplete(false)
                .dataStatus(hasMissingAmounts ? STATUS_INCOMPLETE_BOTH : STATUS_UNVERIFIED_HISTORY)
                .build();
    }

    private BusinessCategoryMetric toMetric(long itemCount, long missingCount, BigDecimal nonNullSum) {
        if (itemCount == 0L) {
            return BusinessCategoryMetric.builder()
                    .amount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                    .itemCount(0L)
                    .missingAmountCount(0L)
                    .amountsComplete(true)
                    .historicalCoverageStatus(COVERAGE_STATUS_UNVERIFIED)
                    .isComplete(true)
                    .dataStatus(STATUS_COMPLETE)
                    .build();
        }
        if (missingCount == itemCount) {
            return BusinessCategoryMetric.builder()
                    .amount(null)
                    .itemCount(itemCount)
                    .missingAmountCount(missingCount)
                    .amountsComplete(false)
                    .historicalCoverageStatus(COVERAGE_STATUS_UNVERIFIED)
                    .isComplete(false)
                    .dataStatus(STATUS_INCOMPLETE_AMOUNTS)
                    .build();
        }
        BigDecimal scaled = (nonNullSum == null ? BigDecimal.ZERO : nonNullSum)
                .setScale(2, RoundingMode.HALF_UP);
        return BusinessCategoryMetric.builder()
                .amount(scaled)
                .itemCount(itemCount)
                .missingAmountCount(missingCount)
                .amountsComplete(missingCount == 0L)
                .historicalCoverageStatus(COVERAGE_STATUS_UNVERIFIED)
                .isComplete(missingCount == 0L)
                .dataStatus(missingCount == 0L ? STATUS_COMPLETE : STATUS_INCOMPLETE_AMOUNTS)
                .build();
    }

    private boolean allComplete(BusinessPeriodCategories c) {
        return c.getSipStart() != null && c.getSipStart().isComplete()
                && c.getSipStop() != null && c.getSipStop().isComplete()
                && c.getLumpsum() != null && c.getLumpsum().isComplete()
                && c.getChangeOfBroker() != null && c.getChangeOfBroker().isComplete()
                && c.getRedeem() != null && c.getRedeem().isComplete();
    }

    public record DynamicBucketWindow(
            String bucketKey,
            String lookupKey,
            String label,
            LocalDate startDate,
            LocalDate endDate,
            boolean isPartial,
            boolean isFuture
    ) {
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
