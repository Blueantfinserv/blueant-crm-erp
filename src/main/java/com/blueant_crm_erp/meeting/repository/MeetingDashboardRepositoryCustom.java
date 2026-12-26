package com.blueant_crm_erp.meeting.repository;

import com.blueant_crm_erp.client.enums.ClientPaymentStatus;
import com.blueant_crm_erp.client.enums.ClientStatus;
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
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
            String keyword,
            int notMetWeeks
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
            LocalDate today,
            Pageable pageable
    );

    long countRmTlEligibleContactClients(
            Set<Long> scopedEmployeeIds,
            RmTlClientDrilldownRequest request
    );

    Optional<Client360CoreRow> findClient360Core(Long clientId);

    List<Client360MeetingRow> findClient360Meetings(Long clientId);

    List<Client360VerificationRow> findClient360Verifications(Long clientId);

    List<Client360BusinessItemRow> findClient360BusinessItems(Collection<Long> verificationIds);

    record Client360CoreRow(
            Long clientId,
            Long leadId,
            String clientCode,
            String clientName,
            ClientStatus clientStatus,
            String mobileNumber,
            String alternateMobileNumber,
            String email,
            String speciality,
            String location,
            String clinicAddress,
            String panNumber,
            String city,
            String state,
            String pinCode,
            LocalDate clientSince,
            String clientSource,
            String sourceDescription,
            String createdByRole,
            String applicationMode,
            LocalDate applicationReceivedDate,
            String investmentType,
            String amc,
            String scheme,
            BigDecimal firstInvestmentAmount,
            BigDecimal expectedMaxSIP,
            String investwellId,
            LocalDate clientReportDate,
            ClientPaymentStatus paymentStatus,
            BigDecimal paymentAmount,
            LocalDate paymentDate,
            String paymentReference,
            LocalDate nextFollowupDate,
            String bestTimeToMeet,
            String remarks,
            boolean deleted,
            Long currentOwnerEmployeeId,
            String currentOwnerEmployeeCode,
            String currentOwnerName,
            String currentOwnerRoleCode,
            LocalDate assignmentDate,
            LocalDateTime assignedAt,
            LocalDateTime createdAt,
            String createdBy,
            LocalDateTime updatedAt,
            String updatedBy
    ) {
    }

    record Client360MeetingRow(
            Long id,
            String meetingCode,
            Integer meetingNumber,
            LocalDate meetingDate,
            LocalTime meetingTime,
            MeetingMode meetingMode,
            String meetingLocation,
            MeetingStatus meetingStatus,
            MeetingConductStatus meetingConducted,
            String clientMeetingStatus,
            String aloneWith,
            String personName,
            String position,
            String businessGenerated,
            String businessTypes,
            String remarks,
            String otherInfoNotes,
            String clientRequirements,
            String preferredInvestmentService,
            LocalDate nextPlanDate,
            LocalTime nextPlanTime,
            boolean verifiedByPc,
            Long assignedEmployeeId,
            String assignedEmployeeCode,
            String assignedEmployeeName,
            String assignedEmployeeRoleCode,
            LocalDateTime createdAt,
            String createdBy,
            LocalDateTime updatedAt,
            String updatedBy
    ) {
    }

    record Client360VerificationRow(
            Long id,
            Long clientMeetingId,
            String meetingCode,
            Integer attemptNumber,
            boolean isCurrent,
            VerificationStatus verificationStatus,
            String verifiedBy,
            LocalDateTime verifiedAt,
            String rejectionReason,
            LocalDate newMeetingDate,
            LocalTime meetingTime,
            String blueantAppUsed,
            String aloneWith,
            String personName,
            String position,
            String businessGenerated,
            String investmentType,
            String businessTypes,
            BigDecimal investmentAmount,
            String remarks,
            String meetingRemarks,
            LocalDate nextFollowupDate,
            LocalDate nextPlanDate,
            LocalTime nextPlanTime,
            LocalDateTime createdAt,
            String createdBy,
            Integer meetingNumber,
            MeetingMode meetingMode,
            LocalDate meetingDate,
            LocalTime meetingTimeOfDay,
            String meetingLocation,
            MeetingConductStatus meetingConducted,
            String clientMeetingStatus,
            Long assignedEmployeeId,
            String assignedEmployeeCode,
            String assignedEmployeeName,
            String assignedEmployeeRoleCode
    ) {
    }

    record Client360BusinessItemRow(
            Long verificationId,
            String businessType,
            BigDecimal amount
    ) {
    }
}
