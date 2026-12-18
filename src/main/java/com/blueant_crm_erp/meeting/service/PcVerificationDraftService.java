package com.blueant_crm_erp.meeting.service;

import com.blueant_crm_erp.client.dto.request.ClientMeetingVerificationRequest;
import com.blueant_crm_erp.client.dto.response.ClientMeetingVerificationResponse;
import com.blueant_crm_erp.meeting.dto.request.MeetingVerificationRequest;
import com.blueant_crm_erp.meeting.dto.response.MeetingResponse;
import com.blueant_crm_erp.meeting.dto.response.PcVerificationDraftResponse;
import com.fasterxml.jackson.databind.JsonNode;

public interface PcVerificationDraftService {

    PcVerificationDraftResponse<MeetingVerificationRequest> saveLeadMeetingDraft(
            String meetingCode,
            JsonNode rawBody,
            String currentUserIdentifier);

    PcVerificationDraftResponse<MeetingVerificationRequest> getLeadMeetingDraft(
            String meetingCode,
            String currentUserIdentifier);

    MeetingResponse finalizeLeadMeetingVerify(
            String meetingCode,
            JsonNode rawBody,
            String currentUserIdentifier);

    MeetingResponse finalizeLeadMeetingReject(
            String meetingCode,
            String reason,
            String currentUserIdentifier);

    PcVerificationDraftResponse<ClientMeetingVerificationRequest> saveClientMeetingDraft(
            String meetingCode,
            JsonNode rawBody,
            String currentUserIdentifier);

    PcVerificationDraftResponse<ClientMeetingVerificationRequest> getClientMeetingDraft(
            String meetingCode,
            String currentUserIdentifier);

    ClientMeetingVerificationResponse finalizeClientMeetingVerify(
            String meetingCode,
            JsonNode rawBody,
            String currentUserIdentifier);

    ClientMeetingVerificationResponse finalizeClientMeetingReject(
            String meetingCode,
            String reason,
            String currentUserIdentifier);
}
