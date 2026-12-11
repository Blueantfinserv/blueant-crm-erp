package com.blueant_crm_erp.meeting.controller;

import com.blueant_crm_erp.common.dto.response.ApiResponse;
import com.blueant_crm_erp.common.dto.response.PageResponse;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.response.MeetingDashboardSummaryResponse;
import com.blueant_crm_erp.meeting.dto.response.MeetingSummaryResponse;
import com.blueant_crm_erp.meeting.dto.response.MemberMeetingPerformanceResponse;
import com.blueant_crm_erp.meeting.dto.response.TeamMeetingPerformanceResponse;
import com.blueant_crm_erp.meeting.service.MeetingDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/v1/meetings/dashboard")
@RequiredArgsConstructor
@Tag(name = "Meeting Dashboard API", description = "Role-scoped Sales Management (SM -> SM_TL -> SM_HEAD) meeting dashboards")
public class MeetingDashboardController {

    private final MeetingDashboardService meetingDashboardService;

    @PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/summary")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Get aggregated Sales Management Prospect Meeting dashboard summary")
    public ApiResponse<MeetingDashboardSummaryResponse> getDashboardSummary(
            @Valid @RequestBody(required = false) MeetingDashboardRequest request) {
        return ApiResponse.success(meetingDashboardService.getDashboardSummary(request));
    }

    @PreAuthorize("hasAuthority('MEETING_TEAM_MEMBER_VIEW') or hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/member-performance")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Get individual SM member-wise meeting performance within authorized scope")
    public ApiResponse<List<MemberMeetingPerformanceResponse>> getMemberPerformance(
            @Valid @RequestBody(required = false) MeetingDashboardRequest request) {
        return ApiResponse.success(meetingDashboardService.getMemberPerformance(request));
    }

    @PreAuthorize("hasAuthority('MEETING_DASHBOARD_TEAM') or hasAuthority('MEETING_DASHBOARD_HIERARCHY') or hasAuthority('MEETING_TL_MEMBER_VIEW') or hasAnyRole('SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/team-performance")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Get SM_TL team-wise aggregated and member-wise meeting performance")
    public ApiResponse<List<TeamMeetingPerformanceResponse>> getTeamPerformance(
            @Valid @RequestBody(required = false) MeetingDashboardRequest request) {
        return ApiResponse.success(meetingDashboardService.getTeamPerformance(request));
    }

    @PreAuthorize("hasAuthority('MEETING_DASHBOARD_OWN') or hasAnyRole('SALES_MANAGER', 'SM_TL', 'SM_HEAD', 'ADMIN', 'SUPER_ADMIN')")
    @PostMapping("/meetings")
    @ResponseStatus(HttpStatus.OK)
    @Operation(summary = "Get paginated Prospect Meeting records within authorized Sales Management hierarchy")
    public ApiResponse<PageResponse<MeetingSummaryResponse>> getDashboardMeetings(
            @Valid @RequestBody(required = false) MeetingDashboardRequest request,
            Pageable pageable) {
        return ApiResponse.success(meetingDashboardService.getDashboardMeetings(request, pageable));
    }
}
