package com.blueant_crm_erp.meeting.repository;

import com.blueant_crm_erp.meeting.dto.projection.EmployeeClientMetricsProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeConversionPeriodProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeMeetingAggregateProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeMeetingPeriodProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeProspectAggregateProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeSalesScopeAggregateProjection;
import com.blueant_crm_erp.meeting.dto.projection.WeeklyCountProjection;
import com.blueant_crm_erp.meeting.dto.request.ConversionDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.WeeklyMeetingProspectDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.response.ClientBusinessDetailItem;
import com.blueant_crm_erp.meeting.dto.response.ConversionDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.PendingTaskItemResponse;
import com.blueant_crm_erp.meeting.dto.response.ProspectDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.RmTlClientDrilldownItemResponse;
import com.blueant_crm_erp.meeting.dto.response.WeeklyMeetingProspectItemResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Custom repository fragment for single-query grouped Prospect Meeting & Sales TL dashboard aggregations.
 */
public interface MeetingDashboardRepositoryCustom {

    List<EmployeeMeetingAggregateProjection> aggregateDashboardMetricsByEmployee(
            Set<Long> scopedEmployeeIds,
            MeetingDashboardRequest request
    );

    List<EmployeeSalesScopeAggregateProjection> aggregateSalesScopeMetricsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            LocalDate fourPlusFromDate,
            LocalDate fourPlusToDate,
            List<String> eligibleModeNames,
            String keyword
    );

    List<EmployeeProspectAggregateProjection> aggregateProspectMetricsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            LocalDate fourPlusFromDate,
            LocalDate fourPlusToDate,
            List<String> eligibleModeNames,
            String keyword
    );

    List<EmployeeMeetingPeriodProjection> aggregateCompletedMeetingPeriodsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            List<String> eligibleModeNames,
            String keyword
    );

    List<EmployeeConversionPeriodProjection> aggregateConversionPeriodsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            String keyword
    );

    Page<ProspectDashboardItemResponse> findDashboardProspects(
            Set<Long> scopedEmployeeIds,
            ProspectDashboardDrilldownRequest request,
            LocalDate today,
            Pageable pageable
    );

    Page<ConversionDashboardItemResponse> findDashboardConversions(
            Set<Long> scopedEmployeeIds,
            ConversionDashboardDrilldownRequest request,
            Pageable pageable
    );

    List<WeeklyCountProjection> aggregateWeeklyConversions(
            Set<Long> scopedEmployeeIds,
            LocalDate startDate,
            LocalDate today,
            String keyword
    );

    List<WeeklyCountProjection> aggregateWeeklyConductedProspects(
            Set<Long> scopedEmployeeIds,
            LocalDate startDate,
            LocalDate today,
            List<String> eligibleModeNames,
            String keyword
    );

    Map<String, List<WeeklyCountProjection>> aggregateWeeklyTrends(
            Set<Long> teamSmIds,
            Long callerUserId,
            LocalDate startDate,
            LocalDate today,
            List<String> eligibleModeNames,
            String keyword
    );

    Map<String, List<WeeklyCountProjection>> aggregateWeeklyTrendsForScopes(
            Map<String, Set<Long>> scopeIdsByPrefix,
            LocalDate startDate,
            LocalDate today,
            List<String> eligibleModeNames,
            String keyword
    );

    Page<PendingTaskItemResponse> findDashboardPendingTasks(
            Set<Long> scopedEmployeeIds,
            PendingTaskDrilldownRequest request,
            LocalDate today,
            Pageable pageable
    );

    Page<WeeklyMeetingProspectItemResponse> findWeeklyConductedProspects(
            Set<Long> scopedEmployeeIds,
            WeeklyMeetingProspectDrilldownRequest request,
            LocalDate fromDate,
            LocalDate toDate,
            Pageable pageable
    );

    List<EmployeeClientMetricsProjection> aggregateClientMetricsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            LocalDate fromDate,
            LocalDate toDate,
            boolean hasMeetingModeFilter,
            List<String> eligibleModeNames,
            String keyword
    );

    ClientBusinessDetailsResult findClientBusinessDetailsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate fromDate,
            LocalDate toDate,
            boolean hasMeetingModeFilter,
            List<String> eligibleModeNames,
            String keyword,
            int limit
    );

    record ClientBusinessDetailsResult(
            List<ClientBusinessDetailItem> items,
            long totalCount,
            int limit,
            boolean truncated
    ) {
    }

    Page<RmTlClientDrilldownItemResponse> findRmTlDashboardClients(
            Set<Long> scopedEmployeeIds,
            RmTlClientDrilldownRequest request,
            Pageable pageable
    );
}
