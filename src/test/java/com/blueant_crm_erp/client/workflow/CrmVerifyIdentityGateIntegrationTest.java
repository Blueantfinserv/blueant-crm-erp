package com.blueant_crm_erp.client.workflow;

import com.blueant_crm_erp.client.dto.request.CrmOnboardingRequest;
import com.blueant_crm_erp.client.dto.request.CrmVerificationRequest;
import com.blueant_crm_erp.client.dto.response.CrmVerificationResponse;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.CrmOnboarding;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.enums.CrmOnboardingStatus;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.client.repository.CrmOnboardingRepository;
import com.blueant_crm_erp.client.repository.CrmVerificationRepository;
import com.blueant_crm_erp.client.service.CrmService;
import com.blueant_crm_erp.exception.client.ClientAlreadyExistsException;
import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.lead.dto.request.CreateLeadRequest;
import com.blueant_crm_erp.lead.dto.response.LeadResponse;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.lead.enums.LeadSource;
import com.blueant_crm_erp.lead.repository.LeadRepository;
import com.blueant_crm_erp.lead.service.LeadService;
import com.blueant_crm_erp.meeting.dto.request.CreateMeetingRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingVerificationRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingWorkflowRequest;
import com.blueant_crm_erp.meeting.dto.response.MeetingResponse;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingLeadStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.service.MeetingScheduleService;
import com.blueant_crm_erp.meeting.service.MeetingService;
import com.blueant_crm_erp.meeting.service.ProcessCoordinatorService;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class CrmVerifyIdentityGateIntegrationTest {

    private static final String ADMIN_USER = "EMP000001";

    @Autowired
    private LeadService leadService;

    @Autowired
    private LeadRepository leadRepository;

    @Autowired
    private MeetingScheduleService meetingScheduleService;

    @Autowired
    private MeetingService meetingService;

    @Autowired
    private ProcessCoordinatorService processCoordinatorService;

    @Autowired
    private CrmService crmService;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private CrmOnboardingRepository crmOnboardingRepository;

    @Autowired
    private CrmVerificationRepository crmVerificationRepository;

    private String randomTag() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }

    private String randomPan() {
        String digits = String.format("%04d", (int) (Math.random() * 10000));
        char last = (char) ('A' + (int) (Math.random() * 26));
        return "FGHIJ" + digits + last;
    }

    private Lead createPcVerifiedConvertedLead(String name) {
        CreateLeadRequest leadReq = new CreateLeadRequest();
        leadReq.setClientName(name);
        leadReq.setMobileNumber("93" + String.format("%08d", Math.abs(System.nanoTime() % 100000000L)));
        leadReq.setLeadSource(LeadSource.MANUAL);
        LeadResponse leadResp = leadService.createLead(leadReq, ADMIN_USER);

        CreateMeetingRequest scheduleReq = CreateMeetingRequest.builder()
                .leadId(UUID.fromString(leadResp.getUniqueLeadId()))
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(LocalDate.now().plusDays(1))
                .meetingTime(LocalTime.of(10, 0))
                .meetingLocation("Office")
                .meetingStatus(MeetingStatus.SCHEDULED)
                .build();
        MeetingResponse meeting = meetingScheduleService.scheduleMeeting(scheduleReq, ADMIN_USER);

        MeetingWorkflowRequest workflowReq = MeetingWorkflowRequest.builder()
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .aloneWith("SELF")
                .leadStatus(MeetingLeadStatus.CONVERTED_CLIENT)
                .remarks("Converted for CRM verification")
                .latitude(new BigDecimal("28.6139"))
                .longitude(new BigDecimal("77.2090"))
                .accuracy(10.0)
                .build();
        meetingService.processMeetingUpdateWorkflow(meeting.getMeetingCode(), workflowReq, ADMIN_USER);

        MeetingVerificationRequest pcVerifyReq = MeetingVerificationRequest.builder()
                .meetingDate(LocalDate.now())
                .meetingTiming(LocalTime.of(10, 0))
                .meetingWith("SELF")
                .ageGroup("AGE_25_35")
                .existingSip("YES")
                .profession("BUSINESS_OWNER")
                .remarks("PC verified")
                .build();
        processCoordinatorService.verifyMeeting(meeting.getMeetingCode(), pcVerifyReq, ADMIN_USER);

        return leadRepository.findByLeadCode(leadResp.getLeadCode()).orElseThrow();
    }

    private void savePaidOnboarding(Lead lead, String pan, String investwellId) {
        crmService.saveOrSubmitOnboarding(lead.getLeadCode(), CrmOnboardingRequest.builder()
                .investorName(lead.getClientName())
                .panNumber(pan)
                .investwellUserId(investwellId)
                .paymentDone(true)
                .build(), ADMIN_USER);
    }

    private Client createExistingClient(String pan, String investwellId, Lead lead) {
        return clientRepository.saveAndFlush(Client.builder()
                .lead(lead)
                .clientCode("TEST-VER-" + randomTag())
                .clientStatus(ClientStatus.ACTIVE)
                .clientName("Existing Verify Client")
                .mobileNumber("9876501122")
                .panNumber(pan)
                .investwellId(investwellId)
                .salesPerson(null)
                .build());
    }

    @Test
    @DisplayName("verifyCrm rejects missing PAN and does not assign RM or mark VERIFIED")
    @WithMockUser(username = ADMIN_USER, roles = {"SUPER_ADMIN", "MEETING_VERIFY", "CRM", "SALES"})
    void verifyCrmRejectsMissingPanWithoutAssigningOrVerifying() {
        Lead lead = createPcVerifiedConvertedLead("Missing PAN Verify");
        savePaidOnboarding(lead, null, "IW-" + randomTag());

        CrmVerificationRequest req = CrmVerificationRequest.builder()
                .kycVerified(true)
                .build();

        assertThatThrownBy(() -> crmService.verifyCrm(lead.getLeadCode(), req, ADMIN_USER))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("PAN");

        assertThat(clientRepository.findByLeadId(lead.getId())).isEmpty();
        assertThat(crmVerificationRepository.findByLeadId(lead.getId())).isEmpty();
        CrmOnboarding ob = crmOnboardingRepository.findByLeadId(lead.getId()).orElseThrow();
        assertThat(ob.getOnboardingStatus()).isEqualTo(CrmOnboardingStatus.PAYMENT_DONE);
    }

    @Test
    @DisplayName("verifyCrm rejects missing Investwell ID and does not assign RM or mark VERIFIED")
    @WithMockUser(username = ADMIN_USER, roles = {"SUPER_ADMIN", "MEETING_VERIFY", "CRM", "SALES"})
    void verifyCrmRejectsMissingInvestwellWithoutAssigningOrVerifying() {
        Lead lead = createPcVerifiedConvertedLead("Missing IW Verify");
        savePaidOnboarding(lead, randomPan(), null);

        CrmVerificationRequest req = CrmVerificationRequest.builder()
                .kycVerified(true)
                .build();

        assertThatThrownBy(() -> crmService.verifyCrm(lead.getLeadCode(), req, ADMIN_USER))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Investwell");

        assertThat(clientRepository.findByLeadId(lead.getId())).isEmpty();
        assertThat(crmVerificationRepository.findByLeadId(lead.getId())).isEmpty();
        assertThat(crmOnboardingRepository.findByLeadId(lead.getId()).orElseThrow().getOnboardingStatus())
                .isEqualTo(CrmOnboardingStatus.PAYMENT_DONE);
    }

    @Test
    @DisplayName("verifyCrm rejects duplicate PAN (case-insensitive) and does not assign RM or mark VERIFIED")
    @WithMockUser(username = ADMIN_USER, roles = {"SUPER_ADMIN", "MEETING_VERIFY", "CRM", "SALES"})
    void verifyCrmRejectsDuplicatePan() {
        String pan = randomPan();
        createExistingClient(pan, "IW-" + randomTag(), null);

        Lead lead = createPcVerifiedConvertedLead("Dup PAN Verify");
        savePaidOnboarding(lead, pan.toLowerCase(), "IW-" + randomTag());

        CrmVerificationRequest req = CrmVerificationRequest.builder()
                .kycVerified(true)
                .build();

        assertThatThrownBy(() -> crmService.verifyCrm(lead.getLeadCode(), req, ADMIN_USER))
                .isInstanceOf(ClientAlreadyExistsException.class)
                .hasMessageNotContaining(pan);

        assertThat(clientRepository.findByLeadId(lead.getId())).isEmpty();
        assertThat(crmVerificationRepository.findByLeadId(lead.getId())).isEmpty();
    }

    @Test
    @DisplayName("verifyCrm rejects duplicate Investwell ID (case-insensitive) and does not assign RM or mark VERIFIED")
    @WithMockUser(username = ADMIN_USER, roles = {"SUPER_ADMIN", "MEETING_VERIFY", "CRM", "SALES"})
    void verifyCrmRejectsDuplicateInvestwellId() {
        String iw = "IW-" + randomTag();
        createExistingClient(randomPan(), iw, null);

        Lead lead = createPcVerifiedConvertedLead("Dup IW Verify");
        savePaidOnboarding(lead, randomPan(), iw.toLowerCase());

        CrmVerificationRequest req = CrmVerificationRequest.builder()
                .kycVerified(true)
                .build();

        assertThatThrownBy(() -> crmService.verifyCrm(lead.getLeadCode(), req, ADMIN_USER))
                .isInstanceOf(ClientAlreadyExistsException.class)
                .hasMessageContaining("Investwell");

        assertThat(clientRepository.findByLeadId(lead.getId())).isEmpty();
        assertThat(crmVerificationRepository.findByLeadId(lead.getId())).isEmpty();
    }

    @Test
    @DisplayName("verifyCrm accepts valid normalized identifiers from onboarding and persists both on Client")
    @WithMockUser(username = ADMIN_USER, roles = {"SUPER_ADMIN", "MEETING_VERIFY", "CRM", "SALES"})
    void verifyCrmAcceptsValidIdentifiersFromOnboarding() {
        Lead lead = createPcVerifiedConvertedLead("Onboarding Identity Verify");
        String pan = randomPan();
        String iw = "IW-" + randomTag();
        savePaidOnboarding(lead, "  " + pan.toLowerCase() + " ", " " + iw.toLowerCase() + "  ");

        CrmVerificationResponse resp = crmService.verifyCrm(lead.getLeadCode(),
                CrmVerificationRequest.builder().kycVerified(true).build(), ADMIN_USER);

        assertThat(resp.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED.name());
        assertThat(resp.getPanNumber()).isEqualTo(pan);

        Client client = clientRepository.findByLeadId(lead.getId()).orElseThrow();
        assertThat(client.getPanNumber()).isEqualTo(pan);
        assertThat(client.getInvestwellId()).isEqualTo(iw);
        assertThat(client.getSalesPerson()).isNotNull();
        assertThat(client.getSalesPerson().getEmployeeCode()).isEqualTo(ADMIN_USER);
    }

    @Test
    @DisplayName("verifyCrm lets request identifiers override onboarding identifiers")
    @WithMockUser(username = ADMIN_USER, roles = {"SUPER_ADMIN", "MEETING_VERIFY", "CRM", "SALES"})
    void verifyCrmRequestIdentifiersOverrideOnboarding() {
        Lead lead = createPcVerifiedConvertedLead("Override Identity Verify");
        savePaidOnboarding(lead, randomPan(), "IW-" + randomTag());

        String reqPan = randomPan();
        String reqIw = "IW-" + randomTag();

        CrmVerificationRequest req = CrmVerificationRequest.builder()
                .kycVerified(true)
                .panNumber(reqPan.toLowerCase())
                .investwellId(reqIw.toLowerCase())
                .build();

        crmService.verifyCrm(lead.getLeadCode(), req, ADMIN_USER);

        Client client = clientRepository.findByLeadId(lead.getId()).orElseThrow();
        assertThat(client.getPanNumber()).isEqualTo(reqPan);
        assertThat(client.getInvestwellId()).isEqualTo(reqIw);
    }

    @Test
    @DisplayName("verifyCrm reuses existing Client identifiers and preserves Client id & clientCode")
    @WithMockUser(username = ADMIN_USER, roles = {"SUPER_ADMIN", "MEETING_VERIFY", "CRM", "SALES"})
    void verifyCrmReusesExistingClientIdentifiersAndPreservesIdentity() {
        Lead lead = createPcVerifiedConvertedLead("Existing Client Reuse Verify");
        savePaidOnboarding(lead, null, null);

        String pan = randomPan();
        String iw = "IW-" + randomTag();
        Client existing = createExistingClient(pan, iw, lead);
        Long originalId = existing.getId();
        String originalCode = existing.getClientCode();

        CrmVerificationResponse resp = crmService.verifyCrm(lead.getLeadCode(),
                CrmVerificationRequest.builder().kycVerified(true).build(), ADMIN_USER);

        assertThat(resp.getClientId()).isEqualTo(originalId);
        assertThat(resp.getClientCode()).isEqualTo(originalCode);
        assertThat(resp.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED.name());

        Client reloaded = clientRepository.findById(originalId).orElseThrow();
        assertThat(reloaded.getClientCode()).isEqualTo(originalCode);
        assertThat(reloaded.getPanNumber()).isEqualTo(pan);
        assertThat(reloaded.getInvestwellId()).isEqualTo(iw);
        assertThat(reloaded.getSalesPerson()).isNotNull();
    }

    @Test
    @DisplayName("verifyCrm on existing unassigned Client with missing identifiers fails without assigning RM or marking VERIFIED")
    @WithMockUser(username = ADMIN_USER, roles = {"SUPER_ADMIN", "MEETING_VERIFY", "CRM", "SALES"})
    void verifyCrmOnExistingClientWithoutIdentifiersDoesNotAssignOrVerify() {
        Lead lead = createPcVerifiedConvertedLead("Existing Missing Identity Verify");
        savePaidOnboarding(lead, null, null);
        Client existing = createExistingClient(null, null, lead);

        assertThatThrownBy(() -> crmService.verifyCrm(lead.getLeadCode(),
                CrmVerificationRequest.builder().kycVerified(true).build(), ADMIN_USER))
                .isInstanceOf(BadRequestException.class);

        Client reloaded = clientRepository.findById(existing.getId()).orElseThrow();
        assertThat(reloaded.getSalesPerson()).isNull();
        assertThat(crmVerificationRepository.findByLeadId(lead.getId())).isEmpty();
        assertThat(crmOnboardingRepository.findByLeadId(lead.getId()).orElseThrow().getOnboardingStatus())
                .isEqualTo(CrmOnboardingStatus.PAYMENT_DONE);
    }
}
