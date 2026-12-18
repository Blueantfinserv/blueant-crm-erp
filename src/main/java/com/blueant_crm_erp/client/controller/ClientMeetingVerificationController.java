package com.blueant_crm_erp.client.controller;

import com.blueant_crm_erp.client.dto.request.ClientMeetingVerificationRequest;
import com.blueant_crm_erp.client.dto.request.ClientMeetingVerificationSearchRequest;
import com.blueant_crm_erp.client.dto.response.ClientMeetingVerificationResponse;
import com.blueant_crm_erp.client.service.ClientVerificationService;
import com.blueant_crm_erp.common.dto.response.ApiResponse;
import com.blueant_crm_erp.common.dto.response.PageResponse;
import com.blueant_crm_erp.meeting.dto.response.PcVerificationDraftResponse;
import com.blueant_crm_erp.meeting.service.PcVerificationDraftService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/v1/client-meetings/verification")
@RequiredArgsConstructor
@Tag(name = "Client Meeting Verification API", description = "Endpoints for Process Coordinator Client Meeting Verification")
public class ClientMeetingVerificationController {

    private final ClientVerificationService clientVerificationService;
    private final PcVerificationDraftService pcVerificationDraftService;

    @Operation(summary = "Get pending client meeting verifications", description = "Returns client meetings awaiting PC verification")
    @GetMapping("/pending")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAnyRole('PC_COORDINATOR', 'ADMIN', 'SUPER_ADMIN')")
    public ApiResponse<PageResponse<ClientMeetingVerificationResponse>> getPendingVerifications(Pageable pageable) {
        PageResponse<ClientMeetingVerificationResponse> response = clientVerificationService.getPendingVerifications(pageable);
        return ApiResponse.success("Pending client meeting verifications retrieved successfully", response);
    }

    @Operation(summary = "Get verified client meeting verifications", description = "Returns client meetings verified by PC")
    @GetMapping("/verified")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAnyRole('PC_COORDINATOR', 'ADMIN', 'SUPER_ADMIN')")
    public ApiResponse<PageResponse<ClientMeetingVerificationResponse>> getVerifiedVerifications(Pageable pageable) {
        PageResponse<ClientMeetingVerificationResponse> response = clientVerificationService.getVerifiedVerifications(pageable);
        return ApiResponse.success("Verified client meeting verifications retrieved successfully", response);
    }

    @Operation(summary = "Search client meeting verifications", description = "Advanced search and filtering for client meeting verifications with role, date, client, and business filters")
    @PostMapping("/search")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAuthority('MEETING_READ') or hasAnyRole('PC_COORDINATOR', 'ADMIN', 'SUPER_ADMIN', 'RELATIONSHIP_MANAGER', 'SALES_COORDINATOR')")
    public ApiResponse<PageResponse<ClientMeetingVerificationResponse>> searchVerifications(
            @Valid @RequestBody(required = false) ClientMeetingVerificationSearchRequest request,
            Pageable pageable,
            Principal principal) {
        String currentUser = principal != null ? principal.getName() : "system";
        PageResponse<ClientMeetingVerificationResponse> response = clientVerificationService.searchVerifications(request, pageable, currentUser);
        return ApiResponse.success("Client meeting verifications retrieved successfully", response);
    }

    @Operation(summary = "Get verification attempt history", description = "Returns all historical verification attempts for a client meeting")
    @GetMapping("/{meetingCode}/history")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAnyRole('PC_COORDINATOR', 'ADMIN', 'SUPER_ADMIN')")
    public ApiResponse<List<ClientMeetingVerificationResponse>> getVerificationHistory(@PathVariable String meetingCode) {
        List<ClientMeetingVerificationResponse> history = clientVerificationService.getVerificationHistory(meetingCode);
        return ApiResponse.success("Verification history retrieved successfully", history);
    }

    @Operation(summary = "Save client meeting verification draft", description = "Creates or updates the active PC verification draft without altering final verification status or counts")
    @PostMapping("/{meetingCode}/draft")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAnyRole('PC_COORDINATOR', 'ADMIN', 'SUPER_ADMIN')")
    public ApiResponse<PcVerificationDraftResponse<ClientMeetingVerificationRequest>> saveDraft(
            @PathVariable String meetingCode,
            @Schema(implementation = ClientMeetingVerificationRequest.class)
            @RequestBody(required = false) JsonNode rawBody,
            Principal principal) {
        String currentUser = principal != null ? principal.getName() : "system";
        PcVerificationDraftResponse<ClientMeetingVerificationRequest> response =
                pcVerificationDraftService.saveClientMeetingDraft(meetingCode, rawBody, currentUser);
        return ApiResponse.success("Client meeting verification draft saved successfully", response);
    }

    @Operation(summary = "Get client meeting verification draft", description = "Retrieves the active PC verification draft for the client meeting verification attempt")
    @GetMapping("/{meetingCode}/draft")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAuthority('MEETING_READ') or hasAnyRole('PC_COORDINATOR', 'ADMIN', 'SUPER_ADMIN', 'RELATIONSHIP_MANAGER', 'SALES_COORDINATOR')")
    public ApiResponse<PcVerificationDraftResponse<ClientMeetingVerificationRequest>> getDraft(
            @PathVariable String meetingCode,
            Principal principal) {
        String currentUser = principal != null ? principal.getName() : "system";
        PcVerificationDraftResponse<ClientMeetingVerificationRequest> response =
                pcVerificationDraftService.getClientMeetingDraft(meetingCode, currentUser);
        return ApiResponse.success("Client meeting verification draft retrieved successfully", response);
    }

    @Operation(summary = "Verify client meeting", description = "Verifies a conducted or not conducted client meeting with conditional questions, merging any active draft")
    @PostMapping("/{meetingCode}/verify")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAnyRole('PC_COORDINATOR', 'ADMIN', 'SUPER_ADMIN')")
    public ApiResponse<ClientMeetingVerificationResponse> verifyMeeting(
            @PathVariable String meetingCode,
            @Schema(implementation = ClientMeetingVerificationRequest.class)
            @RequestBody(required = false) JsonNode rawBody,
            Principal principal) {
        String currentUser = principal != null ? principal.getName() : "system";
        ClientMeetingVerificationResponse response =
                pcVerificationDraftService.finalizeClientMeetingVerify(meetingCode, rawBody, currentUser);
        return ApiResponse.success("Client meeting verified successfully", response);
    }

    @Operation(summary = "Reject client meeting", description = "Rejects a client meeting with mandatory reason (or saved draft reason fallback), preserving history for resubmission")
    @PostMapping("/{meetingCode}/reject")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAnyRole('PC_COORDINATOR', 'ADMIN', 'SUPER_ADMIN')")
    public ApiResponse<ClientMeetingVerificationResponse> rejectMeeting(
            @PathVariable String meetingCode,
            @RequestParam(required = false) String reason,
            Principal principal) {
        String currentUser = principal != null ? principal.getName() : "system";
        ClientMeetingVerificationResponse response =
                pcVerificationDraftService.finalizeClientMeetingReject(meetingCode, reason, currentUser);
        return ApiResponse.success("Client meeting rejected successfully", response);
    }

    @Operation(summary = "Get available PC verification business options", description = "Returns the 23 supported business options for PC verification")
    @GetMapping("/business-options")
    @ResponseStatus(HttpStatus.OK)
    @PreAuthorize("hasAuthority('MEETING_VERIFY') or hasAnyRole('PC_COORDINATOR', 'ADMIN', 'SUPER_ADMIN')")
    public ApiResponse<List<String>> getBusinessOptions() {
        List<String> options = clientVerificationService.getBusinessOptions();
        return ApiResponse.success("Business options retrieved successfully", options);
    }
}
