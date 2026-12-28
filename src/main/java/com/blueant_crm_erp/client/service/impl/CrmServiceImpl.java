package com.blueant_crm_erp.client.service.impl;

import com.blueant_crm_erp.client.dto.request.CrmClientAssignRequest;
import com.blueant_crm_erp.client.dto.request.CrmOnboardingRequest;
import com.blueant_crm_erp.client.dto.request.CrmVerificationRequest;
import com.blueant_crm_erp.client.dto.request.RecordClientFollowUpRequest;
import com.blueant_crm_erp.client.dto.response.*;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientAssignmentHistory;
import com.blueant_crm_erp.client.entity.ClientFollowUp;
import com.blueant_crm_erp.client.entity.CrmOnboarding;
import com.blueant_crm_erp.client.entity.CrmVerification;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.enums.CrmOnboardingStatus;
import com.blueant_crm_erp.client.mapper.ClientMapper;
import com.blueant_crm_erp.client.repository.ClientAssignmentHistoryRepository;
import com.blueant_crm_erp.client.repository.ClientFollowUpRepository;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.client.repository.CrmOnboardingRepository;
import com.blueant_crm_erp.client.repository.CrmVerificationRepository;
import com.blueant_crm_erp.client.service.CrmService;
import com.blueant_crm_erp.util.date.DateTimeUtil;
import com.blueant_crm_erp.exception.client.ClientAlreadyExistsException;
import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.exception.common.ResourceNotFoundException;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.lead.repository.LeadRepository;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.MeetingLeadStatus;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.repository.MeetingVerificationRepository;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class CrmServiceImpl implements CrmService {

    private static final Pattern PAN_PATTERN = Pattern.compile("^[A-Z]{5}[0-9]{4}[A-Z]{1}$");

    private final LeadRepository leadRepository;
    private final MeetingRepository meetingRepository;
    private final MeetingVerificationRepository meetingVerificationRepository;
    private final CrmVerificationRepository crmVerificationRepository;
    private final CrmOnboardingRepository crmOnboardingRepository;
    private final ClientRepository clientRepository;
    private final ClientAssignmentHistoryRepository clientAssignmentHistoryRepository;
    private final ClientFollowUpRepository clientFollowUpRepository;
    private final UserRepository userRepository;
    private final ClientMapper clientMapper;
    private final com.blueant_crm_erp.lead.service.LeadConversionHelper leadConversionHelper;
    private final Clock applicationClock;

    @Override
    @Transactional(readOnly = true)
    public List<CrmLeadQueueResponse> getCrmQueue(String currentUserEmail) {
        log.info("Fetching CRM queue for user: {}", currentUserEmail);

        // Fetch leads that are potential conversion candidates
        List<Lead> candidateLeads = new ArrayList<>(leadRepository.findAllByLeadStatus(LeadStatus.CONVERTED));

        List<CrmLeadQueueResponse> queue = new ArrayList<>();

        for (Lead lead : candidateLeads) {
            // Check if already CRM-verified
            boolean alreadyVerified = crmVerificationRepository.existsByLeadIdAndVerificationStatus(
                    lead.getId(), VerificationStatus.VERIFIED);
            if (alreadyVerified) {
                continue;
            }

            // CRITICAL BUSINESS RULE: CRM must ONLY receive the lead AFTER PC Meeting Verification
            Optional<MeetingVerification> pcVerificationOpt = meetingVerificationRepository
                    .findTopByMeetingLeadIdAndVerificationStatusOrderByMeetingMeetingNumberDesc(
                            lead.getId(), VerificationStatus.VERIFIED);

            if (pcVerificationOpt.isEmpty()) {
                // Not verified by PC yet -> strictly excluded from CRM
                continue;
            }

            MeetingVerification pcVerification = pcVerificationOpt.get();
            Meeting meeting = pcVerification.getMeeting();

            // Verify that the meeting outcome was CONVERTED_CLIENT
            if (meeting.getLeadStatus() != MeetingLeadStatus.CONVERTED_CLIENT) {
                continue;
            }

            User salesPerson = lead.getAssignedSalesPerson();
            if (salesPerson == null && meeting.getAssignedEmployee() != null) {
                salesPerson = meeting.getAssignedEmployee();
            }

            // Check onboarding status if exists
            Optional<CrmOnboarding> onboardingOpt = crmOnboardingRepository.findByLeadId(lead.getId());
            String onboardingStatus = onboardingOpt.map(o -> o.getOnboardingStatus().name()).orElse("NOT_STARTED");

            CrmLeadQueueResponse response = CrmLeadQueueResponse.builder()
                    .leadId(lead.getId())
                    .leadCode(lead.getLeadCode())
                    .uniqueLeadId(lead.getUniqueLeadId())
                    .clientName(lead.getClientName())
                    .mobileNumber(lead.getMobileNumber())
                    .email(lead.getEmail())
                    .location(lead.getLocation())
                    .salesPersonId(salesPerson != null ? salesPerson.getId() : null)
                    .salesPersonCode(salesPerson != null ? salesPerson.getEmployeeCode() : null)
                    .salesPersonName(salesPerson != null ? salesPerson.getFullName() : null)
                    .verifiedMeetingCode(meeting.getMeetingCode())
                    .pcVerifiedAt(pcVerification.getVerifiedAt())
                    .pcVerifiedBy(pcVerification.getVerifiedBy())
                    .leadStatus(lead.getLeadStatus() != null ? lead.getLeadStatus().name() : null)
                    .leadStage(lead.getLeadStage() != null ? lead.getLeadStage().name() : null)
                    .crmOnboardingStatus(onboardingStatus)
                    .crmVerificationStatus(VerificationStatus.PENDING.name())
                    .build();

            queue.add(response);
        }

        return queue;
    }

    @Override
    @Transactional(readOnly = true)
    public CrmOnboardingResponse getOnboarding(String leadCode, String currentUserEmail) {
        log.info("Fetching CRM onboarding for lead: {}, by: {}", leadCode, currentUserEmail);

        Lead lead = findLeadByCodeOrThrow(leadCode);
        validateLeadEligibleForCrm(lead);

        Optional<CrmOnboarding> onboardingOpt = crmOnboardingRepository.findByLeadId(lead.getId());
        if (onboardingOpt.isPresent()) {
            return mapToOnboardingResponse(onboardingOpt.get());
        }

        // Pre-fill with lead information and original sales person context
        User originalSalesPerson = resolveOriginalSalesPerson(lead);

        return CrmOnboardingResponse.builder()
                .leadId(lead.getId())
                .leadCode(lead.getLeadCode())
                .onboardingStatus("NOT_STARTED")
                .createdBySalesPersonId(originalSalesPerson != null ? originalSalesPerson.getId() : null)
                .createdBySalesPersonCode(originalSalesPerson != null ? originalSalesPerson.getEmployeeCode() : null)
                .createdBySalesPersonName(originalSalesPerson != null ? originalSalesPerson.getFullName() : null)
                .investorName(lead.getClientName())
                .contactDetail(lead.getMobileNumber())
                .mailId(lead.getEmail())
                .location(lead.getLocation())
                .source(lead.getLeadSource() != null ? lead.getLeadSource().name() : null)
                .sourceDescription(lead.getClinicAddress())
                .paymentDone(Boolean.FALSE)
                .isBlueantInvestor(Boolean.FALSE)
                .allDocumentsCompleted(Boolean.FALSE)
                .build();
    }

    @Override
    public CrmOnboardingResponse saveOrSubmitOnboarding(String leadCode, CrmOnboardingRequest request, String currentUserEmail) {
        log.info("Saving/Submitting CRM onboarding for lead: {}, by: {}", leadCode, currentUserEmail);

        Lead lead = findLeadByCodeOrThrow(leadCode);
        validateLeadEligibleForCrm(lead);

        // Resolve or preserve original Sales Person (Question 5: Created By)
        CrmOnboarding onboarding = crmOnboardingRepository.findByLeadId(lead.getId())
                .orElseGet(() -> {
                    User originalSp = resolveOriginalSalesPerson(lead);
                    if (originalSp == null && request.getCreatedBySalesPersonCode() != null) {
                        originalSp = userRepository.findByEmployeeCodeIgnoreCase(request.getCreatedBySalesPersonCode()).orElse(null);
                    }
                    if (originalSp == null) {
                        originalSp = userRepository.findByEmailIgnoreCaseAndDeletedFalse(currentUserEmail).orElse(null);
                    }
                    if (originalSp == null) {
                        throw new IllegalStateException("Original Sales Person cannot be determined for lead: " + leadCode);
                    }
                    return CrmOnboarding.builder()
                            .lead(lead)
                            .createdBySalesPerson(originalSp)
                            .build();
                });

        // Question 28: Payment Done Decision Point
        boolean isPaymentDone = Boolean.TRUE.equals(request.getPaymentDone());
        if (isPaymentDone) {
            onboarding.setOnboardingStatus(CrmOnboardingStatus.PAYMENT_DONE);
        } else {
            // IF Payment Done = NO -> record remains in DRAFT state
            onboarding.setOnboardingStatus(CrmOnboardingStatus.DRAFT);
        }

        // Map Questions 1 to 28
        onboarding.setInvestorName(request.getInvestorName() != null && !request.getInvestorName().isBlank()
                ? request.getInvestorName().trim() : lead.getClientName());
        onboarding.setIsBlueantInvestor(Boolean.TRUE.equals(request.getIsBlueantInvestor()));
        onboarding.setFamilyHead(request.getFamilyHead());
        onboarding.setOccupation(request.getOccupation());
        // Question 5 is mapped by createdBySalesPerson (never overwritten)
        onboarding.setPanNumber(request.getPanNumber() != null ? request.getPanNumber().trim() : null);
        onboarding.setContactDetail(request.getContactDetail() != null ? request.getContactDetail().trim() : lead.getMobileNumber());
        onboarding.setMailId(request.getMailId() != null ? request.getMailId().trim() : lead.getEmail());
        onboarding.setCorrespondenceAddress(request.getCorrespondenceAddress());
        onboarding.setOfficeAddress(request.getOfficeAddress());
        onboarding.setPlaceOfBirth(request.getPlaceOfBirth());
        onboarding.setFamilyDetails(request.getFamilyDetails());
        onboarding.setLocation(request.getLocation() != null ? request.getLocation() : lead.getLocation());
        onboarding.setSource(request.getSource() != null ? request.getSource()
                : (lead.getLeadSource() != null ? lead.getLeadSource().name() : null));
        onboarding.setSourceDescription(request.getSourceDescription());
        onboarding.setApplicationReceivedDate(request.getApplicationReceivedDate() != null
                ? request.getApplicationReceivedDate() : LocalDate.now());
        onboarding.setNomineeDetails(request.getNomineeDetails());
        onboarding.setNomineePanOrAadhaar(request.getNomineePanOrAadhaar());
        onboarding.setMotherName(request.getMotherName());
        onboarding.setApplicationMode(request.getApplicationMode());
        onboarding.setFirstInvestmentAmount(request.getFirstInvestmentAmount());
        onboarding.setExpectedMaxSIP(request.getExpectedMaxSIP());
        onboarding.setInvestmentType(request.getInvestmentType());
        onboarding.setAllDocumentsCompleted(Boolean.TRUE.equals(request.getAllDocumentsCompleted()));
        onboarding.setInvestwellUserId(request.getInvestwellUserId());
        onboarding.setHelpdeskQueryNo(request.getHelpdeskQueryNo());
        onboarding.setClientReportedDate(request.getClientReportedDate() != null
                ? request.getClientReportedDate() : LocalDate.now());
        onboarding.setPaymentDone(isPaymentDone);

        onboarding.setRemarks(request.getRemarks());
        onboarding.setSubmittedAt(LocalDateTime.now());
        onboarding.setSubmittedBy(currentUserEmail);

        CrmOnboarding saved = crmOnboardingRepository.save(onboarding);
        log.info("CRM Onboarding saved for lead: {}. PaymentDone: {}, Status: {}",
                lead.getLeadCode(), isPaymentDone, saved.getOnboardingStatus());

        return mapToOnboardingResponse(saved);
    }

    @Override
    public CrmVerificationResponse verifyCrm(String leadCode, CrmVerificationRequest request, String currentUserEmail) {
        log.info("Processing CRM verification for lead: {}, by: {}", leadCode, currentUserEmail);

        Lead lead = findLeadByCodeOrThrow(leadCode);
        validateLeadEligibleForCrm(lead);

        // Enforce Question 28 Payment Done Decision Point:
        // Only after Payment Done = YES can proceed to CRM Verification -> CLIENT.
        // If Payment Done = NO, the record must remain in DRAFT state.
        Optional<CrmOnboarding> onboardingOpt = crmOnboardingRepository.findByLeadId(lead.getId());
        CrmOnboarding onboarding;

        if (onboardingOpt.isPresent()) {
            onboarding = onboardingOpt.get();
            if (!Boolean.TRUE.equals(onboarding.getPaymentDone())) {
                throw new IllegalStateException(
                        "Cannot verify client: Payment is not done. Onboarding record is in DRAFT state.");
            }
        } else {
            // Backward compatibility for direct verification calls without separate onboarding step
            User originalSp = resolveOriginalSalesPerson(lead);
            if (originalSp == null) {
                originalSp = userRepository.findByEmailIgnoreCaseAndDeletedFalse(currentUserEmail).orElse(null);
            }
            onboarding = CrmOnboarding.builder()
                    .lead(lead)
                    .createdBySalesPerson(originalSp)
                    .investorName(lead.getClientName())
                    .contactDetail(lead.getMobileNumber())
                    .mailId(lead.getEmail())
                    .location(lead.getLocation())
                    .source(lead.getLeadSource() != null ? lead.getLeadSource().name() : null)
                    .paymentDone(Boolean.TRUE)
                    .onboardingStatus(CrmOnboardingStatus.PAYMENT_DONE)
                    .submittedAt(LocalDateTime.now())
                    .submittedBy(currentUserEmail)
                    .build();
            onboarding = crmOnboardingRepository.save(onboarding);
        }

        // Load existing Client (if any) before mutating verification status or assigning RM/SC.
        // Identity resolution order: request -> onboarding -> existing Client.
        Client client = clientRepository.findByLeadId(lead.getId())
                .orElseGet(() -> Client.builder()
                        .lead(lead)
                        .clientCode("CLN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                        .build());

        String effectivePan = resolveAndValidatePanForInitialAssignment(
                request.getPanNumber(),
                firstNonBlank(onboarding.getPanNumber(), client.getPanNumber()));
        String effectiveInvestwellId = resolveAndValidateInvestwellIdForInitialAssignment(
                request.getInvestwellId(),
                firstNonBlank(onboarding.getInvestwellUserId(), client.getInvestwellId()));

        ensureIdentityUniqueForClient(client, effectivePan, effectiveInvestwellId);

        // Populate CRM Verification Entity (only after mandatory identity validation passes)
        CrmVerification crmVerification = crmVerificationRepository.findByLeadId(lead.getId())
                .orElseGet(() -> CrmVerification.builder().lead(lead).build());

        crmVerification.setCrmOnboarding(onboarding);
        crmVerification.setVerificationStatus(VerificationStatus.VERIFIED);
        crmVerification.setKycVerified(Boolean.TRUE.equals(request.getKycVerified()));
        crmVerification.setBankDetailsVerified(Boolean.TRUE.equals(request.getBankDetailsVerified()));
        crmVerification.setDocumentsVerified(Boolean.TRUE.equals(request.getDocumentsVerified()));
        crmVerification.setClientContactConfirmed(Boolean.TRUE.equals(request.getClientContactConfirmed()));
        crmVerification.setPanNumber(effectivePan);
        crmVerification.setRemarks(request.getRemarks());
        crmVerification.setVerifiedBy(currentUserEmail);
        crmVerification.setVerifiedAt(LocalDateTime.now());
        crmVerification.setRejectionReason(null);

        // Resolve Original Sales Person (Created By)
        User originalSalesPerson = onboarding.getCreatedBySalesPerson();
        if (originalSalesPerson == null) {
            originalSalesPerson = resolveOriginalSalesPerson(lead);
        }

        // Schedule initial ~3-month follow-up
        LocalDate nextFollowupDate = LocalDate.now().plusMonths(3);

        client.setClientStatus(ClientStatus.ACTIVE);
        client.setClientName(onboarding.getInvestorName() != null ? onboarding.getInvestorName() : lead.getClientName());
        client.setMobileNumber(onboarding.getContactDetail() != null ? onboarding.getContactDetail() : lead.getMobileNumber());
        client.setEmail(onboarding.getMailId() != null ? onboarding.getMailId() : lead.getEmail());
        client.setPanNumber(effectivePan);
        client.setInvestwellId(effectiveInvestwellId);

        if (onboarding.getInvestmentType() != null) {
            client.setInvestmentType(onboarding.getInvestmentType());
        }

        // CRITICAL: Created By = Original Sales Person (NEVER overwritten)
        if (client.getCreatedBySalesPerson() == null) {
            client.setCreatedBySalesPerson(originalSalesPerson);
        }

        // Assigned To = Initial Sales Person
        User previousSalesPerson = client.getSalesPerson();
        boolean initialOwnerAssigned = false;
        if (previousSalesPerson == null && originalSalesPerson != null) {
            client.setSalesPerson(originalSalesPerson);
            initialOwnerAssigned = true;
        }

        if (client.getClientSince() == null) {
            client.setClientSince(LocalDate.now());
        }
        client.setNextFollowupDate(nextFollowupDate); // Initial ~3-Month Follow-Up schedule

        Client savedClient = clientRepository.saveAndFlush(client);
        if (initialOwnerAssigned) {
            recordAssignmentHistory(
                    savedClient,
                    null,
                    originalSalesPerson,
                    currentUserEmail,
                    "CRM_VERIFICATION_INITIAL_ASSIGNMENT"
            );
        }
        crmVerification.setClient(savedClient);
        CrmVerification savedCrmVerif = crmVerificationRepository.save(crmVerification);

        // Update Onboarding status to VERIFIED
        onboarding.setOnboardingStatus(CrmOnboardingStatus.VERIFIED);
        crmOnboardingRepository.save(onboarding);

        // Update Lead stage to CLIENT_ONBOARDED and ensure CONVERTED status without overwriting conversion attribution
        Lead lockedLead = leadRepository.findByIdWithLock(lead.getId()).orElse(lead);
        leadConversionHelper.markConvertedIfFirstTransition(lockedLead, LeadStage.CLIENT_ONBOARDED, null);
        leadRepository.save(lockedLead);

        log.info("CRM verification completed for lead: {}. Client created: {}, CreatedBy: {}, AssignedTo: {}, next follow-up: {}",
                lead.getLeadCode(), savedClient.getClientCode(),
                savedClient.getCreatedBySalesPerson() != null ? savedClient.getCreatedBySalesPerson().getEmployeeCode() : "null",
                savedClient.getSalesPerson() != null ? savedClient.getSalesPerson().getEmployeeCode() : "null",
                nextFollowupDate);

        return CrmVerificationResponse.builder()
                .id(savedCrmVerif.getId())
                .leadId(lead.getId())
                .leadCode(lead.getLeadCode())
                .clientId(savedClient.getId())
                .clientCode(savedClient.getClientCode())
                .clientName(savedClient.getClientName())
                .verificationStatus(savedCrmVerif.getVerificationStatus().name())
                .kycVerified(savedCrmVerif.getKycVerified())
                .bankDetailsVerified(savedCrmVerif.getBankDetailsVerified())
                .documentsVerified(savedCrmVerif.getDocumentsVerified())
                .clientContactConfirmed(savedCrmVerif.getClientContactConfirmed())
                .panNumber(savedCrmVerif.getPanNumber())
                .remarks(savedCrmVerif.getRemarks())
                .verifiedBy(savedCrmVerif.getVerifiedBy())
                .verifiedAt(savedCrmVerif.getVerifiedAt())
                .salesPersonCode(savedClient.getSalesPerson() != null ? savedClient.getSalesPerson().getEmployeeCode() : null)
                .salesPersonName(savedClient.getSalesPerson() != null ? savedClient.getSalesPerson().getFullName() : null)
                .createdBySalesPersonCode(savedClient.getCreatedBySalesPerson() != null ? savedClient.getCreatedBySalesPerson().getEmployeeCode() : null)
                .createdBySalesPersonName(savedClient.getCreatedBySalesPerson() != null ? savedClient.getCreatedBySalesPerson().getFullName() : null)
                .nextFollowupDate(savedClient.getNextFollowupDate())
                .build();
    }

    @Override
    public ClientResponse assignClient(String clientCode, CrmClientAssignRequest request, String currentUserEmail) {
        log.info("Assigning client: {} by CRM user: {}", clientCode, currentUserEmail);

        Client client = findClientByCodeOrThrow(clientCode);

        // Resolve target Sales Person
        User targetSalesPerson = null;
        if (request.getSalesPersonId() != null) {
            targetSalesPerson = userRepository.findById(request.getSalesPersonId())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + request.getSalesPersonId()));
        } else if (request.getSalesPersonCode() != null && !request.getSalesPersonCode().isBlank()) {
            targetSalesPerson = userRepository.findByEmployeeCodeIgnoreCase(request.getSalesPersonCode().trim())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with employee code: " + request.getSalesPersonCode()));
        } else if (request.getSalesPersonIdentifier() != null && !request.getSalesPersonIdentifier().isBlank()) {
            String identifier = request.getSalesPersonIdentifier().trim();
            targetSalesPerson = userRepository.findByEmployeeCodeIgnoreCaseOrEmailIgnoreCaseOrMobileNumberAndDeletedFalse(
                    identifier, identifier, identifier)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with identifier: " + identifier));
        }

        if (targetSalesPerson == null) {
            throw new IllegalArgumentException("Target Sales Person must be specified for assignment.");
        }

        // Initial assignment (unassigned Client): enforce mandatory, normalized, unique PAN & Investwell ID.
        // Ordinary reassignment (already assigned Client) must NOT require re-entering identity fields
        // and must preserve existing id, client_code, pan_number, and investwell_id unchanged.
        boolean isInitialAssignment = (client.getSalesPerson() == null);
        if (isInitialAssignment) {
            String effectivePan = resolveAndValidatePanForInitialAssignment(request.getPanNumber(), client.getPanNumber());
            String effectiveInvestwellId = resolveAndValidateInvestwellIdForInitialAssignment(request.getInvestwellId(), client.getInvestwellId());

            ensureIdentityUniqueForClient(client, effectivePan, effectiveInvestwellId);

            client.setPanNumber(effectivePan);
            client.setInvestwellId(effectiveInvestwellId);
        }

        // CRITICAL BUSINESS RULE:
        // Update Assigned To, but NEVER overwrite Created By (Original Sales Person).
        User previousSalesPerson = client.getSalesPerson();
        boolean ownershipChanged = (previousSalesPerson == null && targetSalesPerson != null)
                || (previousSalesPerson != null && !Objects.equals(previousSalesPerson.getId(), targetSalesPerson.getId()));

        if (ownershipChanged && previousSalesPerson != null) {
            client.setPreviousSalesPerson(previousSalesPerson);
        }
        client.setSalesPerson(targetSalesPerson);
        Client saved = isInitialAssignment ? clientRepository.saveAndFlush(client) : clientRepository.save(client);

        if (ownershipChanged) {
            recordAssignmentHistory(
                    saved,
                    previousSalesPerson,
                    targetSalesPerson,
                    currentUserEmail,
                    isInitialAssignment ? "CRM_INITIAL_ASSIGNMENT" : "CRM_REASSIGNMENT"
            );
        }

        log.info("Client {} reassigned to: {}. Original CreatedBy: {} remains intact.",
                client.getClientCode(),
                targetSalesPerson.getEmployeeCode(),
                saved.getCreatedBySalesPerson() != null ? saved.getCreatedBySalesPerson().getEmployeeCode() : "null");

        return clientMapper.toResponse(saved);
    }

    private void recordAssignmentHistory(
            Client client,
            User assignedFromUser,
            User assignedToUser,
            String actorIdentifier,
            String reason) {
        if (client == null || assignedToUser == null) {
            return;
        }
        User actor = resolveActorOrNull(actorIdentifier);
        LocalDateTime assignedAt = DateTimeUtil.now(applicationClock);
        LocalDate assignmentDate = DateTimeUtil.today(applicationClock);
        ClientAssignmentHistory history = ClientAssignmentHistory.builder()
                .client(client)
                .assignedFromUser(assignedFromUser)
                .assignedToUser(assignedToUser)
                .assignedByUser(actor != null ? actor : assignedToUser)
                .assignmentDate(assignmentDate)
                .assignedAt(assignedAt)
                .reason(reason)
                .build();
        clientAssignmentHistoryRepository.save(history);
    }

    private User resolveActorOrNull(String identifier) {
        if (identifier == null || identifier.isBlank() || "system".equalsIgnoreCase(identifier.trim())) {
            return null;
        }
        String clean = identifier.trim();
        return userRepository.findByEmailIgnoreCaseAndDeletedFalse(clean)
                .orElseGet(() -> userRepository.findByEmployeeCodeIgnoreCaseAndDeletedFalse(clean).orElse(null));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ClientFollowUpResponse> getClientFollowUps(String salesPersonIdentifier, String currentUserEmail) {
        String identifier = salesPersonIdentifier != null && !salesPersonIdentifier.isBlank()
                ? salesPersonIdentifier.trim()
                : currentUserEmail;

        log.info("Fetching client follow-ups for sales person identifier: {}", identifier);

        Optional<User> userOpt = userRepository.findByEmployeeCodeIgnoreCaseOrEmailIgnoreCaseOrMobileNumberAndDeletedFalse(
                identifier, identifier, identifier);

        List<Client> clients;
        if (userOpt.isPresent()) {
            Long userId = userOpt.get().getId();
            clients = clientRepository.findAll((root, query, cb) -> {
                var spPredicate = cb.equal(root.get("salesPerson").get("id"), userId);
                var leadJoin = root.join("lead", jakarta.persistence.criteria.JoinType.LEFT);
                var leadPredicate = cb.and(cb.isNotNull(root.get("lead")), cb.equal(leadJoin.get("assignedSalesPerson").get("id"), userId));
                return cb.or(spPredicate, leadPredicate);
            });
        } else {
            clients = clientRepository.findAll();
        }

        List<ClientFollowUpResponse> responses = new ArrayList<>();
        LocalDate today = LocalDate.now();

        for (Client client : clients) {
            User sp = client.getSalesPerson() != null ? client.getSalesPerson()
                    : (client.getLead() != null ? client.getLead().getAssignedSalesPerson() : null);

            User createdBy = client.getCreatedBySalesPerson() != null ? client.getCreatedBySalesPerson()
                    : (client.getLead() != null ? client.getLead().getAssignedSalesPerson() : null);

            Long daysUntil = null;
            if (client.getNextFollowupDate() != null) {
                daysUntil = ChronoUnit.DAYS.between(today, client.getNextFollowupDate());
            }

            responses.add(ClientFollowUpResponse.builder()
                    .clientId(client.getId())
                    .clientCode(client.getClientCode())
                    .clientName(client.getClientName())
                    .mobileNumber(client.getMobileNumber())
                    .email(client.getEmail())
                    .salesPersonId(sp != null ? sp.getId() : null)
                    .salesPersonCode(sp != null ? sp.getEmployeeCode() : null)
                    .salesPersonName(sp != null ? sp.getFullName() : null)
                    .createdBySalesPersonId(createdBy != null ? createdBy.getId() : null)
                    .createdBySalesPersonCode(createdBy != null ? createdBy.getEmployeeCode() : null)
                    .createdBySalesPersonName(createdBy != null ? createdBy.getFullName() : null)
                    .clientSince(client.getClientSince())
                    .nextFollowupDate(client.getNextFollowupDate())
                    .daysUntilFollowUp(daysUntil)
                    .build());
        }

        return responses;
    }

    @Override
    public ClientFollowUpRecordResponse recordClientFollowUp(String clientCode, RecordClientFollowUpRequest request, String currentUserEmail) {
        log.info("Recording client follow-up for client: {}, by: {}", clientCode, currentUserEmail);

        Client client = findClientByCodeOrThrow(clientCode);

        // Sales Person handling the follow-up
        User salesPerson = client.getSalesPerson();
        if (salesPerson == null) {
            salesPerson = userRepository.findByEmailIgnoreCaseAndDeletedFalse(currentUserEmail)
                    .orElse(client.getCreatedBySalesPerson());
        }

        LocalDate followupDate = request.getFollowupDate() != null ? request.getFollowupDate() : LocalDate.now();

        // CLIENT FOLLOW-UP RULE: Recurring ~3 months
        LocalDate nextFollowupDate = request.getNextFollowupDate() != null
                ? request.getNextFollowupDate()
                : followupDate.plusMonths(3);

        ClientFollowUp followUp = ClientFollowUp.builder()
                .client(client)
                .salesPerson(salesPerson)
                .followupDate(followupDate)
                .remarks(request.getRemarks())
                .nextFollowupDate(nextFollowupDate)
                .build();

        ClientFollowUp savedFollowUp = clientFollowUpRepository.save(followUp);

        // Advance client's next follow-up schedule
        client.setNextFollowupDate(nextFollowupDate);
        clientRepository.save(client);

        log.info("Client follow-up recorded for client {}. Next follow-up scheduled for: {}",
                client.getClientCode(), nextFollowupDate);

        return ClientFollowUpRecordResponse.builder()
                .id(savedFollowUp.getId())
                .clientId(client.getId())
                .clientCode(client.getClientCode())
                .clientName(client.getClientName())
                .salesPersonId(salesPerson != null ? salesPerson.getId() : null)
                .salesPersonCode(salesPerson != null ? salesPerson.getEmployeeCode() : null)
                .salesPersonName(salesPerson != null ? salesPerson.getFullName() : null)
                .followupDate(savedFollowUp.getFollowupDate())
                .remarks(savedFollowUp.getRemarks())
                .nextFollowupDate(savedFollowUp.getNextFollowupDate())
                .createdAt(savedFollowUp.getCreatedAt())
                .createdBy(savedFollowUp.getCreatedBy())
                .build();
    }

    // =========================================================================
    // Helper Methods
    // =========================================================================

    private void ensureIdentityUniqueForClient(Client client, String effectivePan, String effectiveInvestwellId) {
        Long currentId = client.getId();
        boolean panTaken = currentId != null
                ? clientRepository.existsByPanNumberIgnoreCaseAndIdNot(effectivePan, currentId)
                : clientRepository.existsByPanNumberIgnoreCase(effectivePan);
        if (panTaken) {
            throw new ClientAlreadyExistsException("Client already exists with PAN number: " + maskPan(effectivePan));
        }

        boolean investwellTaken = currentId != null
                ? clientRepository.existsByInvestwellIdIgnoreCaseAndIdNot(effectiveInvestwellId, currentId)
                : clientRepository.existsByInvestwellIdIgnoreCase(effectiveInvestwellId);
        if (investwellTaken) {
            throw new ClientAlreadyExistsException("Client already exists with Investwell ID.");
        }
    }

    private String firstNonBlank(String primary, String secondary) {
        if (primary != null && !primary.isBlank()) {
            return primary;
        }
        return secondary;
    }

    private String resolveAndValidatePanForInitialAssignment(String requestPan, String existingPan) {
        String raw;
        if (requestPan != null) {
            if (requestPan.isBlank()) {
                throw new BadRequestException("PAN number cannot be blank.");
            }
            raw = requestPan;
        } else if (existingPan != null && !existingPan.isBlank()) {
            raw = existingPan;
        } else {
            throw new BadRequestException("PAN number is required for initial client assignment.");
        }

        String normalized = raw.trim().toUpperCase(Locale.ENGLISH);
        if (!PAN_PATTERN.matcher(normalized).matches()) {
            throw new BadRequestException("Invalid PAN format. Expected format: ABCDE1234F.");
        }
        return normalized;
    }

    private String resolveAndValidateInvestwellIdForInitialAssignment(String requestInvestwellId, String existingInvestwellId) {
        String raw;
        if (requestInvestwellId != null) {
            if (requestInvestwellId.isBlank()) {
                throw new BadRequestException("Investwell ID cannot be blank.");
            }
            raw = requestInvestwellId;
        } else if (existingInvestwellId != null && !existingInvestwellId.isBlank()) {
            raw = existingInvestwellId;
        } else {
            throw new BadRequestException("Investwell ID is required for initial client assignment.");
        }

        return raw.trim().toUpperCase(Locale.ENGLISH);
    }

    private String maskPan(String pan) {
        if (pan == null || pan.length() <= 4) {
            return "****";
        }
        return pan.substring(0, 2) + "*".repeat(pan.length() - 4) + pan.substring(pan.length() - 2);
    }

    private Lead findLeadByCodeOrThrow(String leadCode) {
        return leadRepository.findByLeadCode(leadCode)
                .or(() -> leadRepository.findByUniqueLeadId(leadCode))
                .orElseThrow(() -> new ResourceNotFoundException("Lead not found with code: " + leadCode));
    }

    private Client findClientByCodeOrThrow(String clientCode) {
        Optional<Client> clientOpt = clientRepository.findByClientCode(clientCode);
        if (clientOpt.isPresent()) {
            return clientOpt.get();
        }
        try {
            Long id = Long.parseLong(clientCode);
            return clientRepository.findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Client not found with code or ID: " + clientCode));
        } catch (NumberFormatException e) {
            throw new ResourceNotFoundException("Client not found with code: " + clientCode);
        }
    }

    private void validateLeadEligibleForCrm(Lead lead) {
        // 1. Enforce business rule: WIP MUST NOT go to CRM
        if (lead.getLeadStatus() == LeadStatus.WORK_IN_PROGRESS) {
            throw new IllegalStateException("Work In Progress leads cannot be processed by CRM.");
        }

        // 2. Enforce business rule: Lead must only reach CRM AFTER PC Meeting Verification
        Optional<MeetingVerification> pcVerificationOpt = meetingVerificationRepository
                .findTopByMeetingLeadIdAndVerificationStatusOrderByMeetingMeetingNumberDesc(
                        lead.getId(), VerificationStatus.VERIFIED);

        if (pcVerificationOpt.isEmpty()) {
            throw new IllegalStateException("Cannot process CRM onboarding: Lead has not been verified by Process Coordinator.");
        }

        MeetingVerification pcVerification = pcVerificationOpt.get();
        if (pcVerification.getMeeting().getLeadStatus() != MeetingLeadStatus.CONVERTED_CLIENT) {
            throw new IllegalStateException("Meeting verification outcome was not CONVERTED_CLIENT. Lead cannot enter CRM.");
        }
    }

    private User resolveOriginalSalesPerson(Lead lead) {
        if (lead.getAssignedSalesPerson() != null) {
            return lead.getAssignedSalesPerson();
        }
        Optional<MeetingVerification> pcVerificationOpt = meetingVerificationRepository
                .findTopByMeetingLeadIdAndVerificationStatusOrderByMeetingMeetingNumberDesc(
                        lead.getId(), VerificationStatus.VERIFIED);
        if (pcVerificationOpt.isPresent() && pcVerificationOpt.get().getMeeting().getAssignedEmployee() != null) {
            return pcVerificationOpt.get().getMeeting().getAssignedEmployee();
        }
        return null;
    }

    private CrmOnboardingResponse mapToOnboardingResponse(CrmOnboarding entity) {
        User sp = entity.getCreatedBySalesPerson();
        return CrmOnboardingResponse.builder()
                .id(entity.getId())
                .leadId(entity.getLead().getId())
                .leadCode(entity.getLead().getLeadCode())
                .onboardingStatus(entity.getOnboardingStatus() != null ? entity.getOnboardingStatus().name() : null)
                .createdBySalesPersonId(sp != null ? sp.getId() : null)
                .createdBySalesPersonCode(sp != null ? sp.getEmployeeCode() : null)
                .createdBySalesPersonName(sp != null ? sp.getFullName() : null)
                .investorName(entity.getInvestorName())
                .isBlueantInvestor(entity.getIsBlueantInvestor())
                .familyHead(entity.getFamilyHead())
                .occupation(entity.getOccupation())
                .panNumber(entity.getPanNumber())
                .contactDetail(entity.getContactDetail())
                .mailId(entity.getMailId())
                .correspondenceAddress(entity.getCorrespondenceAddress())
                .officeAddress(entity.getOfficeAddress())
                .placeOfBirth(entity.getPlaceOfBirth())
                .familyDetails(entity.getFamilyDetails())
                .location(entity.getLocation())
                .source(entity.getSource())
                .sourceDescription(entity.getSourceDescription())
                .applicationReceivedDate(entity.getApplicationReceivedDate())
                .nomineeDetails(entity.getNomineeDetails())
                .nomineePanOrAadhaar(entity.getNomineePanOrAadhaar())
                .motherName(entity.getMotherName())
                .applicationMode(entity.getApplicationMode())
                .firstInvestmentAmount(entity.getFirstInvestmentAmount())
                .expectedMaxSIP(entity.getExpectedMaxSIP())
                .investmentType(entity.getInvestmentType())
                .allDocumentsCompleted(entity.getAllDocumentsCompleted())
                .investwellUserId(entity.getInvestwellUserId())
                .helpdeskQueryNo(entity.getHelpdeskQueryNo())
                .clientReportedDate(entity.getClientReportedDate())
                .paymentDone(entity.getPaymentDone())
                .remarks(entity.getRemarks())
                .submittedAt(entity.getSubmittedAt())
                .submittedBy(entity.getSubmittedBy())
                .build();
    }
}
