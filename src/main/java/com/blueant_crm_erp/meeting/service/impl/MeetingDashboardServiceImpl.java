package com.blueant_crm_erp.meeting.service.impl;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.common.dto.response.PageResponse;
import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeClientMetricsProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeMeetingAggregateProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeSalesScopeAggregateProjection;
import com.blueant_crm_erp.meeting.dto.projection.WeeklyCountProjection;
import com.blueant_crm_erp.meeting.dto.request.ConversionDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.WeeklyMeetingProspectDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.response.ClientBusinessDetailItem;
import com.blueant_crm_erp.meeting.dto.response.ClientPortfolioMetrics;
import com.blueant_crm_erp.meeting.dto.response.ClientPortfolioMetrics.MonthlyAmountTrendPoint;
import com.blueant_crm_erp.meeting.dto.response.ConversionDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse.ClientConversionMetrics;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse.ContactStatus30DaysMetrics;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse.CumulativeMeetingThresholdPoint;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse.MeetingPeriodMetrics;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse.MonthlyTrendPoint;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse.RmTlExecutiveSummary;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse.SalesScopeDashboardMetrics;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse.WeeklyTrendPoint;
import com.blueant_crm_erp.meeting.dto.response.MeetingSummaryResponse;
import com.blueant_crm_erp.meeting.dto.response.MemberMeetingPerformanceResponse;
import com.blueant_crm_erp.meeting.dto.response.PendingTaskItemResponse;
import com.blueant_crm_erp.meeting.dto.response.ProspectDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.RmTlClientDrilldownItemResponse;
import com.blueant_crm_erp.meeting.dto.response.TeamMeetingPerformanceResponse;
import com.blueant_crm_erp.meeting.dto.response.WeeklyMeetingProspectItemResponse;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.mapper.MeetingMapper;
import com.blueant_crm_erp.meeting.repository.MeetingDashboardRepositoryCustom.ClientBusinessDetailsResult;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.service.MeetingDashboardService;
import com.blueant_crm_erp.meeting.service.SalesHierarchyScopeResolver;
import com.blueant_crm_erp.meeting.service.SalesHierarchyScopeResolver.ResolvedHierarchyScope;
import com.blueant_crm_erp.meeting.specification.MeetingSearchSpecification;
import com.blueant_crm_erp.meeting.specification.SalesDashboardCriteria;
import com.blueant_crm_erp.meeting.specification.SalesDashboardDateUtil;
import com.blueant_crm_erp.meeting.specification.SalesDashboardDateUtil.WeekWindow;
import com.blueant_crm_erp.user.dto.projection.HierarchyMemberProjection;
import com.blueant_crm_erp.util.date.DateTimeUtil;
import com.blueant_crm_erp.util.meeting.MeetingSearchCriteriaHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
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
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-only, role-scoped Prospect Meeting dashboard implementation using bounded
 * hierarchy queries and single-query grouped aggregations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MeetingDashboardServiceImpl implements MeetingDashboardService {

    private static final long SLOW_QUERY_THRESHOLD_MS = 500L;
    private static final DateTimeFormatter TREND_LABEL_FORMATTER =
            DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private static final Set<String> ALLOWED_PROSPECT_SORT_KEYS = Set.of(
            "id", "leadId", "leadCode", "clientName", "leadStatus", "leadStage",
            "priority", "assignedAt", "assignmentDate", "lastUpdatedDate",
            "completedMeetingsLast30Days", "completedMeetingsCount", "createdAt", "assignedEmployeeName"
    );

    private static final Set<String> ALLOWED_CONVERSION_SORT_KEYS = Set.of(
            "id", "leadId", "leadCode", "clientName", "convertedAt", "convertedEmployeeName"
    );

    private static final Set<String> ALLOWED_PENDING_TASK_SORT_KEYS = Set.of(
            "id", "leadId", "taskType", "leadCode", "clientName",
            "dueDate", "lastUpdatedDate", "meetingDate", "assignedEmployeeName"
    );

    private static final Set<String> ALLOWED_WEEKLY_MEETING_SORT_KEYS = Set.of(
            "id", "leadId", "meetingDate", "leadCode", "clientName",
            "weekMeetingsCount", "assignedEmployeeName"
    );

    private static final Set<String> ALLOWED_RM_TL_CLIENT_SORT_KEYS = Set.of(
            "id", "clientId", "clientCode", "clientName", "clientStatus",
            "assignmentDate", "currentRmName", "currentScName", "ownerName"
    );

    private final SalesHierarchyScopeResolver scopeResolver;
    private final MeetingRepository meetingRepository;
    private final MeetingMapper meetingMapper;
    private final Clock applicationClock;

    @Override
    @Transactional(readOnly = true)
    public MeetingDashboardSummaryResponse getDashboardSummary(MeetingDashboardRequest request) {
        long startMs = System.currentTimeMillis();
        MeetingDashboardRequest effectiveRequest = validateRequest(request);
        ResolvedHierarchyScope scope = scopeResolver.resolveScope(effectiveRequest);
        boolean isRmTl = scope.isRmTlCaller();

        Set<Long> aggregateTargetIds = new LinkedHashSet<>(scope.effectiveEmployeeIds());
        aggregateTargetIds.add(scope.caller().id());

        Set<Long> salesScopeTargetIds = new LinkedHashSet<>(isRmTl ? aggregateTargetIds : scope.effectiveSmIds());
        salesScopeTargetIds.add(scope.caller().id());

        LocalDate today = DateTimeUtil.today(applicationClock);
        List<YearMonth> trendMonths = DateTimeUtil.last4CalendarMonths(today);
        List<WeekWindow> weekWindows = SalesDashboardDateUtil.calendarWeeksFrom(
                SalesDashboardCriteria.WEEKLY_TREND_START_DATE, today);
        List<String> eligibleModes = SalesDashboardCriteria.resolveEligibleModeNames(effectiveRequest.getMeetingModes());

        Map<Long, EmployeeMeetingAggregateProjection> metricsByEmp = fetchMetricsByEmployee(
                aggregateTargetIds, effectiveRequest);
        Map<Long, EmployeeSalesScopeAggregateProjection> salesMetricsByEmp = fetchSalesMetricsByEmployee(
                salesScopeTargetIds, today, effectiveRequest.getFromDate(), effectiveRequest.getToDate(),
                eligibleModes, effectiveRequest.getKeyword());

        Map<String, List<WeeklyCountProjection>> weeklyBySeries;
        if (weekWindows.isEmpty()) {
            weeklyBySeries = Map.of();
        } else if (isRmTl) {
            Map<String, Set<Long>> scopeSets = new LinkedHashMap<>();
            scopeSets.put("TEAM", scope.effectiveSmIds());
            scopeSets.put("RM", scope.effectiveRmIds());
            scopeSets.put("SC", scope.effectiveScIds());
            scopeSets.put("OWN", Set.of(scope.caller().id()));
            scopeSets.put("OVERALL", scope.effectiveEmployeeIds());
            weeklyBySeries = meetingRepository.aggregateWeeklyTrendsForScopes(
                    scopeSets,
                    SalesDashboardCriteria.WEEKLY_TREND_START_DATE,
                    today,
                    eligibleModes,
                    effectiveRequest.getKeyword());
        } else {
            weeklyBySeries = meetingRepository.aggregateWeeklyTrends(
                    scope.effectiveSmIds(),
                    scope.caller().id(),
                    SalesDashboardCriteria.WEEKLY_TREND_START_DATE,
                    today,
                    eligibleModes,
                    effectiveRequest.getKeyword());
        }
        List<WeeklyTrendPoint> teamWeeklyConversions = buildWeeklyTrendPoints(
                weekWindows,
                weeklyBySeries.getOrDefault("TEAM_CONV", List.of()));
        List<WeeklyTrendPoint> teamWeeklyConductedProspects = buildWeeklyTrendPoints(
                weekWindows,
                weeklyBySeries.getOrDefault("TEAM_COND", List.of()));
        List<WeeklyTrendPoint> ownWeeklyConversions = buildWeeklyTrendPoints(
                weekWindows,
                weeklyBySeries.getOrDefault("OWN_CONV", List.of()));
        List<WeeklyTrendPoint> ownWeeklyConductedProspects = buildWeeklyTrendPoints(
                weekWindows,
                weeklyBySeries.getOrDefault("OWN_COND", List.of()));

        MetricAccumulator combined = accumulateMeetings(scope.effectiveEmployeeIds(), metricsByEmp);
        MetricAccumulator own = accumulateMeetings(List.of(scope.caller().id()), metricsByEmp);

        SalesScopeDashboardMetrics teamMetrics = buildSalesScopeDashboardMetrics(
                scope.effectiveSms().size(),
                scope.effectiveSmIds(),
                salesMetricsByEmp,
                trendMonths,
                teamWeeklyConversions,
                teamWeeklyConductedProspects);

        SalesScopeDashboardMetrics ownDashboardMetrics = buildSalesScopeDashboardMetrics(
                1,
                List.of(scope.caller().id()),
                salesMetricsByEmp,
                trendMonths,
                ownWeeklyConversions,
                ownWeeklyConductedProspects);

        MeetingDashboardSummaryResponse.RoleHierarchyGroupSummary rmTeamMetrics = null;
        MeetingDashboardSummaryResponse.RoleHierarchyGroupSummary scTeamMetrics = null;
        MeetingDashboardSummaryResponse.RoleHierarchyGroupSummary overallHierarchyMetrics = null;
        ClientPortfolioMetrics rmTeamClientMetrics = null;
        ClientPortfolioMetrics scTeamClientMetrics = null;
        ClientPortfolioMetrics combinedTeamClientMetrics = null;
        RmTlExecutiveSummary executiveSummary = null;
        if (isRmTl) {
            Set<Long> rmIds = scope.effectiveRmIds();
            Set<Long> scIds = scope.effectiveScIds();
            Set<Long> rmScIds = resolveRmScMemberIds(scope);
            boolean hasMeetingModeFilter = effectiveRequest.getMeetingModes() != null
                    && !effectiveRequest.getMeetingModes().isEmpty();
            Map<Long, EmployeeClientMetricsProjection> clientMetricsByEmp = fetchClientMetricsByEmployee(
                    rmScIds, today, effectiveRequest.getFromDate(), effectiveRequest.getToDate(),
                    hasMeetingModeFilter, eligibleModes, effectiveRequest.getKeyword());

            rmTeamClientMetrics = accumulateClientMetrics(rmIds, clientMetricsByEmp, trendMonths);
            scTeamClientMetrics = accumulateClientMetrics(scIds, clientMetricsByEmp, trendMonths);
            combinedTeamClientMetrics = accumulateClientMetrics(rmScIds, clientMetricsByEmp, trendMonths);

            MetricAccumulator rmLeadMeetings = accumulateMeetings(rmIds, metricsByEmp);
            MetricAccumulator scLeadMeetings = accumulateMeetings(scIds, metricsByEmp);
            MetricAccumulator rmScLeadMeetings = accumulateMeetings(rmScIds, metricsByEmp);

            rmTeamMetrics = MeetingDashboardSummaryResponse.RoleHierarchyGroupSummary.builder()
                    .roleCode(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER)
                    .memberCount(rmIds.size())
                    .meetingMetrics(toOwnMeetingMetrics(rmLeadMeetings))
                    .dashboardMetrics(buildSalesScopeDashboardMetrics(
                            rmIds.size(),
                            rmIds,
                            salesMetricsByEmp,
                            trendMonths,
                            buildWeeklyTrendPoints(weekWindows, weeklyBySeries.getOrDefault("RM_CONV", List.of())),
                            buildWeeklyTrendPoints(weekWindows, weeklyBySeries.getOrDefault("RM_COND", List.of()))))
                    .clientPortfolioMetrics(rmTeamClientMetrics)
                    .build();

            scTeamMetrics = MeetingDashboardSummaryResponse.RoleHierarchyGroupSummary.builder()
                    .roleCode(BootstrapConstants.ROLE_SALES_COORDINATOR)
                    .memberCount(scIds.size())
                    .meetingMetrics(toOwnMeetingMetrics(scLeadMeetings))
                    .dashboardMetrics(buildSalesScopeDashboardMetrics(
                            scIds.size(),
                            scIds,
                            salesMetricsByEmp,
                            trendMonths,
                            buildWeeklyTrendPoints(weekWindows, weeklyBySeries.getOrDefault("SC_CONV", List.of())),
                            buildWeeklyTrendPoints(weekWindows, weeklyBySeries.getOrDefault("SC_COND", List.of()))))
                    .clientPortfolioMetrics(scTeamClientMetrics)
                    .build();

            overallHierarchyMetrics = MeetingDashboardSummaryResponse.RoleHierarchyGroupSummary.builder()
                    .roleCode(BootstrapConstants.ROLE_RM_TL)
                    .memberCount(scope.effectiveEmployeeIds().size())
                    .meetingMetrics(toOwnMeetingMetrics(combined))
                    .dashboardMetrics(buildSalesScopeDashboardMetrics(
                            scope.effectiveEmployeeIds().size(),
                            scope.effectiveEmployeeIds(),
                            salesMetricsByEmp,
                            trendMonths,
                            buildWeeklyTrendPoints(weekWindows, weeklyBySeries.getOrDefault("OVERALL_CONV", List.of())),
                            buildWeeklyTrendPoints(weekWindows, weeklyBySeries.getOrDefault("OVERALL_COND", List.of()))))
                    .build();

            executiveSummary = buildRmTlExecutiveSummary(
                    rmIds.size(),
                    scIds.size(),
                    teamMetrics,
                    rmScLeadMeetings,
                    combinedTeamClientMetrics
            );
        }

        long durationMs = System.currentTimeMillis() - startMs;
        logDashboardTiming("summary", scope, durationMs);

        return MeetingDashboardSummaryResponse.builder()
                .callerUserId(scope.caller().id())
                .callerEmployeeCode(scope.caller().employeeCode())
                .callerName(scope.caller().getFullName())
                .callerRoleCode(scope.callerRoleCode())
                .authorizedEmployeeCount(scope.authorizedEmployeeIds().size())
                .authorizedTeamCount(scope.authorizedSmTls().size())
                .totalMeetings(combined.totalMeetings)
                .scheduledMeetings(combined.scheduledMeetings)
                .completedMeetings(combined.completedMeetings)
                .rescheduledMeetings(combined.rescheduledMeetings)
                .cancelledMeetings(combined.cancelledMeetings)
                .noShowMeetings(combined.noShowMeetings)
                .notConductedMeetings(combined.notConductedMeetings)
                .pendingVerificationMeetings(combined.pendingVerificationMeetings)
                .verifiedMeetings(combined.verifiedMeetings)
                .rejectedMeetings(combined.rejectedMeetings)
                .clarificationMeetings(combined.clarificationMeetings)
                .ownMetrics(toOwnMeetingMetrics(own))
                .teamMetrics(teamMetrics)
                .ownDashboardMetrics(ownDashboardMetrics)
                .rmTeamMetrics(rmTeamMetrics)
                .scTeamMetrics(scTeamMetrics)
                .overallHierarchyMetrics(overallHierarchyMetrics)
                .rmTeamClientMetrics(rmTeamClientMetrics)
                .scTeamClientMetrics(scTeamClientMetrics)
                .combinedTeamClientMetrics(combinedTeamClientMetrics)
                .executiveSummary(executiveSummary)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MemberMeetingPerformanceResponse> getMemberPerformance(MeetingDashboardRequest request) {
        long startMs = System.currentTimeMillis();
        MeetingDashboardRequest effectiveRequest = validateRequest(request);
        ResolvedHierarchyScope scope = scopeResolver.resolveScope(effectiveRequest);

        List<HierarchyMemberProjection> targetMembers;
        if (scope.isRmTlCaller()) {
            targetMembers = new ArrayList<>();
            boolean includeCaller = !Boolean.TRUE.equals(effectiveRequest.getSmOnly())
                    && scope.effectiveEmployeeIds().contains(scope.caller().id());
            if (includeCaller) {
                targetMembers.add(scope.caller());
            }
            targetMembers.addAll(scope.effectiveSms());
        } else {
            targetMembers = scope.effectiveSms();
        }
        if (targetMembers.isEmpty()) {
            logDashboardTiming("member-performance", scope, System.currentTimeMillis() - startMs);
            return List.of();
        }

        Set<Long> memberIds = targetMembers.stream()
                .map(HierarchyMemberProjection::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        LocalDate today = DateTimeUtil.today(applicationClock);
        List<YearMonth> trendMonths = DateTimeUtil.last4CalendarMonths(today);
        List<String> eligibleModes = SalesDashboardCriteria.resolveEligibleModeNames(effectiveRequest.getMeetingModes());

        Map<Long, EmployeeMeetingAggregateProjection> metricsByEmp = fetchMetricsByEmployee(
                memberIds, effectiveRequest);
        Map<Long, EmployeeSalesScopeAggregateProjection> salesMetricsByEmp = fetchSalesMetricsByEmployee(
                memberIds, today, effectiveRequest.getFromDate(), effectiveRequest.getToDate(),
                eligibleModes, effectiveRequest.getKeyword());
        boolean hasMeetingModeFilter = effectiveRequest.getMeetingModes() != null
                && !effectiveRequest.getMeetingModes().isEmpty();
        Map<Long, EmployeeClientMetricsProjection> clientMetricsByEmp = scope.isRmTlCaller()
                ? fetchClientMetricsByEmployee(resolveRmScMemberIds(scope), today,
                        effectiveRequest.getFromDate(), effectiveRequest.getToDate(),
                        hasMeetingModeFilter, eligibleModes, effectiveRequest.getKeyword())
                : Map.of();

        List<MemberMeetingPerformanceResponse> result = targetMembers.stream()
                .map(member -> {
                    ClientPortfolioMetrics clientMetrics = scope.isRmTlCaller()
                            && !member.id().equals(scope.caller().id())
                            ? toClientPortfolioMetrics(clientMetricsByEmp.get(member.id()), trendMonths)
                            : null;
                    return toMemberResponse(
                            member,
                            metricsByEmp.get(member.id()),
                            salesMetricsByEmp.get(member.id()),
                            clientMetrics);
                })
                .toList();

        logDashboardTiming("member-performance", scope, System.currentTimeMillis() - startMs);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TeamMeetingPerformanceResponse> getTeamPerformance(MeetingDashboardRequest request) {
        long startMs = System.currentTimeMillis();
        MeetingDashboardRequest effectiveRequest = validateRequest(request);
        ResolvedHierarchyScope scope = scopeResolver.resolveScope(effectiveRequest);

        if (BootstrapConstants.ROLE_SALES_MANAGER.equals(scope.callerRoleCode())) {
            throw new AccessDeniedException("Sales Manager is not authorized to view team-level performance.");
        }

        List<HierarchyMemberProjection> targetTeams = scope.effectiveSmTls();
        if (targetTeams.isEmpty()) {
            logDashboardTiming("team-performance", scope, System.currentTimeMillis() - startMs);
            return List.of();
        }

        Set<Long> teamAndMemberIds = new LinkedHashSet<>();
        Set<Long> directSmUnionIds = new LinkedHashSet<>();
        for (HierarchyMemberProjection smTl : targetTeams) {
            teamAndMemberIds.add(smTl.id());
            if (scope.isRmTlCaller()) {
                directSmUnionIds.add(smTl.id());
            }
            for (HierarchyMemberProjection sm : scope.smsBySmTlId().getOrDefault(smTl.id(), List.of())) {
                if (scope.effectiveSmIds().contains(sm.id())) {
                    teamAndMemberIds.add(sm.id());
                    directSmUnionIds.add(sm.id());
                } else if (scope.effectiveEmployeeIds().contains(sm.id())) {
                    teamAndMemberIds.add(sm.id());
                }
            }
        }

        LocalDate today = DateTimeUtil.today(applicationClock);
        List<YearMonth> trendMonths = DateTimeUtil.last4CalendarMonths(today);
        List<String> eligibleModes = SalesDashboardCriteria.resolveEligibleModeNames(effectiveRequest.getMeetingModes());

        Map<Long, EmployeeMeetingAggregateProjection> metricsByEmp = fetchMetricsByEmployee(
                teamAndMemberIds, effectiveRequest);
        Map<Long, EmployeeSalesScopeAggregateProjection> salesMetricsByEmp = fetchSalesMetricsByEmployee(
                directSmUnionIds, today, effectiveRequest.getFromDate(), effectiveRequest.getToDate(),
                eligibleModes, effectiveRequest.getKeyword());
        boolean hasMeetingModeFilter = effectiveRequest.getMeetingModes() != null
                && !effectiveRequest.getMeetingModes().isEmpty();
        int clientBusinessLimit = effectiveRequest.getClientBusinessLimit() != null
                ? effectiveRequest.getClientBusinessLimit()
                : MeetingSearchCriteriaHelper.MAX_PAGE_SIZE;
        Set<Long> rmScMemberIds = scope.isRmTlCaller() ? resolveRmScMemberIds(scope) : Set.of();
        Map<Long, EmployeeClientMetricsProjection> clientMetricsByEmp = scope.isRmTlCaller()
                ? fetchClientMetricsByEmployee(rmScMemberIds, today,
                        effectiveRequest.getFromDate(), effectiveRequest.getToDate(),
                        hasMeetingModeFilter, eligibleModes, effectiveRequest.getKeyword())
                : Map.of();
        ClientBusinessDetailsResult clientBusinessDetailsResult = scope.isRmTlCaller()
                ? (!rmScMemberIds.isEmpty()
                        ? meetingRepository.findClientBusinessDetailsByEmployee(
                                rmScMemberIds, effectiveRequest.getFromDate(), effectiveRequest.getToDate(),
                                hasMeetingModeFilter, eligibleModes, effectiveRequest.getKeyword(), clientBusinessLimit)
                        : new ClientBusinessDetailsResult(List.of(), 0L, clientBusinessLimit, false))
                : null;

        List<TeamMeetingPerformanceResponse> result = new ArrayList<>();
        for (HierarchyMemberProjection smTl : targetTeams) {
            List<HierarchyMemberProjection> directSms = scope.smsBySmTlId()
                    .getOrDefault(smTl.id(), List.of())
                    .stream()
                    .filter(sm -> scope.effectiveSmIds().contains(sm.id()))
                    .toList();

            MetricAccumulator teamTotals = new MetricAccumulator();
            if (scope.effectiveEmployeeIds().contains(smTl.id())) {
                teamTotals.add(metricsByEmp.get(smTl.id()));
            }
            SalesScopeAccumulator teamSales = new SalesScopeAccumulator();

            List<MemberMeetingPerformanceResponse> memberResponses = new ArrayList<>(directSms.size());
            for (HierarchyMemberProjection sm : directSms) {
                EmployeeMeetingAggregateProjection m = metricsByEmp.get(sm.id());
                EmployeeSalesScopeAggregateProjection s = salesMetricsByEmp.get(sm.id());
                teamTotals.add(m);
                teamSales.add(s);
                ClientPortfolioMetrics memberClientMetrics = scope.isRmTlCaller()
                        ? toClientPortfolioMetrics(clientMetricsByEmp.get(sm.id()), trendMonths)
                        : null;
                memberResponses.add(toMemberResponse(sm, m, s, memberClientMetrics));
            }

            MemberMeetingPerformanceResponse ownPerf = null;
            TeamMeetingPerformanceResponse.RoleGroupPerformanceSummary rmSummary = null;
            TeamMeetingPerformanceResponse.RoleGroupPerformanceSummary scSummary = null;
            TeamMeetingPerformanceResponse.RoleGroupPerformanceSummary combinedSummary = null;
            List<MemberMeetingPerformanceResponse> rmMemberResponses = null;
            List<MemberMeetingPerformanceResponse> scMemberResponses = null;
            ClientPortfolioMetrics rmTeamClientMetrics = null;
            ClientPortfolioMetrics scTeamClientMetrics = null;
            ClientPortfolioMetrics combinedTeamClientMetrics = null;

            if (scope.isRmTlCaller()) {
                ownPerf = toMemberResponse(smTl, metricsByEmp.get(smTl.id()), salesMetricsByEmp.get(smTl.id()), null);
                List<HierarchyMemberProjection> rmProjs = scope.effectiveRms();
                List<HierarchyMemberProjection> scProjs = scope.effectiveScs();
                Set<Long> rmIds = rmProjs.stream().map(HierarchyMemberProjection::id)
                        .collect(Collectors.toCollection(LinkedHashSet::new));
                Set<Long> scIds = scProjs.stream().map(HierarchyMemberProjection::id)
                        .collect(Collectors.toCollection(LinkedHashSet::new));

                rmTeamClientMetrics = accumulateClientMetrics(rmIds, clientMetricsByEmp, trendMonths);
                scTeamClientMetrics = accumulateClientMetrics(scIds, clientMetricsByEmp, trendMonths);
                combinedTeamClientMetrics = accumulateClientMetrics(rmScMemberIds, clientMetricsByEmp, trendMonths);

                rmMemberResponses = rmProjs.stream()
                        .map(m -> toMemberResponse(
                                m, metricsByEmp.get(m.id()), salesMetricsByEmp.get(m.id()),
                                toClientPortfolioMetrics(clientMetricsByEmp.get(m.id()), trendMonths)))
                        .toList();
                scMemberResponses = scProjs.stream()
                        .map(m -> toMemberResponse(
                                m, metricsByEmp.get(m.id()), salesMetricsByEmp.get(m.id()),
                                toClientPortfolioMetrics(clientMetricsByEmp.get(m.id()), trendMonths)))
                        .toList();
                rmSummary = buildRoleGroupPerformanceSummary(
                        BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, rmProjs, metricsByEmp, salesMetricsByEmp, rmTeamClientMetrics);
                scSummary = buildRoleGroupPerformanceSummary(
                        BootstrapConstants.ROLE_SALES_COORDINATOR, scProjs, metricsByEmp, salesMetricsByEmp, scTeamClientMetrics);
                combinedSummary = buildRoleGroupPerformanceSummary(
                        "RM_AND_SC", directSms, metricsByEmp, salesMetricsByEmp, combinedTeamClientMetrics);
            }

            result.add(TeamMeetingPerformanceResponse.builder()
                    .smTlId(smTl.id())
                    .smTlEmployeeCode(smTl.employeeCode())
                    .smTlName(smTl.getFullName())
                    .memberCount(directSms.size())
                    .totalMeetings(teamTotals.totalMeetings)
                    .scheduledMeetings(teamTotals.scheduledMeetings)
                    .completedMeetings(teamTotals.completedMeetings)
                    .rescheduledMeetings(teamTotals.rescheduledMeetings)
                    .cancelledMeetings(teamTotals.cancelledMeetings)
                    .noShowMeetings(teamTotals.noShowMeetings)
                    .notConductedMeetings(teamTotals.notConductedMeetings)
                    .pendingVerificationMeetings(teamTotals.pendingVerificationMeetings)
                    .verifiedMeetings(teamTotals.verifiedMeetings)
                    .rejectedMeetings(teamTotals.rejectedMeetings)
                    .clarificationMeetings(teamTotals.clarificationMeetings)
                    .totalLeads(teamSales.totalLeads)
                    .pendingLeads(teamSales.pendingLeads)
                    .overdueLeads(teamSales.overdueLeads)
                    .pendingTask(teamSales.pendingTask)
                    .todaysTask(teamSales.todaysTask)
                    .future7DaysTask(teamSales.future7DaysTask)
                    .completedMeetingsToday(teamSales.meetingsToday)
                    .completedMeetingsThisWeek(teamSales.meetingsThisWeek)
                    .completedMeetingsThisMonth(teamSales.meetingsThisMonth)
                    .completedMeetingsLastMonth(teamSales.meetingsLastMonth)
                    .conversionsThisWeek(teamSales.conversionsThisWeek)
                    .conversionsThisMonth(teamSales.conversionsThisMonth)
                    .conversionsLastMonth(teamSales.conversionsLastMonth)
                    .notMetLast30Days(teamSales.notMetLast30Days)
                    .onceMetLast30Days(teamSales.onceMetLast30Days)
                    .twiceOrMoreMetLast30Days(teamSales.twiceOrMoreMetLast30Days)
                    .prospectsWithFourPlusMeetings(teamSales.prospectsWithFourPlusMeetings)
                    .members(memberResponses)
                    .ownPerformance(ownPerf)
                    .rmTeamSummary(rmSummary)
                    .scTeamSummary(scSummary)
                    .combinedTeamSummary(combinedSummary)
                    .rmMembers(rmMemberResponses)
                    .scMembers(scMemberResponses)
                    .rmTeamClientMetrics(rmTeamClientMetrics)
                    .scTeamClientMetrics(scTeamClientMetrics)
                    .combinedTeamClientMetrics(combinedTeamClientMetrics)
                    .clientBusinessDetails(clientBusinessDetailsResult != null ? clientBusinessDetailsResult.items() : null)
                    .clientBusinessDetailsTotalCount(clientBusinessDetailsResult != null ? clientBusinessDetailsResult.totalCount() : null)
                    .clientBusinessDetailsLimit(clientBusinessDetailsResult != null ? clientBusinessDetailsResult.limit() : null)
                    .clientBusinessDetailsTruncated(clientBusinessDetailsResult != null ? clientBusinessDetailsResult.truncated() : null)
                    .build());
        }

        logDashboardTiming("team-performance", scope, System.currentTimeMillis() - startMs);
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MeetingSummaryResponse> getDashboardMeetings(
            MeetingDashboardRequest request,
            Pageable pageable) {
        long startMs = System.currentTimeMillis();
        Pageable validatedPageable = MeetingSearchCriteriaHelper.validatePageBounds(pageable);
        MeetingDashboardRequest effectiveRequest = validateRequest(request);

        Sort effectiveSort = MeetingSearchCriteriaHelper.validateAndBuildSort(
                validatedPageable.getSort(),
                MeetingSearchSpecification.ALLOWED_SORT_KEYS,
                Sort.by(Sort.Order.desc("meetingDate"), Sort.Order.desc("id"))
        );

        ResolvedHierarchyScope scope = scopeResolver.resolveScope(effectiveRequest);
        Set<Long> targetEmployeeIds = Boolean.TRUE.equals(effectiveRequest.getSmOnly())
                ? scope.effectiveSmIds()
                : scope.effectiveEmployeeIds();
        if (targetEmployeeIds.isEmpty()) {
            logDashboardTiming("meetings", scope, System.currentTimeMillis() - startMs);
            return emptyPageResponse(validatedPageable, effectiveSort);
        }

        Specification<Meeting> spec = MeetingSearchSpecification.buildDashboardSearch(
                effectiveRequest,
                targetEmployeeIds,
                effectiveSort
        );

        Page<Meeting> meetingPage = meetingRepository.findAll(
                spec,
                PageRequest.of(validatedPageable.getPageNumber(), validatedPageable.getPageSize())
        );

        List<MeetingSummaryResponse> content = meetingMapper.toSummaryResponseList(meetingPage.getContent());
        logDashboardTiming("meetings", scope, System.currentTimeMillis() - startMs);

        return PageResponse.<MeetingSummaryResponse>builder()
                .content(content)
                .pageNumber(meetingPage.getNumber())
                .pageSize(meetingPage.getSize())
                .totalElements(meetingPage.getTotalElements())
                .totalPages(meetingPage.getTotalPages())
                .first(meetingPage.isFirst())
                .last(meetingPage.isLast())
                .hasNext(meetingPage.hasNext())
                .hasPrevious(meetingPage.hasPrevious())
                .empty(meetingPage.isEmpty())
                .sort(effectiveSort.toString())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProspectDashboardItemResponse> getDashboardProspects(
            ProspectDashboardDrilldownRequest request,
            Pageable pageable) {
        long startMs = System.currentTimeMillis();
        Pageable validatedPageable = MeetingSearchCriteriaHelper.validatePageBounds(pageable);
        ProspectDashboardDrilldownRequest effectiveRequest =
                request != null ? request : new ProspectDashboardDrilldownRequest();
        MeetingSearchCriteriaHelper.validateDateRange(
                effectiveRequest.getFromDate(),
                effectiveRequest.getToDate(),
                "fourPlusMeetingsDate"
        );
        Sort effectiveSort = MeetingSearchCriteriaHelper.validateAndBuildSort(
                validatedPageable.getSort(),
                ALLOWED_PROSPECT_SORT_KEYS,
                Sort.by(Sort.Order.asc("lastUpdatedDate"), Sort.Order.desc("id"))
        );

        ResolvedHierarchyScope scope = scopeResolver.resolveScope(
                effectiveRequest.getSmEmployeeId(),
                effectiveRequest.getSmEmployeeIds(),
                effectiveRequest.getSmTlEmployeeId(),
                effectiveRequest.getSmTlEmployeeIds(),
                effectiveRequest.getRmEmployeeId(),
                effectiveRequest.getRmEmployeeIds(),
                effectiveRequest.getScEmployeeId(),
                effectiveRequest.getScEmployeeIds()
        );
        Set<Long> targetIds = Boolean.FALSE.equals(effectiveRequest.getSmOnly())
                ? scope.effectiveEmployeeIds()
                : scope.effectiveSmIds();

        if (targetIds.isEmpty()) {
            logDashboardTiming("prospects", scope, System.currentTimeMillis() - startMs);
            return emptyPageResponse(validatedPageable, effectiveSort);
        }

        LocalDate today = DateTimeUtil.today(applicationClock);
        Pageable queryPageable = PageRequest.of(
                validatedPageable.getPageNumber(),
                validatedPageable.getPageSize(),
                effectiveSort
        );
        Page<ProspectDashboardItemResponse> page = meetingRepository.findDashboardProspects(
                targetIds,
                effectiveRequest,
                today,
                queryPageable
        );
        logDashboardTiming("prospects", scope, System.currentTimeMillis() - startMs);
        return PageResponse.of(page);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ConversionDashboardItemResponse> getDashboardConversions(
            ConversionDashboardDrilldownRequest request,
            Pageable pageable) {
        long startMs = System.currentTimeMillis();
        Pageable validatedPageable = MeetingSearchCriteriaHelper.validatePageBounds(pageable);
        ConversionDashboardDrilldownRequest effectiveRequest =
                request != null ? request : new ConversionDashboardDrilldownRequest();
        MeetingSearchCriteriaHelper.validateDateRange(
                effectiveRequest.getFromDate(),
                effectiveRequest.getToDate(),
                "convertedDate"
        );
        Sort effectiveSort = MeetingSearchCriteriaHelper.validateAndBuildSort(
                validatedPageable.getSort(),
                ALLOWED_CONVERSION_SORT_KEYS,
                Sort.by(Sort.Order.desc("convertedAt"), Sort.Order.desc("id"))
        );

        ResolvedHierarchyScope scope = scopeResolver.resolveScope(
                effectiveRequest.getSmEmployeeId(),
                effectiveRequest.getSmEmployeeIds(),
                effectiveRequest.getSmTlEmployeeId(),
                effectiveRequest.getSmTlEmployeeIds(),
                effectiveRequest.getRmEmployeeId(),
                effectiveRequest.getRmEmployeeIds(),
                effectiveRequest.getScEmployeeId(),
                effectiveRequest.getScEmployeeIds()
        );
        Set<Long> targetIds = Boolean.FALSE.equals(effectiveRequest.getSmOnly())
                ? scope.effectiveEmployeeIds()
                : scope.effectiveSmIds();

        if (targetIds.isEmpty()) {
            logDashboardTiming("conversions", scope, System.currentTimeMillis() - startMs);
            return emptyPageResponse(validatedPageable, effectiveSort);
        }

        Pageable queryPageable = PageRequest.of(
                validatedPageable.getPageNumber(),
                validatedPageable.getPageSize(),
                effectiveSort
        );
        Page<ConversionDashboardItemResponse> page = meetingRepository.findDashboardConversions(
                targetIds,
                effectiveRequest,
                queryPageable
        );
        logDashboardTiming("conversions", scope, System.currentTimeMillis() - startMs);
        return PageResponse.of(page);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PendingTaskItemResponse> getDashboardPendingTasks(
            PendingTaskDrilldownRequest request,
            Pageable pageable) {
        long startMs = System.currentTimeMillis();
        Pageable validatedPageable = MeetingSearchCriteriaHelper.validatePageBounds(pageable);
        PendingTaskDrilldownRequest effectiveRequest =
                request != null ? request : new PendingTaskDrilldownRequest();

        Sort effectiveSort = MeetingSearchCriteriaHelper.validateAndBuildSort(
                validatedPageable.getSort(),
                ALLOWED_PENDING_TASK_SORT_KEYS,
                Sort.by(Sort.Order.asc("dueDate"), Sort.Order.asc("lastUpdatedDate"), Sort.Order.desc("id"))
        );

        ResolvedHierarchyScope scope = scopeResolver.resolveScope(
                effectiveRequest.getSmEmployeeId(),
                effectiveRequest.getSmEmployeeIds(),
                effectiveRequest.getSmTlEmployeeId(),
                effectiveRequest.getSmTlEmployeeIds(),
                effectiveRequest.getRmEmployeeId(),
                effectiveRequest.getRmEmployeeIds(),
                effectiveRequest.getScEmployeeId(),
                effectiveRequest.getScEmployeeIds()
        );
        Set<Long> targetIds = Boolean.FALSE.equals(effectiveRequest.getSmOnly())
                ? scope.effectiveEmployeeIds()
                : scope.effectiveSmIds();

        if (targetIds.isEmpty()) {
            logDashboardTiming("pending-tasks", scope, System.currentTimeMillis() - startMs);
            return emptyPageResponse(validatedPageable, effectiveSort);
        }

        LocalDate today = DateTimeUtil.today(applicationClock);
        Pageable queryPageable = PageRequest.of(
                validatedPageable.getPageNumber(),
                validatedPageable.getPageSize(),
                effectiveSort
        );
        Page<PendingTaskItemResponse> page = meetingRepository.findDashboardPendingTasks(
                targetIds,
                effectiveRequest,
                today,
                queryPageable
        );
        logDashboardTiming("pending-tasks", scope, System.currentTimeMillis() - startMs);
        return PageResponse.of(page);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<WeeklyMeetingProspectItemResponse> getWeeklyConductedProspects(
            WeeklyMeetingProspectDrilldownRequest request,
            Pageable pageable) {
        long startMs = System.currentTimeMillis();
        Pageable validatedPageable = MeetingSearchCriteriaHelper.validatePageBounds(pageable);
        WeeklyMeetingProspectDrilldownRequest effectiveRequest =
                request != null ? request : new WeeklyMeetingProspectDrilldownRequest();

        LocalDate today = DateTimeUtil.today(applicationClock);
        LocalDate fromDate;
        LocalDate toDate;
        if (effectiveRequest.getFromDate() != null || effectiveRequest.getToDate() != null) {
            fromDate = effectiveRequest.getFromDate() != null
                    ? effectiveRequest.getFromDate()
                    : DateTimeUtil.startOfWeekMonday(effectiveRequest.getToDate());
            toDate = effectiveRequest.getToDate() != null
                    ? effectiveRequest.getToDate()
                    : today;
            MeetingSearchCriteriaHelper.validateDateRange(fromDate, toDate, "weeklyMeetingDate");
        } else {
            fromDate = effectiveRequest.getWeekStart() != null
                    ? effectiveRequest.getWeekStart()
                    : DateTimeUtil.startOfWeekMonday(today);
            LocalDate sunday = DateTimeUtil.endOfWeekSunday(fromDate);
            toDate = (!fromDate.isAfter(today) && sunday.isAfter(today)) ? today : sunday;
        }

        Sort effectiveSort = MeetingSearchCriteriaHelper.validateAndBuildSort(
                validatedPageable.getSort(),
                ALLOWED_WEEKLY_MEETING_SORT_KEYS,
                Sort.by(Sort.Order.desc("meetingDate"), Sort.Order.desc("id"))
        );

        ResolvedHierarchyScope scope = scopeResolver.resolveScope(
                effectiveRequest.getSmEmployeeId(),
                effectiveRequest.getSmEmployeeIds(),
                effectiveRequest.getSmTlEmployeeId(),
                effectiveRequest.getSmTlEmployeeIds(),
                effectiveRequest.getRmEmployeeId(),
                effectiveRequest.getRmEmployeeIds(),
                effectiveRequest.getScEmployeeId(),
                effectiveRequest.getScEmployeeIds()
        );
        Set<Long> targetIds = Boolean.FALSE.equals(effectiveRequest.getSmOnly())
                ? scope.effectiveEmployeeIds()
                : scope.effectiveSmIds();

        if (targetIds.isEmpty()) {
            logDashboardTiming("weekly-meetings-prospects", scope, System.currentTimeMillis() - startMs);
            return emptyPageResponse(validatedPageable, effectiveSort);
        }

        Pageable queryPageable = PageRequest.of(
                validatedPageable.getPageNumber(),
                validatedPageable.getPageSize(),
                effectiveSort
        );
        Page<WeeklyMeetingProspectItemResponse> page = meetingRepository.findWeeklyConductedProspects(
                targetIds,
                effectiveRequest,
                fromDate,
                toDate,
                queryPageable
        );
        logDashboardTiming("weekly-meetings-prospects", scope, System.currentTimeMillis() - startMs);
        return PageResponse.of(page);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RmTlClientDrilldownItemResponse> getRmTlDashboardClients(
            RmTlClientDrilldownRequest request) {
        long startMs = System.currentTimeMillis();
        RmTlClientDrilldownRequest effectiveRequest = request != null ? request : new RmTlClientDrilldownRequest();

        int pageNumber = effectiveRequest.getPage() != null ? effectiveRequest.getPage() : 0;
        int pageSize = effectiveRequest.getSize() != null ? effectiveRequest.getSize() : 20;
        if (pageNumber < 0) {
            throw new BadRequestException("Page number must be zero or positive.");
        }
        if (pageSize < 1 || pageSize > MeetingSearchCriteriaHelper.MAX_PAGE_SIZE) {
            throw new BadRequestException(
                    "Page size must be between 1 and " + MeetingSearchCriteriaHelper.MAX_PAGE_SIZE + ".");
        }
        if ((long) pageNumber * pageSize > Integer.MAX_VALUE) {
            throw new BadRequestException("Requested page offset is too large.");
        }

        Sort effectiveSort = buildRmTlClientSort(
                effectiveRequest.getSortBy(),
                effectiveRequest.getSortDirection()
        );

        ResolvedHierarchyScope scope = scopeResolver.resolveScope(
                null, null,
                null, null,
                effectiveRequest.getRmId(), null,
                effectiveRequest.getScId(), null
        );
        if (!scope.isRmTlCaller()) {
            throw new AccessDeniedException(
                    "Only authenticated RM_TL users are authorized to access RM_TL client drill-down."
            );
        }

        Set<Long> targetIds = resolveRmScMemberIds(scope);
        Pageable queryPageable = PageRequest.of(pageNumber, pageSize, effectiveSort);
        if (targetIds.isEmpty()) {
            logDashboardTiming("clients", scope, System.currentTimeMillis() - startMs);
            return emptyPageResponse(queryPageable, effectiveSort);
        }

        Page<RmTlClientDrilldownItemResponse> page = meetingRepository.findRmTlDashboardClients(
                targetIds,
                effectiveRequest,
                queryPageable
        );
        logDashboardTiming("clients", scope, System.currentTimeMillis() - startMs);
        return PageResponse.of(page);
    }

    private Sort buildRmTlClientSort(String rawSortBy, String rawSortDirection) {
        Sort.Direction direction = Sort.Direction.DESC;
        if (rawSortDirection != null && !rawSortDirection.isBlank()) {
            String normalizedDir = rawSortDirection.trim().toUpperCase(Locale.ROOT);
            if ("ASC".equals(normalizedDir)) {
                direction = Sort.Direction.ASC;
            } else if (!"DESC".equals(normalizedDir)) {
                throw new BadRequestException("Unsupported sortDirection: " + rawSortDirection);
            }
        }

        String normalizedSortBy = (rawSortBy != null && !rawSortBy.isBlank())
                ? rawSortBy.trim()
                : "clientId";
        if (!ALLOWED_RM_TL_CLIENT_SORT_KEYS.contains(normalizedSortBy)) {
            throw new BadRequestException("Unsupported client sort property: " + normalizedSortBy);
        }

        if ("id".equals(normalizedSortBy) || "clientId".equals(normalizedSortBy)) {
            return Sort.by(direction, "clientId");
        }
        return Sort.by(direction, normalizedSortBy).and(Sort.by(Sort.Direction.DESC, "clientId"));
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

    private Map<Long, EmployeeClientMetricsProjection> fetchClientMetricsByEmployee(
            Set<Long> employeeIds,
            LocalDate today,
            LocalDate fromDate,
            LocalDate toDate,
            boolean hasMeetingModeFilter,
            List<String> eligibleModes,
            String keyword) {
        if (employeeIds == null || employeeIds.isEmpty()) {
            return Map.of();
        }
        return meetingRepository.aggregateClientMetricsByEmployee(
                        employeeIds, today, fromDate, toDate, hasMeetingModeFilter, eligibleModes, keyword)
                .stream()
                .collect(Collectors.toMap(EmployeeClientMetricsProjection::employeeId, Function.identity()));
    }

    private ClientPortfolioMetrics toClientPortfolioMetrics(
            EmployeeClientMetricsProjection p,
            List<YearMonth> trendMonths) {
        ClientMetricsAccumulator acc = new ClientMetricsAccumulator();
        acc.add(p);
        return acc.toDto(trendMonths);
    }

    private ClientPortfolioMetrics accumulateClientMetrics(
            Collection<Long> employeeIds,
            Map<Long, EmployeeClientMetricsProjection> clientMetricsByEmp,
            List<YearMonth> trendMonths) {
        ClientMetricsAccumulator acc = new ClientMetricsAccumulator();
        if (employeeIds != null && !employeeIds.isEmpty() && clientMetricsByEmp != null) {
            Set<Long> uniqueIds = new LinkedHashSet<>(employeeIds);
            for (Long empId : uniqueIds) {
                acc.add(clientMetricsByEmp.get(empId));
            }
        }
        return acc.toDto(trendMonths);
    }

    private RmTlExecutiveSummary buildRmTlExecutiveSummary(
            int activeRmCount,
            int activeScCount,
            SalesScopeDashboardMetrics teamSales,
            MetricAccumulator rmScLeadMeetings,
            ClientPortfolioMetrics rmScClients) {
        long totalLeadConv = rmScClients.getTotalLeadConversions();
        return RmTlExecutiveSummary.builder()
                .activeRmCount(activeRmCount)
                .activeScCount(activeScCount)
                .totalLeads(teamSales != null ? teamSales.getTotalLeads() : 0L)
                .totalAssignedLeads(rmScClients.getTotalAssignedLeads())
                .totalLeadConversions(totalLeadConv)
                .leadConversionRate(rmScClients.getLeadConversionRate())
                .newLeads(rmScClients.getNewLeads())
                .callingLeads(rmScClients.getCallingLeads())
                .followupPendingLeads(rmScClients.getFollowupPendingLeads())
                .meetingScheduledLeads(rmScClients.getMeetingScheduledLeads())
                .meetingCompletedLeads(rmScClients.getMeetingCompletedLeads())
                .convertedStatusLeads(rmScClients.getConvertedStatusLeads())
                .totalClients(rmScClients.getTotalClients())
                .crmAssignedClients(rmScClients.getCrmAssignedClients())
                .leadConvertedClients(rmScClients.getConvertedClients())
                .activeClients(rmScClients.getActiveClients())
                .inactiveClients(rmScClients.getInactiveClients())
                .suspendedClients(rmScClients.getSuspendedClients())
                .totalLeadMeetings(rmScLeadMeetings.totalMeetings)
                .scheduledLeadMeetings(rmScLeadMeetings.scheduledMeetings)
                .completedLeadMeetings(rmScLeadMeetings.completedMeetings)
                .notConductedLeadMeetings(rmScLeadMeetings.notConductedMeetings)
                .leadMeetingUpdates(rmScClients.getLeadMeetingUpdates())
                .totalClientMeetings(rmScClients.getTotalClientMeetings())
                .scheduledClientMeetings(rmScClients.getScheduledClientMeetings())
                .completedClientMeetings(rmScClients.getCompletedClientMeetings())
                .notConductedClientMeetings(rmScClients.getNotConductedClientMeetings())
                .pendingVerificationClientMeetings(rmScClients.getPendingVerificationClientMeetings())
                .verifiedClientMeetings(rmScClients.getVerifiedClientMeetings())
                .rejectedClientMeetings(rmScClients.getRejectedClientMeetings())
                .clarificationClientMeetings(rmScClients.getClarificationClientMeetings())
                .totalBusinessGenerated(rmScClients.getTotalBusinessGenerated())
                .businessGeneratedToday(rmScClients.getBusinessGeneratedToday())
                .businessGeneratedThisWeek(rmScClients.getBusinessGeneratedThisWeek())
                .businessGeneratedThisMonth(rmScClients.getBusinessGeneratedThisMonth())
                .businessGeneratedLastMonth(rmScClients.getBusinessGeneratedLastMonth())
                .pendingLeadFollowups(teamSales != null ? teamSales.getPendingLeads() : 0L)
                .overdueLeadFollowups(teamSales != null ? teamSales.getOverdueLeads() : 0L)
                .pendingLeadTasks(teamSales != null ? teamSales.getPendingTask() : 0L)
                .todaysLeadTasks(teamSales != null ? teamSales.getTodaysTask() : 0L)
                .pendingClientFollowups(rmScClients.getPendingClientFollowups())
                .overdueClientFollowups(rmScClients.getOverdueClientFollowups())
                .pendingClientMeetings(rmScClients.getPendingClientMeetings())
                .build();
    }

    private <T> PageResponse<T> emptyPageResponse(Pageable validatedPageable, Sort effectiveSort) {
        return PageResponse.<T>builder()
                .content(List.of())
                .pageNumber(validatedPageable.getPageNumber())
                .pageSize(validatedPageable.getPageSize())
                .totalElements(0)
                .totalPages(0)
                .first(true)
                .last(true)
                .hasNext(false)
                .hasPrevious(validatedPageable.getPageNumber() > 0)
                .empty(true)
                .sort(effectiveSort.toString())
                .build();
    }

    private MeetingDashboardRequest validateRequest(MeetingDashboardRequest request) {
        MeetingDashboardRequest effectiveRequest = request != null ? request : new MeetingDashboardRequest();
        MeetingSearchCriteriaHelper.validateDateRange(
                effectiveRequest.getFromDate(),
                effectiveRequest.getToDate(),
                "meetingDate"
        );
        return effectiveRequest;
    }

    private Map<Long, EmployeeMeetingAggregateProjection> fetchMetricsByEmployee(
            Set<Long> employeeIds,
            MeetingDashboardRequest request) {
        if (employeeIds == null || employeeIds.isEmpty()) {
            return Map.of();
        }
        return meetingRepository.aggregateDashboardMetricsByEmployee(employeeIds, request)
                .stream()
                .collect(Collectors.toMap(EmployeeMeetingAggregateProjection::employeeId, Function.identity()));
    }

    private Map<Long, EmployeeSalesScopeAggregateProjection> fetchSalesMetricsByEmployee(
            Set<Long> employeeIds,
            LocalDate today,
            LocalDate fourPlusFromDate,
            LocalDate fourPlusToDate,
            List<String> eligibleModes,
            String keyword) {
        if (employeeIds == null || employeeIds.isEmpty()) {
            return Map.of();
        }
        return meetingRepository.aggregateSalesScopeMetricsByEmployee(
                        employeeIds, today, fourPlusFromDate, fourPlusToDate, eligibleModes, keyword)
                .stream()
                .collect(Collectors.toMap(EmployeeSalesScopeAggregateProjection::employeeId, Function.identity()));
    }

    private SalesScopeDashboardMetrics buildSalesScopeDashboardMetrics(
            int totalMembers,
            Collection<Long> employeeIds,
            Map<Long, EmployeeSalesScopeAggregateProjection> salesMetricsByEmp,
            List<YearMonth> trendMonths,
            List<WeeklyTrendPoint> weeklyConversionTrend,
            List<WeeklyTrendPoint> weeklyConductedProspectTrend) {
        SalesScopeAccumulator acc = new SalesScopeAccumulator();
        if (employeeIds != null) {
            for (Long empId : employeeIds) {
                acc.add(salesMetricsByEmp.get(empId));
            }
        }

        List<MonthlyTrendPoint> meetingTrend = buildTrendPoints(
                trendMonths, acc.meetingsMonth0, acc.meetingsMonth1, acc.meetingsMonth2, acc.meetingsMonth3);
        List<MonthlyTrendPoint> conversionTrend = buildTrendPoints(
                trendMonths, acc.conversionsMonth0, acc.conversionsMonth1, acc.conversionsMonth2, acc.conversionsMonth3);
        List<CumulativeMeetingThresholdPoint> cumulativePoints = buildCumulativeThresholdPoints(acc);

        return SalesScopeDashboardMetrics.builder()
                .totalMembers(totalMembers)
                .totalLeads(acc.totalLeads)
                .pendingLeads(acc.pendingLeads)
                .overdueLeads(acc.overdueLeads)
                .pendingTask(acc.pendingTask)
                .todaysTask(acc.todaysTask)
                .future7DaysTask(acc.future7DaysTask)
                .meetings(MeetingPeriodMetrics.builder()
                        .today(acc.meetingsToday)
                        .thisWeek(acc.meetingsThisWeek)
                        .thisMonth(acc.meetingsThisMonth)
                        .lastMonth(acc.meetingsLastMonth)
                        .monthlyTrend(meetingTrend)
                        .build())
                .conversions(ClientConversionMetrics.builder()
                        .thisWeek(acc.conversionsThisWeek)
                        .thisMonth(acc.conversionsThisMonth)
                        .lastMonth(acc.conversionsLastMonth)
                        .monthlyTrend(conversionTrend)
                        .build())
                .last30DaysContactStatus(ContactStatus30DaysMetrics.builder()
                        .notMet(acc.notMetLast30Days)
                        .onceMet(acc.onceMetLast30Days)
                        .twiceOrMoreMet(acc.twiceOrMoreMetLast30Days)
                        .build())
                .prospectsWithFourPlusMeetings(acc.prospectsWithFourPlusMeetings)
                .weeklyConversionTrend(weeklyConversionTrend)
                .weeklyConductedProspectTrend(weeklyConductedProspectTrend)
                .cumulativeProspectMeetings(cumulativePoints)
                .build();
    }

    private List<WeeklyTrendPoint> buildWeeklyTrendPoints(
            List<WeekWindow> weekWindows,
            List<WeeklyCountProjection> projections) {
        if (weekWindows == null || weekWindows.isEmpty()) {
            return List.of();
        }
        Map<LocalDate, Long> countByWeek = projections.stream()
                .collect(Collectors.toMap(WeeklyCountProjection::weekStart, WeeklyCountProjection::count, Long::sum));
        List<WeeklyTrendPoint> points = new ArrayList<>(weekWindows.size());
        for (WeekWindow w : weekWindows) {
            points.add(WeeklyTrendPoint.builder()
                    .weekStart(w.weekStart())
                    .weekEnd(w.weekEnd())
                    .label(w.label())
                    .count(countByWeek.getOrDefault(w.weekStart(), 0L))
                    .build());
        }
        return points;
    }

    private List<CumulativeMeetingThresholdPoint> buildCumulativeThresholdPoints(SalesScopeAccumulator acc) {
        long[] counts = {
                acc.cum1Plus, acc.cum2Plus, acc.cum3Plus, acc.cum4Plus, acc.cum5Plus,
                acc.cum6Plus, acc.cum7Plus, acc.cum8Plus, acc.cum9Plus, acc.cum10Plus
        };
        List<CumulativeMeetingThresholdPoint> points = new ArrayList<>(counts.length);
        for (int i = 0; i < counts.length; i++) {
            int threshold = i + 1;
            points.add(CumulativeMeetingThresholdPoint.builder()
                    .threshold(threshold)
                    .label(formatOrdinalThreshold(threshold))
                    .count(counts[i])
                    .build());
        }
        return points;
    }

    private String formatOrdinalThreshold(int n) {
        return switch (n) {
            case 1 -> "1st";
            case 2 -> "2nd";
            case 3 -> "3rd";
            default -> n + "th";
        };
    }

    private List<MonthlyTrendPoint> buildTrendPoints(
            List<YearMonth> trendMonths,
            long month0,
            long month1,
            long month2,
            long month3) {
        long[] counts = {month0, month1, month2, month3};
        List<MonthlyTrendPoint> points = new ArrayList<>(4);
        for (int i = 0; i < trendMonths.size(); i++) {
            YearMonth ym = trendMonths.get(i);
            points.add(MonthlyTrendPoint.builder()
                    .month(ym.toString())
                    .label(ym.format(TREND_LABEL_FORMATTER))
                    .count(counts[i])
                    .build());
        }
        return points;
    }

    private MemberMeetingPerformanceResponse toMemberResponse(
            HierarchyMemberProjection member,
            EmployeeMeetingAggregateProjection agg,
            EmployeeSalesScopeAggregateProjection sales,
            ClientPortfolioMetrics clientMetrics) {
        long total = agg != null ? agg.totalMeetings() : 0L;
        long scheduled = agg != null ? agg.scheduledMeetings() : 0L;
        long completed = agg != null ? agg.completedMeetings() : 0L;
        long rescheduled = agg != null ? agg.rescheduledMeetings() : 0L;
        long cancelled = agg != null ? agg.cancelledMeetings() : 0L;
        long noShow = agg != null ? agg.noShowMeetings() : 0L;
        long notConducted = agg != null ? agg.notConductedMeetings() : 0L;
        long pending = agg != null ? agg.pendingVerificationMeetings() : 0L;
        long verified = agg != null ? agg.verifiedMeetings() : 0L;
        long rejected = agg != null ? agg.rejectedMeetings() : 0L;
        long clarification = agg != null ? agg.clarificationMeetings() : 0L;

        return MemberMeetingPerformanceResponse.builder()
                .employeeId(member.id())
                .employeeCode(member.employeeCode())
                .employeeName(member.getFullName())
                .roleCode(SalesHierarchyScopeResolver.normalizeRoleCode(member.roleCode()))
                .reportingManagerId(member.reportingManagerId())
                .totalMeetings(total)
                .scheduledMeetings(scheduled)
                .completedMeetings(completed)
                .rescheduledMeetings(rescheduled)
                .cancelledMeetings(cancelled)
                .noShowMeetings(noShow)
                .notConductedMeetings(notConducted)
                .pendingVerificationMeetings(pending)
                .verifiedMeetings(verified)
                .rejectedMeetings(rejected)
                .clarificationMeetings(clarification)
                .totalLeads(sales != null ? sales.totalLeads() : 0L)
                .pendingLeads(sales != null ? sales.pendingLeads() : 0L)
                .overdueLeads(sales != null ? sales.overdueLeads() : 0L)
                .pendingTask(sales != null ? sales.pendingTask() : 0L)
                .todaysTask(sales != null ? sales.todaysTask() : 0L)
                .future7DaysTask(sales != null ? sales.future7DaysTask() : 0L)
                .completedMeetingsToday(sales != null ? sales.meetingsToday() : 0L)
                .completedMeetingsThisWeek(sales != null ? sales.meetingsThisWeek() : 0L)
                .completedMeetingsThisMonth(sales != null ? sales.meetingsThisMonth() : 0L)
                .completedMeetingsLastMonth(sales != null ? sales.meetingsLastMonth() : 0L)
                .conversionsThisWeek(sales != null ? sales.conversionsThisWeek() : 0L)
                .conversionsThisMonth(sales != null ? sales.conversionsThisMonth() : 0L)
                .conversionsLastMonth(sales != null ? sales.conversionsLastMonth() : 0L)
                .notMetLast30Days(sales != null ? sales.notMetLast30Days() : 0L)
                .onceMetLast30Days(sales != null ? sales.onceMetLast30Days() : 0L)
                .twiceOrMoreMetLast30Days(sales != null ? sales.twiceOrMoreMetLast30Days() : 0L)
                .prospectsWithFourPlusMeetings(sales != null ? sales.prospectsWithFourPlusMeetings() : 0L)
                .clientMetrics(clientMetrics)
                .build();
    }

    private MetricAccumulator accumulateMeetings(
            Collection<Long> employeeIds,
            Map<Long, EmployeeMeetingAggregateProjection> metricsByEmp) {
        MetricAccumulator acc = new MetricAccumulator();
        if (employeeIds != null) {
            for (Long empId : employeeIds) {
                acc.add(metricsByEmp.get(empId));
            }
        }
        return acc;
    }

    private MeetingDashboardSummaryResponse.OwnMeetingMetrics toOwnMeetingMetrics(MetricAccumulator acc) {
        return MeetingDashboardSummaryResponse.OwnMeetingMetrics.builder()
                .totalMeetings(acc.totalMeetings)
                .scheduledMeetings(acc.scheduledMeetings)
                .completedMeetings(acc.completedMeetings)
                .rescheduledMeetings(acc.rescheduledMeetings)
                .cancelledMeetings(acc.cancelledMeetings)
                .noShowMeetings(acc.noShowMeetings)
                .notConductedMeetings(acc.notConductedMeetings)
                .pendingVerificationMeetings(acc.pendingVerificationMeetings)
                .verifiedMeetings(acc.verifiedMeetings)
                .rejectedMeetings(acc.rejectedMeetings)
                .clarificationMeetings(acc.clarificationMeetings)
                .build();
    }

    private TeamMeetingPerformanceResponse.RoleGroupPerformanceSummary buildRoleGroupPerformanceSummary(
            String roleCode,
            List<HierarchyMemberProjection> members,
            Map<Long, EmployeeMeetingAggregateProjection> metricsByEmp,
            Map<Long, EmployeeSalesScopeAggregateProjection> salesMetricsByEmp,
            ClientPortfolioMetrics clientMetrics) {
        MetricAccumulator meetings = new MetricAccumulator();
        SalesScopeAccumulator sales = new SalesScopeAccumulator();
        if (members != null) {
            for (HierarchyMemberProjection member : members) {
                meetings.add(metricsByEmp.get(member.id()));
                sales.add(salesMetricsByEmp.get(member.id()));
            }
        }
        return TeamMeetingPerformanceResponse.RoleGroupPerformanceSummary.builder()
                .roleCode(roleCode)
                .memberCount(members != null ? members.size() : 0)
                .totalMeetings(meetings.totalMeetings)
                .scheduledMeetings(meetings.scheduledMeetings)
                .completedMeetings(meetings.completedMeetings)
                .rescheduledMeetings(meetings.rescheduledMeetings)
                .cancelledMeetings(meetings.cancelledMeetings)
                .noShowMeetings(meetings.noShowMeetings)
                .notConductedMeetings(meetings.notConductedMeetings)
                .pendingVerificationMeetings(meetings.pendingVerificationMeetings)
                .verifiedMeetings(meetings.verifiedMeetings)
                .rejectedMeetings(meetings.rejectedMeetings)
                .clarificationMeetings(meetings.clarificationMeetings)
                .totalLeads(sales.totalLeads)
                .pendingLeads(sales.pendingLeads)
                .overdueLeads(sales.overdueLeads)
                .pendingTask(sales.pendingTask)
                .todaysTask(sales.todaysTask)
                .future7DaysTask(sales.future7DaysTask)
                .completedMeetingsToday(sales.meetingsToday)
                .completedMeetingsThisWeek(sales.meetingsThisWeek)
                .completedMeetingsThisMonth(sales.meetingsThisMonth)
                .completedMeetingsLastMonth(sales.meetingsLastMonth)
                .conversionsThisWeek(sales.conversionsThisWeek)
                .conversionsThisMonth(sales.conversionsThisMonth)
                .conversionsLastMonth(sales.conversionsLastMonth)
                .notMetLast30Days(sales.notMetLast30Days)
                .onceMetLast30Days(sales.onceMetLast30Days)
                .twiceOrMoreMetLast30Days(sales.twiceOrMoreMetLast30Days)
                .prospectsWithFourPlusMeetings(sales.prospectsWithFourPlusMeetings)
                .clientMetrics(clientMetrics)
                .build();
    }

    private void logDashboardTiming(String endpoint, ResolvedHierarchyScope scope, long durationMs) {
        if (durationMs >= SLOW_QUERY_THRESHOLD_MS) {
            log.warn("Slow meeting dashboard query: endpoint={}, role={}, callerId={}, scopedEmployees={}, durationMs={}",
                    endpoint, scope.callerRoleCode(), scope.caller().id(), scope.effectiveEmployeeIds().size(), durationMs);
        } else {
            log.info("Meeting dashboard executed: endpoint={}, role={}, callerId={}, scopedEmployees={}, durationMs={}",
                    endpoint, scope.callerRoleCode(), scope.caller().id(), scope.effectiveEmployeeIds().size(), durationMs);
        }
    }

    private static final class MetricAccumulator {
        private long totalMeetings;
        private long scheduledMeetings;
        private long completedMeetings;
        private long rescheduledMeetings;
        private long cancelledMeetings;
        private long noShowMeetings;
        private long notConductedMeetings;
        private long pendingVerificationMeetings;
        private long verifiedMeetings;
        private long rejectedMeetings;
        private long clarificationMeetings;

        private void add(EmployeeMeetingAggregateProjection agg) {
            if (agg == null) {
                return;
            }
            totalMeetings += agg.totalMeetings();
            scheduledMeetings += agg.scheduledMeetings();
            completedMeetings += agg.completedMeetings();
            rescheduledMeetings += agg.rescheduledMeetings();
            cancelledMeetings += agg.cancelledMeetings();
            noShowMeetings += agg.noShowMeetings();
            notConductedMeetings += agg.notConductedMeetings();
            pendingVerificationMeetings += agg.pendingVerificationMeetings();
            verifiedMeetings += agg.verifiedMeetings();
            rejectedMeetings += agg.rejectedMeetings();
            clarificationMeetings += agg.clarificationMeetings();
        }
    }

    private static final class SalesScopeAccumulator {
        private long totalLeads;
        private long pendingLeads;
        private long overdueLeads;
        private long pendingTask;
        private long todaysTask;
        private long future7DaysTask;
        private long notMetLast30Days;
        private long onceMetLast30Days;
        private long twiceOrMoreMetLast30Days;
        private long prospectsWithFourPlusMeetings;
        private long meetingsToday;
        private long meetingsThisWeek;
        private long meetingsThisMonth;
        private long meetingsLastMonth;
        private long meetingsMonth0;
        private long meetingsMonth1;
        private long meetingsMonth2;
        private long meetingsMonth3;
        private long conversionsThisWeek;
        private long conversionsThisMonth;
        private long conversionsLastMonth;
        private long conversionsMonth0;
        private long conversionsMonth1;
        private long conversionsMonth2;
        private long conversionsMonth3;
        private long cum1Plus;
        private long cum2Plus;
        private long cum3Plus;
        private long cum4Plus;
        private long cum5Plus;
        private long cum6Plus;
        private long cum7Plus;
        private long cum8Plus;
        private long cum9Plus;
        private long cum10Plus;

        private void add(EmployeeSalesScopeAggregateProjection s) {
            if (s == null) {
                return;
            }
            totalLeads += s.totalLeads();
            pendingLeads += s.pendingLeads();
            overdueLeads += s.overdueLeads();
            pendingTask += s.pendingTask();
            todaysTask += s.todaysTask();
            future7DaysTask += s.future7DaysTask();
            notMetLast30Days += s.notMetLast30Days();
            onceMetLast30Days += s.onceMetLast30Days();
            twiceOrMoreMetLast30Days += s.twiceOrMoreMetLast30Days();
            prospectsWithFourPlusMeetings += s.prospectsWithFourPlusMeetings();
            meetingsToday += s.meetingsToday();
            meetingsThisWeek += s.meetingsThisWeek();
            meetingsThisMonth += s.meetingsThisMonth();
            meetingsLastMonth += s.meetingsLastMonth();
            meetingsMonth0 += s.meetingsMonth0();
            meetingsMonth1 += s.meetingsMonth1();
            meetingsMonth2 += s.meetingsMonth2();
            meetingsMonth3 += s.meetingsMonth3();
            conversionsThisWeek += s.conversionsThisWeek();
            conversionsThisMonth += s.conversionsThisMonth();
            conversionsLastMonth += s.conversionsLastMonth();
            conversionsMonth0 += s.conversionsMonth0();
            conversionsMonth1 += s.conversionsMonth1();
            conversionsMonth2 += s.conversionsMonth2();
            conversionsMonth3 += s.conversionsMonth3();
            cum1Plus += s.cum1Plus();
            cum2Plus += s.cum2Plus();
            cum3Plus += s.cum3Plus();
            cum4Plus += s.cum4Plus();
            cum5Plus += s.cum5Plus();
            cum6Plus += s.cum6Plus();
            cum7Plus += s.cum7Plus();
            cum8Plus += s.cum8Plus();
            cum9Plus += s.cum9Plus();
            cum10Plus += s.cum10Plus();
        }
    }

    private static BigDecimal scaled(BigDecimal val) {
        return val == null
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : val.setScale(2, RoundingMode.HALF_UP);
    }

    private static final class ClientMetricsAccumulator {
        private long totalClients;
        private long crmAssignedClients;
        private long convertedClients;
        private long activeClients;
        private long inactiveClients;
        private long suspendedClients;
        private long pendingClientFollowups;
        private long overdueClientFollowups;
        private long totalClientMeetings;
        private long scheduledClientMeetings;
        private long completedClientMeetings;
        private long rescheduledClientMeetings;
        private long cancelledClientMeetings;
        private long noShowClientMeetings;
        private long notConductedClientMeetings;
        private long pendingClientMeetings;
        private long pendingVerificationClientMeetings;
        private long verifiedClientMeetings;
        private long rejectedClientMeetings;
        private long clarificationClientMeetings;
        private long completedClientMeetingsToday;
        private long completedClientMeetingsThisWeek;
        private long completedClientMeetingsThisMonth;
        private long completedClientMeetingsLastMonth;
        private long completedClientMeetingsMonth0;
        private long completedClientMeetingsMonth1;
        private long completedClientMeetingsMonth2;
        private long completedClientMeetingsMonth3;
        private BigDecimal totalBusinessGenerated = BigDecimal.ZERO;
        private BigDecimal businessGeneratedToday = BigDecimal.ZERO;
        private BigDecimal businessGeneratedThisWeek = BigDecimal.ZERO;
        private BigDecimal businessGeneratedThisMonth = BigDecimal.ZERO;
        private BigDecimal businessGeneratedLastMonth = BigDecimal.ZERO;
        private BigDecimal businessGeneratedMonth0 = BigDecimal.ZERO;
        private BigDecimal businessGeneratedMonth1 = BigDecimal.ZERO;
        private BigDecimal businessGeneratedMonth2 = BigDecimal.ZERO;
        private BigDecimal businessGeneratedMonth3 = BigDecimal.ZERO;
        private long totalAssignedLeads;
        private long newLeads;
        private long callingLeads;
        private long followupPendingLeads;
        private long meetingScheduledLeads;
        private long meetingCompletedLeads;
        private long activeWorkingLeads;
        private long convertedStatusLeads;
        private long totalLeadConversions;
        private long leadMeetingUpdates;

        private void add(EmployeeClientMetricsProjection p) {
            if (p == null) {
                return;
            }
            totalClients += p.totalClients();
            crmAssignedClients += p.crmAssignedClients();
            convertedClients += p.convertedClients();
            activeClients += p.activeClients();
            inactiveClients += p.inactiveClients();
            suspendedClients += p.suspendedClients();
            pendingClientFollowups += p.pendingClientFollowups();
            overdueClientFollowups += p.overdueClientFollowups();
            totalClientMeetings += p.totalClientMeetings();
            scheduledClientMeetings += p.scheduledClientMeetings();
            completedClientMeetings += p.completedClientMeetings();
            rescheduledClientMeetings += p.rescheduledClientMeetings();
            cancelledClientMeetings += p.cancelledClientMeetings();
            noShowClientMeetings += p.noShowClientMeetings();
            notConductedClientMeetings += p.notConductedClientMeetings();
            pendingClientMeetings += p.pendingClientMeetings();
            pendingVerificationClientMeetings += p.pendingVerificationClientMeetings();
            verifiedClientMeetings += p.verifiedClientMeetings();
            rejectedClientMeetings += p.rejectedClientMeetings();
            clarificationClientMeetings += p.clarificationClientMeetings();
            completedClientMeetingsToday += p.completedClientMeetingsToday();
            completedClientMeetingsThisWeek += p.completedClientMeetingsThisWeek();
            completedClientMeetingsThisMonth += p.completedClientMeetingsThisMonth();
            completedClientMeetingsLastMonth += p.completedClientMeetingsLastMonth();
            completedClientMeetingsMonth0 += p.completedClientMeetingsMonth0();
            completedClientMeetingsMonth1 += p.completedClientMeetingsMonth1();
            completedClientMeetingsMonth2 += p.completedClientMeetingsMonth2();
            completedClientMeetingsMonth3 += p.completedClientMeetingsMonth3();
            if (p.totalBusinessGenerated() != null) totalBusinessGenerated = totalBusinessGenerated.add(p.totalBusinessGenerated());
            if (p.businessGeneratedToday() != null) businessGeneratedToday = businessGeneratedToday.add(p.businessGeneratedToday());
            if (p.businessGeneratedThisWeek() != null) businessGeneratedThisWeek = businessGeneratedThisWeek.add(p.businessGeneratedThisWeek());
            if (p.businessGeneratedThisMonth() != null) businessGeneratedThisMonth = businessGeneratedThisMonth.add(p.businessGeneratedThisMonth());
            if (p.businessGeneratedLastMonth() != null) businessGeneratedLastMonth = businessGeneratedLastMonth.add(p.businessGeneratedLastMonth());
            if (p.businessGeneratedMonth0() != null) businessGeneratedMonth0 = businessGeneratedMonth0.add(p.businessGeneratedMonth0());
            if (p.businessGeneratedMonth1() != null) businessGeneratedMonth1 = businessGeneratedMonth1.add(p.businessGeneratedMonth1());
            if (p.businessGeneratedMonth2() != null) businessGeneratedMonth2 = businessGeneratedMonth2.add(p.businessGeneratedMonth2());
            if (p.businessGeneratedMonth3() != null) businessGeneratedMonth3 = businessGeneratedMonth3.add(p.businessGeneratedMonth3());
            totalAssignedLeads += p.totalAssignedLeads();
            newLeads += p.newLeads();
            callingLeads += p.callingLeads();
            followupPendingLeads += p.followupPendingLeads();
            meetingScheduledLeads += p.meetingScheduledLeads();
            meetingCompletedLeads += p.meetingCompletedLeads();
            activeWorkingLeads += p.activeWorkingLeads();
            convertedStatusLeads += p.convertedStatusLeads();
            totalLeadConversions += p.totalLeadConversions();
            leadMeetingUpdates += p.leadMeetingUpdates();
        }

        private ClientPortfolioMetrics toDto(List<YearMonth> trendMonths) {
            double convRate = totalAssignedLeads > 0
                    ? Math.round(((double) convertedStatusLeads / totalAssignedLeads) * 10000.0) / 100.0
                    : 0.0;
            return ClientPortfolioMetrics.builder()
                    .totalClients(totalClients)
                    .crmAssignedClients(crmAssignedClients)
                    .convertedClients(convertedClients)
                    .activeClients(activeClients)
                    .inactiveClients(inactiveClients)
                    .suspendedClients(suspendedClients)
                    .pendingClientFollowups(pendingClientFollowups)
                    .overdueClientFollowups(overdueClientFollowups)
                    .pendingClientMeetings(pendingClientMeetings)
                    .totalClientMeetings(totalClientMeetings)
                    .scheduledClientMeetings(scheduledClientMeetings)
                    .completedClientMeetings(completedClientMeetings)
                    .rescheduledClientMeetings(rescheduledClientMeetings)
                    .cancelledClientMeetings(cancelledClientMeetings)
                    .noShowClientMeetings(noShowClientMeetings)
                    .notConductedClientMeetings(notConductedClientMeetings)
                    .pendingVerificationClientMeetings(pendingVerificationClientMeetings)
                    .verifiedClientMeetings(verifiedClientMeetings)
                    .rejectedClientMeetings(rejectedClientMeetings)
                    .clarificationClientMeetings(clarificationClientMeetings)
                    .completedClientMeetingsToday(completedClientMeetingsToday)
                    .completedClientMeetingsThisWeek(completedClientMeetingsThisWeek)
                    .completedClientMeetingsThisMonth(completedClientMeetingsThisMonth)
                    .completedClientMeetingsLastMonth(completedClientMeetingsLastMonth)
                    .clientMeetingMonthlyTrend(trendMonths != null
                            ? List.of(
                                    MonthlyTrendPoint.builder().month(trendMonths.get(0).toString()).label(trendMonths.get(0).format(TREND_LABEL_FORMATTER)).count(completedClientMeetingsMonth0).build(),
                                    MonthlyTrendPoint.builder().month(trendMonths.get(1).toString()).label(trendMonths.get(1).format(TREND_LABEL_FORMATTER)).count(completedClientMeetingsMonth1).build(),
                                    MonthlyTrendPoint.builder().month(trendMonths.get(2).toString()).label(trendMonths.get(2).format(TREND_LABEL_FORMATTER)).count(completedClientMeetingsMonth2).build(),
                                    MonthlyTrendPoint.builder().month(trendMonths.get(3).toString()).label(trendMonths.get(3).format(TREND_LABEL_FORMATTER)).count(completedClientMeetingsMonth3).build()
                            )
                            : null)
                    .totalBusinessGenerated(scaled(totalBusinessGenerated))
                    .businessGeneratedToday(scaled(businessGeneratedToday))
                    .businessGeneratedThisWeek(scaled(businessGeneratedThisWeek))
                    .businessGeneratedThisMonth(scaled(businessGeneratedThisMonth))
                    .businessGeneratedLastMonth(scaled(businessGeneratedLastMonth))
                    .businessGeneratedMonthlyTrend(trendMonths != null
                            ? List.of(
                                    MonthlyAmountTrendPoint.builder().month(trendMonths.get(0).toString()).label(trendMonths.get(0).format(TREND_LABEL_FORMATTER)).amount(scaled(businessGeneratedMonth0)).build(),
                                    MonthlyAmountTrendPoint.builder().month(trendMonths.get(1).toString()).label(trendMonths.get(1).format(TREND_LABEL_FORMATTER)).amount(scaled(businessGeneratedMonth1)).build(),
                                    MonthlyAmountTrendPoint.builder().month(trendMonths.get(2).toString()).label(trendMonths.get(2).format(TREND_LABEL_FORMATTER)).amount(scaled(businessGeneratedMonth2)).build(),
                                    MonthlyAmountTrendPoint.builder().month(trendMonths.get(3).toString()).label(trendMonths.get(3).format(TREND_LABEL_FORMATTER)).amount(scaled(businessGeneratedMonth3)).build()
                            )
                            : null)
                    .totalAssignedLeads(totalAssignedLeads)
                    .newLeads(newLeads)
                    .callingLeads(callingLeads)
                    .followupPendingLeads(followupPendingLeads)
                    .meetingScheduledLeads(meetingScheduledLeads)
                    .meetingCompletedLeads(meetingCompletedLeads)
                    .activeWorkingLeads(activeWorkingLeads)
                    .convertedStatusLeads(convertedStatusLeads)
                    .totalLeadConversions(totalLeadConversions)
                    .leadConversionRate(convRate)
                    .leadMeetingUpdates(leadMeetingUpdates)
                    .build();
        }
    }
}
