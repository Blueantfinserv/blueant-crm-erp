package com.blueant_crm_erp.meeting.service.impl;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.common.dto.response.PageResponse;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeMeetingAggregateProjection;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse;
import com.blueant_crm_erp.meeting.dto.response.MeetingSummaryResponse;
import com.blueant_crm_erp.meeting.dto.response.MemberMeetingPerformanceResponse;
import com.blueant_crm_erp.meeting.dto.response.TeamMeetingPerformanceResponse;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.mapper.MeetingMapper;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.service.MeetingDashboardService;
import com.blueant_crm_erp.meeting.service.SalesHierarchyScopeResolver;
import com.blueant_crm_erp.meeting.service.SalesHierarchyScopeResolver.ResolvedHierarchyScope;
import com.blueant_crm_erp.meeting.specification.MeetingSearchSpecification;
import com.blueant_crm_erp.user.dto.projection.HierarchyMemberProjection;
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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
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

    private final SalesHierarchyScopeResolver scopeResolver;
    private final MeetingRepository meetingRepository;
    private final MeetingMapper meetingMapper;

    @Override
    @Transactional(readOnly = true)
    public MeetingDashboardSummaryResponse getDashboardSummary(MeetingDashboardRequest request) {
        long startMs = System.currentTimeMillis();
        MeetingDashboardRequest effectiveRequest = validateRequest(request);
        ResolvedHierarchyScope scope = scopeResolver.resolveScope(effectiveRequest);

        Set<Long> aggregateTargetIds = new LinkedHashSet<>(scope.effectiveEmployeeIds());
        aggregateTargetIds.add(scope.caller().id());

        Map<Long, EmployeeMeetingAggregateProjection> metricsByEmp = fetchMetricsByEmployee(
                aggregateTargetIds, effectiveRequest);

        MetricAccumulator combined = new MetricAccumulator();
        for (Long empId : scope.effectiveEmployeeIds()) {
            combined.add(metricsByEmp.get(empId));
        }

        MetricAccumulator own = new MetricAccumulator();
        own.add(metricsByEmp.get(scope.caller().id()));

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
                .ownMetrics(MeetingDashboardSummaryResponse.OwnMeetingMetrics.builder()
                        .totalMeetings(own.totalMeetings)
                        .scheduledMeetings(own.scheduledMeetings)
                        .completedMeetings(own.completedMeetings)
                        .rescheduledMeetings(own.rescheduledMeetings)
                        .cancelledMeetings(own.cancelledMeetings)
                        .noShowMeetings(own.noShowMeetings)
                        .notConductedMeetings(own.notConductedMeetings)
                        .pendingVerificationMeetings(own.pendingVerificationMeetings)
                        .verifiedMeetings(own.verifiedMeetings)
                        .rejectedMeetings(own.rejectedMeetings)
                        .clarificationMeetings(own.clarificationMeetings)
                        .build())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<MemberMeetingPerformanceResponse> getMemberPerformance(MeetingDashboardRequest request) {
        long startMs = System.currentTimeMillis();
        MeetingDashboardRequest effectiveRequest = validateRequest(request);
        ResolvedHierarchyScope scope = scopeResolver.resolveScope(effectiveRequest);

        List<HierarchyMemberProjection> targetMembers = scope.effectiveSms();
        if (targetMembers.isEmpty()) {
            logDashboardTiming("member-performance", scope, System.currentTimeMillis() - startMs);
            return List.of();
        }

        Set<Long> memberIds = targetMembers.stream()
                .map(HierarchyMemberProjection::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        Map<Long, EmployeeMeetingAggregateProjection> metricsByEmp = fetchMetricsByEmployee(
                memberIds, effectiveRequest);

        List<MemberMeetingPerformanceResponse> result = targetMembers.stream()
                .map(member -> toMemberResponse(member, metricsByEmp.get(member.id())))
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
        for (HierarchyMemberProjection smTl : targetTeams) {
            teamAndMemberIds.add(smTl.id());
            for (HierarchyMemberProjection sm : scope.smsBySmTlId().getOrDefault(smTl.id(), List.of())) {
                if (scope.effectiveEmployeeIds().contains(sm.id())) {
                    teamAndMemberIds.add(sm.id());
                }
            }
        }

        Map<Long, EmployeeMeetingAggregateProjection> metricsByEmp = fetchMetricsByEmployee(
                teamAndMemberIds, effectiveRequest);

        List<TeamMeetingPerformanceResponse> result = new ArrayList<>();
        for (HierarchyMemberProjection smTl : targetTeams) {
            List<HierarchyMemberProjection> directSms = scope.smsBySmTlId()
                    .getOrDefault(smTl.id(), List.of())
                    .stream()
                    .filter(sm -> scope.effectiveEmployeeIds().contains(sm.id()))
                    .toList();

            MetricAccumulator teamTotals = new MetricAccumulator();
            if (scope.effectiveEmployeeIds().contains(smTl.id())) {
                teamTotals.add(metricsByEmp.get(smTl.id()));
            }
            List<MemberMeetingPerformanceResponse> memberResponses = new ArrayList<>(directSms.size());
            for (HierarchyMemberProjection sm : directSms) {
                EmployeeMeetingAggregateProjection m = metricsByEmp.get(sm.id());
                teamTotals.add(m);
                memberResponses.add(toMemberResponse(sm, m));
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
                    .members(memberResponses)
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
        if (scope.effectiveEmployeeIds().isEmpty()) {
            logDashboardTiming("meetings", scope, System.currentTimeMillis() - startMs);
            return PageResponse.<MeetingSummaryResponse>builder()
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

        Specification<Meeting> spec = MeetingSearchSpecification.buildDashboardSearch(
                effectiveRequest,
                scope.effectiveEmployeeIds(),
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

    private MemberMeetingPerformanceResponse toMemberResponse(
            HierarchyMemberProjection member,
            EmployeeMeetingAggregateProjection agg) {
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
}
