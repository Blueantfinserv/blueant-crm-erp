package com.blueant_crm_erp.meeting.service;

import com.blueant_crm_erp.common.dto.response.PageResponse;
import com.blueant_crm_erp.meeting.dto.request.ConversionDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.WeeklyMeetingProspectDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.response.ConversionDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse;
import com.blueant_crm_erp.meeting.dto.response.MeetingSummaryResponse;
import com.blueant_crm_erp.meeting.dto.response.MemberMeetingPerformanceResponse;
import com.blueant_crm_erp.meeting.dto.response.PendingTaskItemResponse;
import com.blueant_crm_erp.meeting.dto.response.ProspectDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.RmTlClient360Response;
import com.blueant_crm_erp.meeting.dto.response.RmTlClientDrilldownItemResponse;
import com.blueant_crm_erp.meeting.dto.response.TeamMeetingPerformanceResponse;
import com.blueant_crm_erp.meeting.dto.response.WeeklyMeetingProspectItemResponse;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;

/**
 * Read-only Sales Management (SM -> SM_TL -> SM_HEAD) Prospect Meeting dashboard service.
 */
public interface MeetingDashboardService {

    MeetingDashboardSummaryResponse getDashboardSummary(MeetingDashboardRequest request);

    List<MemberMeetingPerformanceResponse> getMemberPerformance(MeetingDashboardRequest request);

    List<TeamMeetingPerformanceResponse> getTeamPerformance(MeetingDashboardRequest request);

    PageResponse<MeetingSummaryResponse> getDashboardMeetings(MeetingDashboardRequest request, Pageable pageable);

    PageResponse<ProspectDashboardItemResponse> getDashboardProspects(
            ProspectDashboardDrilldownRequest request,
            Pageable pageable);

    PageResponse<ConversionDashboardItemResponse> getDashboardConversions(
            ConversionDashboardDrilldownRequest request,
            Pageable pageable);

    PageResponse<PendingTaskItemResponse> getDashboardPendingTasks(
            PendingTaskDrilldownRequest request,
            Pageable pageable);

    PageResponse<WeeklyMeetingProspectItemResponse> getWeeklyConductedProspects(
            WeeklyMeetingProspectDrilldownRequest request,
            Pageable pageable);

    PageResponse<RmTlClientDrilldownItemResponse> getRmTlDashboardClients(
            RmTlClientDrilldownRequest request);

    RmTlClient360Response getRmTlClient360(
            Long clientId,
            LocalDate fromDate,
            LocalDate toDate);
}
