package com.blueant_crm_erp.meeting.service.impl;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.dto.ClientBusinessItemDto;
import com.blueant_crm_erp.client.dto.request.ClientMeetingVerificationRequest;
import com.blueant_crm_erp.client.dto.response.ClientMeetingVerificationResponse;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.client.enums.PcBusinessType;
import com.blueant_crm_erp.client.repository.ClientMeetingRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingVerificationRepository;
import com.blueant_crm_erp.client.service.ClientVerificationService;
import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.exception.common.ResourceNotFoundException;
import com.blueant_crm_erp.meeting.dto.request.ClientMeetingVerificationDraftRequest;
import com.blueant_crm_erp.meeting.dto.request.LeadMeetingVerificationDraftRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingVerificationRequest;
import com.blueant_crm_erp.meeting.dto.response.MeetingResponse;
import com.blueant_crm_erp.meeting.dto.response.PcVerificationDraftResponse;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.entity.PcVerificationDraft;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.PcVerificationDraftState;
import com.blueant_crm_erp.meeting.enums.PcVerificationWorkflowType;
import com.blueant_crm_erp.meeting.enums.SalesRole;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.repository.MeetingVerificationRepository;
import com.blueant_crm_erp.meeting.repository.PcVerificationDraftRepository;
import com.blueant_crm_erp.meeting.service.PcVerificationDraftService;
import com.blueant_crm_erp.meeting.service.ProcessCoordinatorService;
import com.blueant_crm_erp.meeting.service.SalesHierarchyScopeResolver;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.UserRepository;
import com.blueant_crm_erp.util.meeting.SalesRoleResolver;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PcVerificationDraftServiceImpl implements PcVerificationDraftService {

    private static final Set<String> LEAD_DATE_ALIASES = Set.of("date", "meeting_date", "actualMeetingDate");

    private final PcVerificationDraftRepository draftRepository;
    private final MeetingRepository meetingRepository;
    private final MeetingVerificationRepository meetingVerificationRepository;
    private final ClientMeetingRepository clientMeetingRepository;
    private final ClientMeetingVerificationRepository clientMeetingVerificationRepository;
    private final ProcessCoordinatorService processCoordinatorService;
    private final ClientVerificationService clientVerificationService;
    private final SalesHierarchyScopeResolver salesHierarchyScopeResolver;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final Clock applicationClock;

    // =========================================================================
    // LEAD MEETING DRAFT & FINALIZATION
    // =========================================================================

    @Override
    @Transactional
    public PcVerificationDraftResponse<MeetingVerificationRequest> saveLeadMeetingDraft(
            String meetingCode,
            JsonNode rawBody,
            String currentUserIdentifier) {

        assertVerifierAuthority();
        Meeting meeting = lockLeadMeetingByCode(meetingCode);
        MeetingVerification verification = requirePendingLeadVerification(meeting);

        ParsedPayload<LeadMeetingVerificationDraftRequest> parsed =
                parseJson(rawBody, LeadMeetingVerificationDraftRequest.class, true);
        LeadMeetingVerificationDraftRequest incoming = parsed.dto();
        Set<String> present = parsed.presentFields();

        String lockKey = leadLockKey(meeting.getId());
        PcVerificationDraft draft = draftRepository.findActiveByLockKeyForUpdate(lockKey).orElse(null);

        LeadMeetingVerificationDraftRequest baseline = draft != null
                ? deserializeLeadDraft(draft)
                : new LeadMeetingVerificationDraftRequest();

        mergeLeadFields(baseline, incoming, present);
        if (present.contains("rejectionReason")) {
            baseline.setRejectionReason(trimToNull(incoming.getRejectionReason()));
        }

        validateBean(baseline, true);

        LocalDateTime now = LocalDateTime.now(applicationClock);
        String actor = resolveActor(currentUserIdentifier);
        String json = writeJson(toLeadVerifyRequest(baseline), true);

        if (draft == null) {
            draft = PcVerificationDraft.builder()
                    .workflowType(PcVerificationWorkflowType.LEAD_MEETING)
                    .meeting(meeting)
                    .meetingCode(meeting.getMeetingCode())
                    .draftState(PcVerificationDraftState.ACTIVE)
                    .activeLockKey(lockKey)
                    .payloadJson(json)
                    .rejectionReason(baseline.getRejectionReason())
                    .savedBy(actor)
                    .savedAt(now)
                    .build();
        } else {
            draft.setMeetingCode(meeting.getMeetingCode());
            draft.setPayloadJson(json);
            draft.setRejectionReason(baseline.getRejectionReason());
            draft.setSavedBy(actor);
            draft.setSavedAt(now);
        }

        PcVerificationDraft saved = draftRepository.saveAndFlush(draft);
        return toLeadDraftResponse(saved, meeting.getMeetingCode(), verification.getVerificationStatus(), true);
    }

    @Override
    @Transactional(readOnly = true)
    public PcVerificationDraftResponse<MeetingVerificationRequest> getLeadMeetingDraft(
            String meetingCode,
            String currentUserIdentifier) {

        Meeting meeting = findLeadMeetingByCode(meetingCode);
        assertCanReadLeadMeetingDraft(meeting);

        MeetingVerification verification = meetingVerificationRepository.findByMeetingId(meeting.getId())
                .orElse(null);
        VerificationStatus status = verification != null ? verification.getVerificationStatus() : null;

        if (status != VerificationStatus.PENDING) {
            return emptyLeadDraftResponse(meeting.getMeetingCode(), status);
        }

        Optional<PcVerificationDraft> draftOpt = draftRepository.findActiveByLockKey(leadLockKey(meeting.getId()));
        if (draftOpt.isEmpty()) {
            return emptyLeadDraftResponse(meeting.getMeetingCode(), status);
        }

        PcVerificationDraft draft = draftOpt.get();
        return toLeadDraftResponse(draft, meeting.getMeetingCode(), status, true);
    }

    @Override
    @Transactional
    public MeetingResponse finalizeLeadMeetingVerify(
            String meetingCode,
            JsonNode rawBody,
            String currentUserIdentifier) {

        assertVerifierAuthority();
        Meeting meeting = lockLeadMeetingByCode(meetingCode);

        ParsedPayload<MeetingVerificationRequest> parsed =
                parseJson(rawBody, MeetingVerificationRequest.class, true);

        String lockKey = leadLockKey(meeting.getId());
        PcVerificationDraft draft = draftRepository.findActiveByLockKeyForUpdate(lockKey).orElse(null);

        MeetingVerificationRequest merged = draft != null
                ? deserializeLeadVerifyRequest(draft)
                : new MeetingVerificationRequest();
        mergeLeadVerifyFields(merged, parsed.dto(), parsed.presentFields());

        validateBean(merged, true);

        // Delegate to unmodified existing VERIFIED workflow
        MeetingResponse response = processCoordinatorService.verifyMeeting(
                meeting.getMeetingCode(), merged, resolveActor(currentUserIdentifier));

        if (draft != null) {
            LocalDateTime now = LocalDateTime.now(applicationClock);
            String actor = resolveActor(currentUserIdentifier);
            draft.setDraftState(PcVerificationDraftState.FINALIZED_VERIFIED);
            draft.setActiveLockKey(null);
            draft.setPayloadJson(writeJson(merged, true));
            draft.setFinalizedBy(actor);
            draft.setFinalizedAt(now);
            draftRepository.saveAndFlush(draft);
        }

        return response;
    }

    @Override
    @Transactional
    public MeetingResponse finalizeLeadMeetingReject(
            String meetingCode,
            String reason,
            String currentUserIdentifier) {

        assertVerifierAuthority();
        Meeting meeting = lockLeadMeetingByCode(meetingCode);

        String lockKey = leadLockKey(meeting.getId());
        PcVerificationDraft draft = draftRepository.findActiveByLockKeyForUpdate(lockKey).orElse(null);

        String effectiveReason = StringUtils.hasText(reason)
                ? reason.trim()
                : (draft != null ? draft.getRejectionReason() : null);

        // Delegate to unmodified existing REJECTED workflow
        MeetingResponse response = processCoordinatorService.rejectMeeting(
                meeting.getMeetingCode(), effectiveReason, resolveActor(currentUserIdentifier));

        if (draft != null) {
            LocalDateTime now = LocalDateTime.now(applicationClock);
            String actor = resolveActor(currentUserIdentifier);
            draft.setDraftState(PcVerificationDraftState.FINALIZED_REJECTED);
            draft.setActiveLockKey(null);
            draft.setRejectionReason(effectiveReason);
            draft.setFinalizedBy(actor);
            draft.setFinalizedAt(now);
            draftRepository.saveAndFlush(draft);
        }

        return response;
    }

    // =========================================================================
    // CLIENT MEETING DRAFT & FINALIZATION
    // =========================================================================

    @Override
    @Transactional
    public PcVerificationDraftResponse<ClientMeetingVerificationRequest> saveClientMeetingDraft(
            String meetingCode,
            JsonNode rawBody,
            String currentUserIdentifier) {

        assertVerifierAuthority();
        ClientMeeting meeting = lockClientMeetingByCode(meetingCode);
        ClientMeetingVerification currentVerif = requirePendingClientVerification(meeting);

        ParsedPayload<ClientMeetingVerificationDraftRequest> parsed =
                parseJson(rawBody, ClientMeetingVerificationDraftRequest.class, false);
        ClientMeetingVerificationDraftRequest incoming = parsed.dto();
        Set<String> present = parsed.presentFields();

        String lockKey = clientLockKey(meeting.getId());
        PcVerificationDraft draft = resolveMatchingClientDraftForUpdate(meeting, currentVerif, lockKey, true);

        ClientMeetingVerificationDraftRequest baseline = draft != null
                ? deserializeClientDraft(draft)
                : new ClientMeetingVerificationDraftRequest();

        mergeClientFields(baseline, incoming, present);
        if (present.contains("rejectionReason")) {
            baseline.setRejectionReason(trimToNull(incoming.getRejectionReason()));
        }

        validateClientBusinessConsistency(
                present,
                incoming.getBusinessTypes(),
                incoming.getInvestmentType(),
                baseline.getBusinessGenerated());
        validateBean(baseline, false);
        validateClientDraftPartial(baseline);

        LocalDateTime now = LocalDateTime.now(applicationClock);
        String actor = resolveActor(currentUserIdentifier);
        String json = writeJson(toClientVerifyRequest(baseline), false);

        if (draft == null) {
            draft = PcVerificationDraft.builder()
                    .workflowType(PcVerificationWorkflowType.CLIENT_MEETING)
                    .clientMeeting(meeting)
                    .clientMeetingVerification(currentVerif)
                    .verificationAttemptNumber(currentVerif.getAttemptNumber())
                    .meetingCode(meeting.getMeetingCode())
                    .draftState(PcVerificationDraftState.ACTIVE)
                    .activeLockKey(lockKey)
                    .payloadJson(json)
                    .rejectionReason(baseline.getRejectionReason())
                    .savedBy(actor)
                    .savedAt(now)
                    .build();
        } else {
            draft.setMeetingCode(meeting.getMeetingCode());
            draft.setPayloadJson(json);
            draft.setRejectionReason(baseline.getRejectionReason());
            draft.setSavedBy(actor);
            draft.setSavedAt(now);
        }

        PcVerificationDraft saved = draftRepository.saveAndFlush(draft);
        return toClientDraftResponse(saved, meeting.getMeetingCode(), currentVerif.getAttemptNumber(), currentVerif.getVerificationStatus(), true);
    }

    @Override
    @Transactional(readOnly = true)
    public PcVerificationDraftResponse<ClientMeetingVerificationRequest> getClientMeetingDraft(
            String meetingCode,
            String currentUserIdentifier) {

        ClientMeeting meeting = findClientMeetingByCode(meetingCode);
        assertCanReadClientMeetingDraft(meeting, currentUserIdentifier);

        ClientMeetingVerification currentVerif = clientMeetingVerificationRepository
                .findByClientMeetingIdAndIsCurrentTrue(meeting.getId())
                .orElse(null);
        Integer attemptNum = currentVerif != null ? currentVerif.getAttemptNumber() : null;
        VerificationStatus status = currentVerif != null ? currentVerif.getVerificationStatus() : null;

        if (currentVerif == null || status != VerificationStatus.PENDING) {
            return emptyClientDraftResponse(meeting.getMeetingCode(), attemptNum, status);
        }

        Optional<PcVerificationDraft> draftOpt = draftRepository.findActiveByLockKey(clientLockKey(meeting.getId()));
        if (draftOpt.isEmpty()) {
            return emptyClientDraftResponse(meeting.getMeetingCode(), attemptNum, status);
        }

        PcVerificationDraft draft = draftOpt.get();
        if (!isMatchingClientAttempt(draft, meeting, currentVerif)) {
            return emptyClientDraftResponse(meeting.getMeetingCode(), attemptNum, status);
        }

        return toClientDraftResponse(draft, meeting.getMeetingCode(), attemptNum, status, true);
    }

    @Override
    @Transactional
    public ClientMeetingVerificationResponse finalizeClientMeetingVerify(
            String meetingCode,
            JsonNode rawBody,
            String currentUserIdentifier) {

        assertVerifierAuthority();
        ClientMeeting meeting = lockClientMeetingByCode(meetingCode);
        ClientMeetingVerification currentVerif = clientMeetingVerificationRepository
                .findByClientMeetingIdAndIsCurrentTrue(meeting.getId())
                .orElse(null);

        ParsedPayload<ClientMeetingVerificationRequest> parsed =
                parseJson(rawBody, ClientMeetingVerificationRequest.class, false);

        String lockKey = clientLockKey(meeting.getId());
        PcVerificationDraft draft = currentVerif != null
                ? resolveMatchingClientDraftForUpdate(meeting, currentVerif, lockKey, false)
                : null;

        ClientMeetingVerificationRequest merged = draft != null
                ? deserializeClientVerifyRequest(draft)
                : new ClientMeetingVerificationRequest();
        mergeClientVerifyFields(merged, parsed.dto(), parsed.presentFields());
        validateClientBusinessConsistency(
                parsed.presentFields(),
                parsed.dto().getBusinessTypes(),
                parsed.dto().getInvestmentType(),
                merged.getBusinessGenerated());

        validateBean(merged, false);

        // Delegate to unmodified existing VERIFIED workflow
        ClientMeetingVerificationResponse response = clientVerificationService.verifyMeeting(
                meeting.getMeetingCode(), merged, resolveActor(currentUserIdentifier));

        if (draft != null) {
            LocalDateTime now = LocalDateTime.now(applicationClock);
            String actor = resolveActor(currentUserIdentifier);
            draft.setDraftState(PcVerificationDraftState.FINALIZED_VERIFIED);
            draft.setActiveLockKey(null);
            draft.setPayloadJson(writeJson(merged, false));
            draft.setFinalizedBy(actor);
            draft.setFinalizedAt(now);
            draftRepository.saveAndFlush(draft);
        }

        return response;
    }

    @Override
    @Transactional
    public ClientMeetingVerificationResponse finalizeClientMeetingReject(
            String meetingCode,
            String reason,
            String currentUserIdentifier) {

        assertVerifierAuthority();
        ClientMeeting meeting = lockClientMeetingByCode(meetingCode);
        ClientMeetingVerification currentVerif = clientMeetingVerificationRepository
                .findByClientMeetingIdAndIsCurrentTrue(meeting.getId())
                .orElse(null);

        String lockKey = clientLockKey(meeting.getId());
        PcVerificationDraft draft = currentVerif != null
                ? resolveMatchingClientDraftForUpdate(meeting, currentVerif, lockKey, false)
                : null;

        String effectiveReason = StringUtils.hasText(reason)
                ? reason.trim()
                : (draft != null ? draft.getRejectionReason() : null);

        // Delegate to unmodified existing REJECTED workflow
        ClientMeetingVerificationResponse response = clientVerificationService.rejectMeeting(
                meeting.getMeetingCode(), effectiveReason, resolveActor(currentUserIdentifier));

        if (draft != null) {
            LocalDateTime now = LocalDateTime.now(applicationClock);
            String actor = resolveActor(currentUserIdentifier);
            draft.setDraftState(PcVerificationDraftState.FINALIZED_REJECTED);
            draft.setActiveLockKey(null);
            draft.setRejectionReason(effectiveReason);
            draft.setFinalizedBy(actor);
            draft.setFinalizedAt(now);
            draftRepository.saveAndFlush(draft);
        }

        return response;
    }

    // =========================================================================
    // CLIENT ATTEMPT ISOLATION & LOCK HELPERS
    // =========================================================================

    private PcVerificationDraft resolveMatchingClientDraftForUpdate(
            ClientMeeting meeting,
            ClientMeetingVerification currentVerif,
            String lockKey,
            boolean flushOnSupersede) {

        Optional<PcVerificationDraft> draftOpt = draftRepository.findActiveByLockKeyForUpdate(lockKey);
        if (draftOpt.isEmpty()) {
            return null;
        }
        PcVerificationDraft draft = draftOpt.get();
        if (isMatchingClientAttempt(draft, meeting, currentVerif)) {
            return draft;
        }

        // Stale draft from a prior attempt (attempt N) must NEVER be merged into attempt N+1
        log.warn("Superseding stale ClientMeeting draft id={} (attempt={}) on meeting {} currentAttempt={}",
                draft.getId(), draft.getVerificationAttemptNumber(), meeting.getMeetingCode(), currentVerif.getAttemptNumber());
        draft.setDraftState(PcVerificationDraftState.SUPERSEDED);
        draft.setActiveLockKey(null);
        if (flushOnSupersede) {
            draftRepository.saveAndFlush(draft);
        } else {
            draftRepository.save(draft);
        }
        return null;
    }

    private boolean isMatchingClientAttempt(
            PcVerificationDraft draft,
            ClientMeeting meeting,
            ClientMeetingVerification currentVerif) {
        return draft != null
                && draft.getWorkflowType() == PcVerificationWorkflowType.CLIENT_MEETING
                && draft.getClientMeeting() != null
                && Objects.equals(draft.getClientMeeting().getId(), meeting.getId())
                && draft.getClientMeetingVerification() != null
                && Objects.equals(draft.getClientMeetingVerification().getId(), currentVerif.getId())
                && Objects.equals(draft.getVerificationAttemptNumber(), currentVerif.getAttemptNumber());
    }

    // =========================================================================
    // EXPLICIT FIELD-PRESENCE PARSING & MERGING
    // =========================================================================

    private <T> ParsedPayload<T> parseJson(JsonNode rawBody, Class<T> dtoClass, boolean leadAliases) {
        if (rawBody == null || rawBody.isNull()) {
            return new ParsedPayload<>(newInstance(dtoClass), Set.of());
        }
        if (!rawBody.isObject()) {
            throwValidationError(leadAliases, "Verification request payload must be a JSON object.");
        }
        Set<String> present = new HashSet<>();
        Iterator<String> fieldNames = rawBody.fieldNames();
        while (fieldNames.hasNext()) {
            String name = fieldNames.next();
            if (leadAliases && LEAD_DATE_ALIASES.contains(name)) {
                present.add("meetingDate");
            } else {
                present.add(name);
            }
        }
        try {
            T dto = objectMapper.treeToValue(rawBody, dtoClass);
            if (dto == null) {
                dto = newInstance(dtoClass);
            }
            return new ParsedPayload<>(dto, present);
        } catch (JsonProcessingException e) {
            throwValidationError(leadAliases, "Invalid verification payload format: " + e.getOriginalMessage());
            return null;
        }
    }

    private <T> T newInstance(Class<T> dtoClass) {
        try {
            return dtoClass.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot instantiate " + dtoClass.getName(), e);
        }
    }

    private void mergeLeadFields(
            LeadMeetingVerificationDraftRequest target,
            LeadMeetingVerificationDraftRequest incoming,
            Set<String> present) {
        if (present.contains("remarks")) target.setRemarks(incoming.getRemarks());
        if (present.contains("aloneWith")) target.setAloneWith(incoming.getAloneWith());
        if (present.contains("personName")) target.setPersonName(incoming.getPersonName());
        if (present.contains("position")) target.setPosition(incoming.getPosition());
        if (present.contains("clientAge")) target.setClientAge(incoming.getClientAge());
        if (present.contains("maritalStatus")) target.setMaritalStatus(incoming.getMaritalStatus());
        if (present.contains("profession")) target.setProfession(incoming.getProfession());
        if (present.contains("email")) target.setEmail(incoming.getEmail());
        if (present.contains("companyName")) target.setCompanyName(incoming.getCompanyName());
        if (present.contains("anyChildren")) target.setAnyChildren(incoming.getAnyChildren());
        if (present.contains("numberOfChildren")) target.setNumberOfChildren(incoming.getNumberOfChildren());
        if (present.contains("previousInvestment")) target.setPreviousInvestment(incoming.getPreviousInvestment());
        if (present.contains("meetingDate")) target.setMeetingDate(incoming.getMeetingDate());
        if (present.contains("meetingTiming")) target.setMeetingTiming(incoming.getMeetingTiming());
        if (present.contains("ageGroup")) target.setAgeGroup(incoming.getAgeGroup());
        if (present.contains("existingSip")) target.setExistingSip(incoming.getExistingSip());
        if (present.contains("professionDetail")) target.setProfessionDetail(incoming.getProfessionDetail());
        if (present.contains("bestTimeForMeeting")) target.setBestTimeForMeeting(incoming.getBestTimeForMeeting());
        if (present.contains("meetingWith")) target.setMeetingWith(incoming.getMeetingWith());

        boolean switchedToSelf = (present.contains("aloneWith") && "SELF".equalsIgnoreCase(trimToNull(incoming.getAloneWith())))
                || (present.contains("meetingWith") && "SELF".equalsIgnoreCase(trimToNull(incoming.getMeetingWith())));
        if (switchedToSelf) {
            if (!present.contains("personName")) target.setPersonName(null);
            if (!present.contains("position")) target.setPosition(null);
        }
        if (present.contains("anyChildren") && Boolean.FALSE.equals(incoming.getAnyChildren())
                && !present.contains("numberOfChildren")) {
            target.setNumberOfChildren(0);
        }
    }

    private void mergeLeadVerifyFields(
            MeetingVerificationRequest target,
            MeetingVerificationRequest incoming,
            Set<String> present) {
        if (present.contains("remarks")) target.setRemarks(incoming.getRemarks());
        if (present.contains("aloneWith")) target.setAloneWith(incoming.getAloneWith());
        if (present.contains("personName")) target.setPersonName(incoming.getPersonName());
        if (present.contains("position")) target.setPosition(incoming.getPosition());
        if (present.contains("clientAge")) target.setClientAge(incoming.getClientAge());
        if (present.contains("maritalStatus")) target.setMaritalStatus(incoming.getMaritalStatus());
        if (present.contains("profession")) target.setProfession(incoming.getProfession());
        if (present.contains("email")) target.setEmail(incoming.getEmail());
        if (present.contains("companyName")) target.setCompanyName(incoming.getCompanyName());
        if (present.contains("anyChildren")) target.setAnyChildren(incoming.getAnyChildren());
        if (present.contains("numberOfChildren")) target.setNumberOfChildren(incoming.getNumberOfChildren());
        if (present.contains("previousInvestment")) target.setPreviousInvestment(incoming.getPreviousInvestment());
        if (present.contains("meetingDate")) target.setMeetingDate(incoming.getMeetingDate());
        if (present.contains("meetingTiming")) target.setMeetingTiming(incoming.getMeetingTiming());
        if (present.contains("ageGroup")) target.setAgeGroup(incoming.getAgeGroup());
        if (present.contains("existingSip")) target.setExistingSip(incoming.getExistingSip());
        if (present.contains("professionDetail")) target.setProfessionDetail(incoming.getProfessionDetail());
        if (present.contains("bestTimeForMeeting")) target.setBestTimeForMeeting(incoming.getBestTimeForMeeting());
        if (present.contains("meetingWith")) target.setMeetingWith(incoming.getMeetingWith());

        boolean switchedToSelf = (present.contains("aloneWith") && "SELF".equalsIgnoreCase(trimToNull(incoming.getAloneWith())))
                || (present.contains("meetingWith") && "SELF".equalsIgnoreCase(trimToNull(incoming.getMeetingWith())));
        if (switchedToSelf) {
            if (!present.contains("personName")) target.setPersonName(null);
            if (!present.contains("position")) target.setPosition(null);
        }
        if (present.contains("anyChildren") && Boolean.FALSE.equals(incoming.getAnyChildren())
                && !present.contains("numberOfChildren")) {
            target.setNumberOfChildren(0);
        }
    }

    private void mergeClientFields(
            ClientMeetingVerificationDraftRequest target,
            ClientMeetingVerificationDraftRequest incoming,
            Set<String> present) {
        if (present.contains("newMeetingDate")) target.setNewMeetingDate(incoming.getNewMeetingDate());
        if (present.contains("meetingTime")) target.setMeetingTime(incoming.getMeetingTime());
        if (present.contains("blueantAppUsed")) target.setBlueantAppUsed(incoming.getBlueantAppUsed());
        if (present.contains("aloneWith")) target.setAloneWith(incoming.getAloneWith());
        if (present.contains("personName")) target.setPersonName(incoming.getPersonName());
        if (present.contains("position")) target.setPosition(incoming.getPosition());
        if (present.contains("businessGenerated")) target.setBusinessGenerated(incoming.getBusinessGenerated());
        if (present.contains("investmentType")) target.setInvestmentType(trimToNull(incoming.getInvestmentType()));
        if (present.contains("businessTypes")) {
            target.setBusinessTypes(copyStringList(incoming.getBusinessTypes()));
        }
        if (present.contains("businessItems")) {
            target.setBusinessItems(copyBusinessItems(incoming.getBusinessItems()));
        }
        if (present.contains("investmentAmount")) target.setInvestmentAmount(incoming.getInvestmentAmount());
        if (present.contains("remarks")) target.setRemarks(incoming.getRemarks());
        if (present.contains("nextFollowupDate")) target.setNextFollowupDate(incoming.getNextFollowupDate());
        if (present.contains("meetingDate")) target.setMeetingDate(incoming.getMeetingDate());

        applyClientDomainMergeCleanup(
                present,
                incoming.getAloneWith(),
                incoming.getBusinessGenerated(),
                incoming.getBusinessItems(),
                incoming.getBusinessTypes(),
                incoming.getInvestmentType(),
                target.getBusinessTypes(),
                target.getInvestmentType(),
                () -> { target.setPersonName(null); target.setPosition(null); },
                () -> target.setBusinessItems(null),
                () -> target.setBusinessTypes(null),
                () -> target.setInvestmentType(null),
                () -> {
                    target.setBusinessItems(null);
                    target.setBusinessTypes(null);
                    target.setInvestmentType(null);
                    target.setInvestmentAmount(null);
                });
    }

    private void mergeClientVerifyFields(
            ClientMeetingVerificationRequest target,
            ClientMeetingVerificationRequest incoming,
            Set<String> present) {
        if (present.contains("newMeetingDate")) target.setNewMeetingDate(incoming.getNewMeetingDate());
        if (present.contains("meetingTime")) target.setMeetingTime(incoming.getMeetingTime());
        if (present.contains("blueantAppUsed")) target.setBlueantAppUsed(incoming.getBlueantAppUsed());
        if (present.contains("aloneWith")) target.setAloneWith(incoming.getAloneWith());
        if (present.contains("personName")) target.setPersonName(incoming.getPersonName());
        if (present.contains("position")) target.setPosition(incoming.getPosition());
        if (present.contains("businessGenerated")) target.setBusinessGenerated(incoming.getBusinessGenerated());
        if (present.contains("investmentType")) target.setInvestmentType(trimToNull(incoming.getInvestmentType()));
        if (present.contains("businessTypes")) {
            target.setBusinessTypes(copyStringList(incoming.getBusinessTypes()));
        }
        if (present.contains("businessItems")) {
            target.setBusinessItems(copyBusinessItems(incoming.getBusinessItems()));
        }
        if (present.contains("investmentAmount")) target.setInvestmentAmount(incoming.getInvestmentAmount());
        if (present.contains("remarks")) target.setRemarks(incoming.getRemarks());
        if (present.contains("nextFollowupDate")) target.setNextFollowupDate(incoming.getNextFollowupDate());
        if (present.contains("meetingDate")) target.setMeetingDate(incoming.getMeetingDate());

        applyClientDomainMergeCleanup(
                present,
                incoming.getAloneWith(),
                incoming.getBusinessGenerated(),
                incoming.getBusinessItems(),
                incoming.getBusinessTypes(),
                incoming.getInvestmentType(),
                target.getBusinessTypes(),
                target.getInvestmentType(),
                () -> { target.setPersonName(null); target.setPosition(null); },
                () -> target.setBusinessItems(null),
                () -> target.setBusinessTypes(null),
                () -> target.setInvestmentType(null),
                () -> {
                    target.setBusinessItems(null);
                    target.setBusinessTypes(null);
                    target.setInvestmentType(null);
                    target.setInvestmentAmount(null);
                });
    }

    /**
     * Enforces deterministic partial-merge domain rules for Client Meeting drafts and final payloads:
     * <ol>
     *   <li>Switching {@code aloneWith} to {@code SELF} clears stale {@code personName}/{@code position} when omitted.</li>
     *   <li>Setting {@code businessGenerated} to {@code NO} clears all dependent business fields
     *       ({@code businessItems}, {@code businessTypes}, {@code investmentType}, {@code investmentAmount})
     *       regardless of whether {@code businessItems} was omitted, explicit {@code null}, or {@code []}.</li>
     *   <li>Structured {@code businessItems} remains primary over legacy {@code businessTypes}/{@code investmentType}.</li>
     *   <li>When one of {@code businessTypes} or {@code investmentType} is explicitly updated while the other is omitted,
     *       the omitted field is retained only if semantically compatible; otherwise it is cleared so a stale value
     *       never shadows the explicit update.</li>
     * </ol>
     */
    private void applyClientDomainMergeCleanup(
            Set<String> present,
            String incomingAloneWith,
            String incomingBusinessGenerated,
            List<ClientBusinessItemDto> incomingItems,
            List<String> incomingTypes,
            String incomingInvestmentType,
            List<String> mergedBusinessTypes,
            String mergedInvestmentType,
            Runnable clearPerson,
            Runnable clearItems,
            Runnable clearBusinessTypes,
            Runnable clearInvestmentType,
            Runnable clearAllBusiness) {
        if (present.contains("aloneWith") && "SELF".equalsIgnoreCase(trimToNull(incomingAloneWith))) {
            if (!present.contains("personName") && !present.contains("position")) {
                clearPerson.run();
            }
        }
        if (present.contains("businessGenerated") && "NO".equalsIgnoreCase(trimToNull(incomingBusinessGenerated))) {
            clearAllBusiness.run();
            return;
        }
        // Keep structured businessItems and legacy businessTypes/investmentType consistent across partial updates
        boolean hasIncomingItems = present.contains("businessItems") && incomingItems != null && !incomingItems.isEmpty();
        boolean hasIncomingTypes = present.contains("businessTypes") && incomingTypes != null && !incomingTypes.isEmpty();
        boolean hasIncomingInvType = present.contains("investmentType") && StringUtils.hasText(incomingInvestmentType);

        if (hasIncomingItems && !present.contains("businessTypes") && !present.contains("investmentType")) {
            clearBusinessTypes.run();
            clearInvestmentType.run();
        } else if (hasIncomingTypes || hasIncomingInvType) {
            if (!present.contains("businessItems")) {
                clearItems.run();
            }
        }

        // Legacy precedence rule: never allow an omitted stale partner field to override a newly supplied one
        if (hasIncomingInvType && !present.contains("businessTypes")
                && !areLegacyBusinessFieldsCompatible(mergedBusinessTypes, incomingInvestmentType)) {
            clearBusinessTypes.run();
        }
        if (hasIncomingTypes && !present.contains("investmentType")
                && !areLegacyBusinessFieldsCompatible(incomingTypes, mergedInvestmentType)) {
            clearInvestmentType.run();
        }
    }

    private void validateClientBusinessConsistency(
            Set<String> present,
            List<String> incomingTypes,
            String incomingInvestmentType,
            String mergedBusinessGenerated) {
        if ("NO".equalsIgnoreCase(trimToNull(mergedBusinessGenerated))) {
            return;
        }
        boolean hasTypes = present.contains("businessTypes") && incomingTypes != null && !incomingTypes.isEmpty();
        boolean hasInvType = present.contains("investmentType") && StringUtils.hasText(incomingInvestmentType);
        if (hasTypes && hasInvType) {
            Set<String> typeSet = parseBusinessTypeList(incomingTypes, true);
            Set<String> invSet = parseInvestmentTypeString(incomingInvestmentType, true);
            if (!typeSet.equals(invSet)) {
                throw new BadRequestException(
                        "Conflicting businessTypes and investmentType values supplied; specify compatible categories or omit one field.");
            }
        }
    }

    private boolean areLegacyBusinessFieldsCompatible(List<String> businessTypes, String investmentType) {
        if (businessTypes == null || businessTypes.isEmpty() || !StringUtils.hasText(investmentType)) {
            return false;
        }
        Set<String> typeSet = parseBusinessTypeList(businessTypes, false);
        Set<String> invSet = parseInvestmentTypeString(investmentType, false);
        return !typeSet.isEmpty() && typeSet.equals(invSet);
    }

    private Set<String> parseBusinessTypeList(List<String> types, boolean failOnInvalid) {
        Set<String> normalized = new LinkedHashSet<>();
        for (String type : types) {
            if (!StringUtils.hasText(type) || !PcBusinessType.isValid(type)) {
                if (failOnInvalid) {
                    throw new BadRequestException("Unsupported business/service type: '" + type + "'.");
                }
                continue;
            }
            normalized.add(PcBusinessType.normalize(type));
        }
        return normalized;
    }

    private Set<String> parseInvestmentTypeString(String investmentType, boolean failOnInvalid) {
        Set<String> normalized = new LinkedHashSet<>();
        for (String token : investmentType.split(",")) {
            String trimmed = token != null ? token.trim() : "";
            if (trimmed.isEmpty()) {
                continue;
            }
            if (!PcBusinessType.isValid(trimmed)) {
                if (failOnInvalid) {
                    throw new BadRequestException("Unsupported business/service type: '" + trimmed + "'.");
                }
                continue;
            }
            normalized.add(PcBusinessType.normalize(trimmed));
        }
        return normalized;
    }

    // =========================================================================
    // VALIDATION & AUTHORIZATION
    // =========================================================================

    private <T> void validateBean(T dto, boolean useIllegalArgument) {
        Set<ConstraintViolation<T>> violations = validator.validate(dto);
        if (!violations.isEmpty()) {
            String msg = violations.iterator().next().getMessage();
            throwValidationError(useIllegalArgument, msg);
        }
    }

    private void validateClientDraftPartial(ClientMeetingVerificationDraftRequest req) {
        if (req.getInvestmentAmount() != null && req.getInvestmentAmount().compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("Investment Amount cannot be negative.");
        }
        if (req.getBusinessItems() != null) {
            Set<String> seen = new HashSet<>();
            for (ClientBusinessItemDto item : req.getBusinessItems()) {
                if (item == null || !StringUtils.hasText(item.getBusinessType())) {
                    throw new BadRequestException("Business type is required for each business item.");
                }
                if (!PcBusinessType.isValid(item.getBusinessType())) {
                    throw new BadRequestException("Unsupported business/service type: '" + item.getBusinessType() + "'.");
                }
                String normalized = PcBusinessType.normalize(item.getBusinessType());
                if (!seen.add(normalized)) {
                    throw new BadRequestException("Duplicate business type is not allowed: " + item.getBusinessType());
                }
                if (item.getAmount() != null && item.getAmount().compareTo(BigDecimal.ZERO) < 0) {
                    throw new BadRequestException("Amount cannot be negative for category: " + item.getBusinessType());
                }
            }
        }
        if (req.getBusinessTypes() != null) {
            parseBusinessTypeList(req.getBusinessTypes(), true);
        }
        if (StringUtils.hasText(req.getInvestmentType())
                && !"NO".equalsIgnoreCase(trimToNull(req.getBusinessGenerated()))) {
            parseInvestmentTypeString(req.getInvestmentType(), true);
        }
    }

    private void assertVerifierAuthority() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("Authentication is required.");
        }
        boolean allowed = auth.getAuthorities().stream().anyMatch(a -> {
            String name = a.getAuthority().trim().toUpperCase(Locale.ROOT);
            return name.equals("MEETING_VERIFY")
                    || name.equals("ROLE_ADMIN")
                    || name.equals("ADMIN")
                    || name.equals("ROLE_SUPER_ADMIN")
                    || name.equals("SUPER_ADMIN")
                    || name.equals("ROLE_" + BootstrapConstants.ROLE_PC_COORDINATOR)
                    || name.equals(BootstrapConstants.ROLE_PC_COORDINATOR);
        });
        if (!allowed) {
            throw new AccessDeniedException("User does not have PC verification permission.");
        }
    }

    private void assertCanReadLeadMeetingDraft(Meeting meeting) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("Authentication is required.");
        }
        boolean elevated = auth.getAuthorities().stream().anyMatch(a -> {
            String name = a.getAuthority().trim().toUpperCase(Locale.ROOT);
            return name.equals("MEETING_VERIFY")
                    || name.equals("ROLE_ADMIN")
                    || name.equals("ADMIN")
                    || name.equals("ROLE_SUPER_ADMIN")
                    || name.equals("SUPER_ADMIN")
                    || name.equals("ROLE_" + BootstrapConstants.ROLE_PC_COORDINATOR)
                    || name.equals(BootstrapConstants.ROLE_PC_COORDINATOR)
                    || name.equals("ROLE_" + BootstrapConstants.ROLE_SALES_COORDINATOR)
                    || name.equals(BootstrapConstants.ROLE_SALES_COORDINATOR);
        });
        if (elevated) {
            return;
        }
        SalesHierarchyScopeResolver.ResolvedHierarchyScope scope = salesHierarchyScopeResolver.resolveScope(null);
        Long ownerId = meeting.getAssignedEmployee() != null
                ? meeting.getAssignedEmployee().getId()
                : (meeting.getLead() != null && meeting.getLead().getAssignedSalesPerson() != null
                    ? meeting.getLead().getAssignedSalesPerson().getId()
                    : null);
        if (ownerId == null || !scope.authorizedEmployeeIds().contains(ownerId)) {
            throw new AccessDeniedException("You are not authorized to access this meeting verification draft.");
        }
    }

    private void assertCanReadClientMeetingDraft(ClientMeeting meeting, String currentUserIdentifier) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("Authentication is required.");
        }
        boolean hasElevatedAuth = auth.getAuthorities().stream().anyMatch(a -> {
            String name = a.getAuthority().trim().toUpperCase(Locale.ROOT);
            return name.equals("MEETING_VERIFY")
                    || name.equals("ROLE_ADMIN")
                    || name.equals("ADMIN")
                    || name.equals("ROLE_SUPER_ADMIN")
                    || name.equals("SUPER_ADMIN")
                    || name.equals("ROLE_" + BootstrapConstants.ROLE_PC_COORDINATOR)
                    || name.equals(BootstrapConstants.ROLE_PC_COORDINATOR);
        });
        User caller = resolveUserOrNull(currentUserIdentifier);
        if (hasElevatedAuth || isAdminUser(caller) || isPcUser(caller)) {
            return;
        }
        if (caller == null || SalesRoleResolver.resolveRole(caller) == SalesRole.SM) {
            throw new AccessDeniedException("You are not authorized to access this client meeting verification draft.");
        }
        Client client = meeting.getClient();
        Long callerId = caller.getId();
        boolean ownsMeeting = meeting.getAssignedEmployee() != null && Objects.equals(meeting.getAssignedEmployee().getId(), callerId);
        boolean ownsClientSales = client != null && client.getSalesPerson() != null && Objects.equals(client.getSalesPerson().getId(), callerId);
        boolean ownsClientRm = client != null && client.getRelationshipManager() != null && Objects.equals(client.getRelationshipManager().getId(), callerId);
        if (!ownsMeeting && !ownsClientSales && !ownsClientRm) {
            throw new AccessDeniedException("You are not authorized to access this client meeting verification draft.");
        }
    }

    // =========================================================================
    // LOOKUPS, LOCKING, SERIALIZATION & RESPONSE MAPPING
    // =========================================================================

    private Meeting lockLeadMeetingByCode(String meetingCode) {
        if (!StringUtils.hasText(meetingCode)) {
            throw new ResourceNotFoundException("Meeting code is required.");
        }
        return meetingRepository.findByMeetingCodeNormalizedForUpdate(meetingCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with code: " + meetingCode));
    }

    private Meeting findLeadMeetingByCode(String meetingCode) {
        if (!StringUtils.hasText(meetingCode)) {
            throw new ResourceNotFoundException("Meeting code is required.");
        }
        String normalized = meetingCode.trim();
        return meetingRepository.findByMeetingCode(normalized)
                .or(() -> meetingRepository.findByMeetingCodeIgnoreCase(normalized))
                .or(() -> meetingRepository.findByMeetingCodeNormalized(normalized))
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with code: " + meetingCode));
    }

    private ClientMeeting lockClientMeetingByCode(String meetingCode) {
        if (!StringUtils.hasText(meetingCode)) {
            throw new ResourceNotFoundException("Client meeting code is required.");
        }
        return clientMeetingRepository.findByMeetingCodeForUpdate(meetingCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Client meeting not found: " + meetingCode));
    }

    private ClientMeeting findClientMeetingByCode(String meetingCode) {
        if (!StringUtils.hasText(meetingCode)) {
            throw new ResourceNotFoundException("Client meeting code is required.");
        }
        return clientMeetingRepository.findByMeetingCode(meetingCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Client meeting not found: " + meetingCode));
    }

    private MeetingVerification requirePendingLeadVerification(Meeting meeting) {
        if (meeting.getMeetingStatus() != MeetingStatus.COMPLETED
                && meeting.getMeetingStatus() != MeetingStatus.NOT_CONDUCTED) {
            throw new IllegalArgumentException("Meeting must be completed.");
        }
        MeetingVerification verification = meetingVerificationRepository.findByMeetingId(meeting.getId())
                .orElseThrow(() -> new IllegalArgumentException("No verification record found for this meeting."));
        if (verification.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new IllegalArgumentException("Meeting verification status must be PENDING.");
        }
        return verification;
    }

    private ClientMeetingVerification requirePendingClientVerification(ClientMeeting meeting) {
        ClientMeetingVerification verification = clientMeetingVerificationRepository
                .findByClientMeetingIdAndIsCurrentTrue(meeting.getId())
                .orElseThrow(() -> new BadRequestException("No active verification found for meeting: " + meeting.getMeetingCode()));
        if (verification.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new BadRequestException("Meeting verification is not in PENDING state. Current status: " + verification.getVerificationStatus());
        }
        return verification;
    }

    private MeetingVerificationRequest toLeadVerifyRequest(LeadMeetingVerificationDraftRequest src) {
        return MeetingVerificationRequest.builder()
                .remarks(src.getRemarks())
                .aloneWith(src.getAloneWith())
                .personName(src.getPersonName())
                .position(src.getPosition())
                .clientAge(src.getClientAge())
                .maritalStatus(src.getMaritalStatus())
                .profession(src.getProfession())
                .email(src.getEmail())
                .companyName(src.getCompanyName())
                .anyChildren(src.getAnyChildren())
                .numberOfChildren(src.getNumberOfChildren())
                .previousInvestment(src.getPreviousInvestment())
                .meetingDate(src.getMeetingDate())
                .meetingTiming(src.getMeetingTiming())
                .ageGroup(src.getAgeGroup())
                .existingSip(src.getExistingSip())
                .professionDetail(src.getProfessionDetail())
                .bestTimeForMeeting(src.getBestTimeForMeeting())
                .meetingWith(src.getMeetingWith())
                .build();
    }

    private ClientMeetingVerificationRequest toClientVerifyRequest(ClientMeetingVerificationDraftRequest src) {
        return ClientMeetingVerificationRequest.builder()
                .newMeetingDate(src.getNewMeetingDate())
                .meetingTime(src.getMeetingTime())
                .blueantAppUsed(src.getBlueantAppUsed())
                .aloneWith(src.getAloneWith())
                .personName(src.getPersonName())
                .position(src.getPosition())
                .businessGenerated(src.getBusinessGenerated())
                .investmentType(src.getInvestmentType())
                .businessTypes(copyStringList(src.getBusinessTypes()))
                .businessItems(copyBusinessItems(src.getBusinessItems()))
                .investmentAmount(src.getInvestmentAmount())
                .remarks(src.getRemarks())
                .nextFollowupDate(src.getNextFollowupDate())
                .meetingDate(src.getMeetingDate())
                .build();
    }

    private LeadMeetingVerificationDraftRequest deserializeLeadDraft(PcVerificationDraft draft) {
        LeadMeetingVerificationDraftRequest dto = readJson(draft.getPayloadJson(), LeadMeetingVerificationDraftRequest.class, true);
        dto.setRejectionReason(draft.getRejectionReason());
        return dto;
    }

    private MeetingVerificationRequest deserializeLeadVerifyRequest(PcVerificationDraft draft) {
        return readJson(draft.getPayloadJson(), MeetingVerificationRequest.class, true);
    }

    private ClientMeetingVerificationDraftRequest deserializeClientDraft(PcVerificationDraft draft) {
        ClientMeetingVerificationDraftRequest dto = readJson(draft.getPayloadJson(), ClientMeetingVerificationDraftRequest.class, false);
        dto.setRejectionReason(draft.getRejectionReason());
        return dto;
    }

    private ClientMeetingVerificationRequest deserializeClientVerifyRequest(PcVerificationDraft draft) {
        return readJson(draft.getPayloadJson(), ClientMeetingVerificationRequest.class, false);
    }

    private <T> T readJson(String json, Class<T> clazz, boolean useIllegalArgument) {
        if (!StringUtils.hasText(json)) {
            return newInstance(clazz);
        }
        try {
            return objectMapper.readValue(json, clazz);
        } catch (JsonProcessingException e) {
            throwValidationError(useIllegalArgument, "Corrupted verification draft payload.");
            return null;
        }
    }

    private String writeJson(Object obj, boolean useIllegalArgument) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throwValidationError(useIllegalArgument, "Failed to serialize verification draft payload.");
            return null;
        }
    }

    private PcVerificationDraftResponse<MeetingVerificationRequest> toLeadDraftResponse(
            PcVerificationDraft draft,
            String meetingCode,
            VerificationStatus status,
            boolean hasDraft) {
        return PcVerificationDraftResponse.<MeetingVerificationRequest>builder()
                .workflowType(PcVerificationWorkflowType.LEAD_MEETING)
                .meetingCode(meetingCode)
                .verificationAttemptNumber(null)
                .verificationStatus(status)
                .hasDraft(hasDraft)
                .draftState(draft.getDraftState())
                .savedBy(draft.getSavedBy())
                .savedAt(draft.getSavedAt())
                .rejectionReason(draft.getRejectionReason())
                .draftData(deserializeLeadVerifyRequest(draft))
                .build();
    }

    private PcVerificationDraftResponse<MeetingVerificationRequest> emptyLeadDraftResponse(
            String meetingCode,
            VerificationStatus status) {
        return PcVerificationDraftResponse.<MeetingVerificationRequest>builder()
                .workflowType(PcVerificationWorkflowType.LEAD_MEETING)
                .meetingCode(meetingCode)
                .verificationAttemptNumber(null)
                .verificationStatus(status)
                .hasDraft(false)
                .draftState(null)
                .draftData(null)
                .build();
    }

    private PcVerificationDraftResponse<ClientMeetingVerificationRequest> toClientDraftResponse(
            PcVerificationDraft draft,
            String meetingCode,
            Integer attemptNumber,
            VerificationStatus status,
            boolean hasDraft) {
        return PcVerificationDraftResponse.<ClientMeetingVerificationRequest>builder()
                .workflowType(PcVerificationWorkflowType.CLIENT_MEETING)
                .meetingCode(meetingCode)
                .verificationAttemptNumber(attemptNumber)
                .verificationStatus(status)
                .hasDraft(hasDraft)
                .draftState(draft.getDraftState())
                .savedBy(draft.getSavedBy())
                .savedAt(draft.getSavedAt())
                .rejectionReason(draft.getRejectionReason())
                .draftData(deserializeClientVerifyRequest(draft))
                .build();
    }

    private PcVerificationDraftResponse<ClientMeetingVerificationRequest> emptyClientDraftResponse(
            String meetingCode,
            Integer attemptNumber,
            VerificationStatus status) {
        return PcVerificationDraftResponse.<ClientMeetingVerificationRequest>builder()
                .workflowType(PcVerificationWorkflowType.CLIENT_MEETING)
                .meetingCode(meetingCode)
                .verificationAttemptNumber(attemptNumber)
                .verificationStatus(status)
                .hasDraft(false)
                .draftState(null)
                .draftData(null)
                .build();
    }

    private User resolveUserOrNull(String identifier) {
        if (!StringUtils.hasText(identifier) || "system".equalsIgnoreCase(identifier)) {
            return null;
        }
        return userRepository.findByEmployeeCodeIgnoreCaseAndDeletedFalse(identifier.trim())
                .orElseGet(() -> userRepository.findByEmailIgnoreCaseAndDeletedFalse(identifier.trim()).orElse(null));
    }

    private boolean isAdminUser(User user) {
        if (user == null || user.getRole() == null || user.getRole().getCode() == null) {
            return false;
        }
        String code = user.getRole().getCode().trim().toUpperCase(Locale.ROOT);
        return code.equals(BootstrapConstants.ROLE_ADMIN)
                || code.equals("ROLE_" + BootstrapConstants.ROLE_ADMIN)
                || code.equals(BootstrapConstants.ROLE_SUPER_ADMIN)
                || code.equals("ROLE_" + BootstrapConstants.ROLE_SUPER_ADMIN);
    }

    private boolean isPcUser(User user) {
        if (user == null) {
            return false;
        }
        String roleCode = user.getRole() != null && user.getRole().getCode() != null
                ? user.getRole().getCode().trim().toUpperCase(Locale.ROOT)
                : null;
        String desigCode = user.getDesignation() != null && user.getDesignation().getCode() != null
                ? user.getDesignation().getCode().trim().toUpperCase(Locale.ROOT)
                : null;
        if (roleCode != null && (roleCode.equals(BootstrapConstants.ROLE_SALES_COORDINATOR)
                || roleCode.equals("ROLE_" + BootstrapConstants.ROLE_SALES_COORDINATOR))) {
            return false;
        }
        if (desigCode != null && desigCode.equals(BootstrapConstants.DESIG_SC)) {
            return false;
        }
        boolean matchesRole = roleCode != null && (roleCode.equals(BootstrapConstants.ROLE_PC_COORDINATOR)
                || roleCode.equals("ROLE_" + BootstrapConstants.ROLE_PC_COORDINATOR));
        boolean matchesDesig = desigCode != null && desigCode.equals(BootstrapConstants.DESIG_PC);
        return matchesRole || matchesDesig;
    }

    private List<String> copyStringList(List<String> source) {
        return source == null ? null : new ArrayList<>(source);
    }

    private List<ClientBusinessItemDto> copyBusinessItems(List<ClientBusinessItemDto> source) {
        if (source == null) {
            return null;
        }
        List<ClientBusinessItemDto> copy = new ArrayList<>(source.size());
        for (ClientBusinessItemDto item : source) {
            if (item == null) {
                copy.add(null);
            } else {
                copy.add(ClientBusinessItemDto.builder()
                        .businessType(item.getBusinessType())
                        .displayName(item.getDisplayName())
                        .amount(item.getAmount())
                        .build());
            }
        }
        return copy;
    }

    private String resolveActor(String currentUserIdentifier) {
        return StringUtils.hasText(currentUserIdentifier) ? currentUserIdentifier.trim() : "system";
    }

    private String trimToNull(String val) {
        if (val == null) return null;
        String trimmed = val.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String leadLockKey(Long meetingId) {
        return PcVerificationWorkflowType.LEAD_MEETING.name() + ":" + meetingId;
    }

    private String clientLockKey(Long clientMeetingId) {
        return PcVerificationWorkflowType.CLIENT_MEETING.name() + ":" + clientMeetingId;
    }

    private void throwValidationError(boolean useIllegalArgument, String message) {
        if (useIllegalArgument) {
            throw new IllegalArgumentException(message);
        }
        throw new BadRequestException(message);
    }

    private record ParsedPayload<T>(T dto, Set<String> presentFields) {
    }
}
