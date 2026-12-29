package com.blueant_crm_erp.meeting.controller;

import com.blueant_crm_erp.common.dto.response.ApiResponse;
import com.blueant_crm_erp.common.dto.response.PageResponse;
import com.blueant_crm_erp.meeting.dto.request.ConversionDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.RmTlAnalyticsRequest;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.WeeklyMeetingProspectDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.response.ConversionDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse;
import com.blueant_crm_erp.meeting.dto.response.MeetingSummaryResponse;
import com.blueant_crm_erp.meeting.dto.response.MemberMeetingPerformanceResponse;
import com.blueant_crm_erp.meeting.dto.response.PendingTaskItemResponse;
import com.blueant_crm_erp.meeting.dto.response.ProspectDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse;
import com.blueant_crm_erp.meeting.dto.response.RmTlClient360Response;
import com.blueant_crm_erp.meeting.dto.response.RmTlClientDrilldownItemResponse;
import com.blueant_crm_erp.meeting.dto.response.TeamMeetingPerformanceResponse;
import com.blueant_crm_erp.meeting.dto.response.WeeklyMeetingProspectItemResponse;
import com.blueant_crm_erp.meeting.service.MeetingDashboardService;
import com.blueant_crm_erp.meeting.service.RmTlAnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/v1/meetings/dashboard")
@RequiredArgsConstructor
@Tag(name = "Meeting Dashboard API", description = "Role-scoped Sales Management (SM -> SM_TL -> SM_HEAD) meeting dashboards")
public class MeetingDashboardController {

    private final MeetingDashboardService meetingDashboardService;
    private final RmTlAnalyticsService rmTlAnalyticsService;

    @PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'RM_TL', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/summary")
    @ResponseStatus(HttpStatus.OK)
    @Operation(
            summary = "Get aggregated Sales Management Prospect Meeting dashboard summary",
            description = "Returns legacy combined meeting metrics plus additive SalesScopeDashboardMetrics (teamMetrics & ownDashboardMetrics). "
                    + "Completed meeting cards count ACTIVE non-deleted meetings with meeting_status=COMPLETED, meeting_conducted=CONDUCTED, "
                    + "and meeting_mode in (PHYSICAL, ONLINE, PHONE) without requiring PC verification (preserving SM completedMeetings parity). "
                    + "Clients Made counts are anchored on immutable first Lead->CONVERTED event timestamps (converted_at & converted_sales_person_id). "
                    + "pendingTask combines non-overdue eligible pending leads without an active scheduled FOLLOW_UP meeting "
                    + "plus eligible active scheduled/rescheduled FOLLOW_UP meeting tasks on eligible non-overdue prospects without double counting. "
                    + "Note: legacy filters (meetingStatuses, verificationStatuses, meetingTypes, meetingConducted) apply only to legacy meeting counters, "
                    + "while teamMetrics/ownDashboardMetrics use hierarchy scope, keyword, meetingModes, and optional fromDate/toDate for 4+ completed meetings.")
    public ApiResponse<MeetingDashboardSummaryResponse> getDashboardSummary(
            @Valid @RequestBody(required = false) MeetingDashboardRequest request) {
        return ApiResponse.success(meetingDashboardService.getDashboardSummary(request));
    }

    @PreAuthorize("hasAuthority('MEETING_TEAM_MEMBER_VIEW') or hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'RM_TL', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/member-performance")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Get individual SM member-wise meeting performance within authorized scope")
    public ApiResponse<List<MemberMeetingPerformanceResponse>> getMemberPerformance(
            @Valid @RequestBody(required = false) MeetingDashboardRequest request) {
        return ApiResponse.success(meetingDashboardService.getMemberPerformance(request));
    }

    @PreAuthorize("hasAuthority('MEETING_DASHBOARD_TEAM') or hasAuthority('MEETING_DASHBOARD_HIERARCHY') or hasAuthority('MEETING_TL_MEMBER_VIEW') or hasAnyRole('SM_TL', 'SM_HEAD', 'RM_TL', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/team-performance")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Get SM_TL team-wise aggregated and member-wise meeting performance")
    public ApiResponse<List<TeamMeetingPerformanceResponse>> getTeamPerformance(
            @Valid @RequestBody(required = false) MeetingDashboardRequest request) {
        return ApiResponse.success(meetingDashboardService.getTeamPerformance(request));
    }

    @PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'RM_TL', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/meetings")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Get paginated Prospect Meeting records within authorized Sales Management hierarchy")
    public ApiResponse<PageResponse<MeetingSummaryResponse>> getDashboardMeetings(
            @Valid @RequestBody(required = false) MeetingDashboardRequest request,
            Pageable pageable) {
        return ApiResponse.success(meetingDashboardService.getDashboardMeetings(request, pageable));
    }

    @PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'RM_TL', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/prospects")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Get paginated eligible Prospect drill-down records within authorized Sales Management hierarchy")
    public ApiResponse<PageResponse<ProspectDashboardItemResponse>> getDashboardProspects(
            @Valid @RequestBody(required = false) ProspectDashboardDrilldownRequest request,
            Pageable pageable) {
        return ApiResponse.success(meetingDashboardService.getDashboardProspects(request, pageable));
    }

    @PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'RM_TL', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/conversions")
    @ResponseStatus(HttpStatus.OK)
    @Operation(
            summary = "Get paginated Clients Made (Lead -> CONVERTED) drill-down records within authorized Sales Management hierarchy",
            description = "Queries non-deleted leads with an immutable conversion event (converted_at IS NOT NULL and converted_sales_person_id in authorized scope), "
                    + "preserving historical conversion attribution even if the lead is later transferred or reassigned.")
    public ApiResponse<PageResponse<ConversionDashboardItemResponse>> getDashboardConversions(
            @Valid @RequestBody(required = false) ConversionDashboardDrilldownRequest request,
            Pageable pageable) {
        return ApiResponse.success(meetingDashboardService.getDashboardConversions(request, pageable));
    }

    @PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'RM_TL', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/pending-tasks")
    @ResponseStatus(HttpStatus.OK)
    @Operation(
            summary = "Get paginated deduplicated Pending Task or Today's Task drill-down items",
            description = "Matches summary.teamMetrics.pendingTask (taskScope=PENDING) and summary.teamMetrics.todaysTask (taskScope=TODAY) "
                    + "with exact 1:1 totalElements parity and deterministic sorting.")
    public ApiResponse<PageResponse<PendingTaskItemResponse>> getDashboardPendingTasks(
            @Valid @RequestBody(required = false) PendingTaskDrilldownRequest request,
            Pageable pageable) {
        return ApiResponse.success(meetingDashboardService.getDashboardPendingTasks(request, pageable));
    }

    @PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'RM_TL', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/weekly-meetings/prospects")
    @ResponseStatus(HttpStatus.OK)
    @Operation(
            summary = "Get paginated unique prospects met within a weekly trend window",
            description = "Matches weeklyConductedProspectTrend counts using unique lead deduplication (COUNT(DISTINCT lead_id)) "
                    + "over historical m.assigned_employee_id scope for COMPLETED+CONDUCTED eligible meetings.")
    public ApiResponse<PageResponse<WeeklyMeetingProspectItemResponse>> getWeeklyConductedProspects(
            @Valid @RequestBody(required = false) WeeklyMeetingProspectDrilldownRequest request,
            Pageable pageable) {
        return ApiResponse.success(meetingDashboardService.getWeeklyConductedProspects(request, pageable));
    }

    @PreAuthorize("hasRole('RM_TL')")
    @PostMapping("/clients")
    @ResponseStatus(HttpStatus.OK)
    @Operation(
            summary = "Get paginated clients owned by directly reporting RM and SC hierarchy (RM_TL only)",
            description = "Returns read-only paginated non-deleted clients owned via clients.sales_person_id "
                    + "across the authenticated RM_TL's active directly reporting RMs and SCs, including "
                    + "CRM-assigned clients with lead_id IS NULL while strictly excluding RM_TL's own clients.")
    public ApiResponse<PageResponse<RmTlClientDrilldownItemResponse>> getRmTlDashboardClients(
            @Valid @RequestBody(required = false) RmTlClientDrilldownRequest request) {
        return ApiResponse.success(meetingDashboardService.getRmTlDashboardClients(request));
    }

    @PreAuthorize("hasRole('RM_TL')")
    @GetMapping("/clients/{clientId}/360")
    @ResponseStatus(HttpStatus.OK)
    @Operation(
            summary = "Get read-only Client 360 profile, assignment, business summary, meetings, and verification history (RM_TL only)",
            description = "Returns the complete 360-degree view for one non-deleted client currently owned within "
                    + "the authenticated RM_TL's active direct RM + SC hierarchy, excluding RM_TL personal clients.")
    public ApiResponse<RmTlClient360Response> getRmTlClient360(
            @PathVariable Long clientId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ApiResponse.success(meetingDashboardService.getRmTlClient360(clientId, fromDate, toDate));
    }

    @PreAuthorize("hasRole('RM_TL')")
    @PostMapping("/rm-tl/analytics")
    @ResponseStatus(HttpStatus.OK)
    @Operation(
            summary = "Get RM_TL Dashboard Analytics (dynamic range/granularity & backward-compatible calendar year; RM_TL only)",
            description = "Read-only analytics across active direct-report RMs and SCs (Asia/Kolkata). "
                    + "Supports dynamic mode ({fromDate, toDate, granularity: DAILY|WEEKLY|MONTHLY}) returning dynamic buckets and rangeSummary "
                    + "with Client Created, Lead/Client/Combined Meetings Conducted, Converted Leads, SIP Start/Stop, Lumpsum, Change of Broker, "
                    + "Redeem, and Business Generated Total without hardcoded date cutoffs or bucket limits. "
                    + "Also preserves backward-compatible legacy calendar-year mode ({year, anchorDate}).")
    public ApiResponse<RmTlAnalyticsResponse> getRmTlAnalytics(
            @Valid @RequestBody(required = false) RmTlAnalyticsRequest request) {
        return ApiResponse.success(rmTlAnalyticsService.getAnalytics(request));
    }
}
