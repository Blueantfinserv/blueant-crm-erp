package com.blueant_crm_erp.meeting.controller;

import com.blueant_crm_erp.meeting.dto.request.MeetingVerificationRequest;
import com.blueant_crm_erp.meeting.dto.response.MeetingResponse;
import com.blueant_crm_erp.meeting.dto.response.PcVerificationDraftResponse;
import com.blueant_crm_erp.meeting.service.PcVerificationDraftService;
import com.blueant_crm_erp.meeting.service.ProcessCoordinatorService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/meetings/verification")
@RequiredArgsConstructor
public class ProcessCoordinatorController {

    private final ProcessCoordinatorService processCoordinatorService;
    private final PcVerificationDraftService pcVerificationDraftService;

    @PostMapping("/{meetingCode}/draft")
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PC_COORDINATOR')")
    public ResponseEntity<PcVerificationDraftResponse<MeetingVerificationRequest>> saveDraft(
            @PathVariable String meetingCode,
            @Schema(implementation = MeetingVerificationRequest.class)
            @RequestBody(required = false) JsonNode rawBody) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return ResponseEntity.ok(pcVerificationDraftService.saveLeadMeetingDraft(
                meetingCode != null ? meetingCode.trim() : null,
                rawBody,
                auth != null ? auth.getName() : "system"));
    }

    @GetMapping("/{meetingCode}/draft")
    @PreAuthorize("hasAnyAuthority('MEETING_READ', 'MEETING_VERIFY') or hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PC_COORDINATOR', 'SALES_COORDINATOR', 'SALES_MANAGER', 'SALES_MANAGER_TEAM_LEADER', 'SALES_MANAGER_HEAD')")
    public ResponseEntity<PcVerificationDraftResponse<MeetingVerificationRequest>> getDraft(
            @PathVariable String meetingCode) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return ResponseEntity.ok(pcVerificationDraftService.getLeadMeetingDraft(
                meetingCode != null ? meetingCode.trim() : null,
                auth != null ? auth.getName() : "system"));
    }

    @PostMapping("/{meetingCode}/verify")
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<MeetingResponse> verifyMeeting(
            @PathVariable String meetingCode,
            @Schema(implementation = MeetingVerificationRequest.class)
            @RequestBody(required = false) JsonNode rawBody) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return ResponseEntity.ok(pcVerificationDraftService.finalizeLeadMeetingVerify(
                meetingCode != null ? meetingCode.trim() : null,
                rawBody,
                auth.getName()));
    }

    @PostMapping("/{meetingCode}/reject")
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<MeetingResponse> rejectMeeting(
            @PathVariable String meetingCode,
            @RequestParam(required = false) String reason) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return ResponseEntity.ok(pcVerificationDraftService.finalizeLeadMeetingReject(
                meetingCode != null ? meetingCode.trim() : null,
                reason,
                auth.getName()));
    }

    @GetMapping("/{meetingCode}")
    @PreAuthorize("hasAnyAuthority('MEETING_READ', 'MEETING_VERIFY') or hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PC_COORDINATOR', 'SALES_COORDINATOR')")
    public ResponseEntity<com.blueant_crm_erp.meeting.dto.response.MeetingVerificationResponse> getVerification(
            @PathVariable String meetingCode) {
        return ResponseEntity.ok(processCoordinatorService.getVerification(meetingCode != null ? meetingCode.trim() : null));
    }
}
