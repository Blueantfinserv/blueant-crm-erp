package com.blueant_crm_erp.client.workflow;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.dto.request.CrmClientAssignRequest;
import com.blueant_crm_erp.client.dto.request.CrmVerificationRequest;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientAssignmentHistory;
import com.blueant_crm_erp.client.entity.CrmOnboarding;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.enums.CrmOnboardingStatus;
import com.blueant_crm_erp.client.repository.ClientAssignmentHistoryRepository;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.client.repository.CrmOnboardingRepository;
import com.blueant_crm_erp.client.service.ClientWorkflowService;
import com.blueant_crm_erp.client.service.CrmService;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.lead.enums.DuplicateLeadStatus;
import com.blueant_crm_erp.lead.enums.LeadPriority;
import com.blueant_crm_erp.lead.enums.LeadSource;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.lead.enums.LeadType;
import com.blueant_crm_erp.lead.repository.LeadRepository;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingLeadStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.repository.MeetingVerificationRepository;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.role.repository.RoleRepository;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import com.blueant_crm_erp.user.entity.Department;
import com.blueant_crm_erp.user.entity.Designation;
import com.blueant_crm_erp.user.entity.Team;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.DepartmentRepository;
import com.blueant_crm_erp.user.repository.DesignationRepository;
import com.blueant_crm_erp.user.repository.TeamRepository;
import com.blueant_crm_erp.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("Decision A: Client Assignment History & Immutability Integration Tests")
class ClientAssignmentHistoryIntegrationTest {

    @Autowired private CrmService crmService;
    @Autowired private ClientWorkflowService clientWorkflowService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private ClientAssignmentHistoryRepository historyRepository;
    @Autowired private LeadRepository leadRepository;
    @Autowired private MeetingRepository meetingRepository;
    @Autowired private MeetingVerificationRepository meetingVerificationRepository;
    @Autowired private CrmOnboardingRepository crmOnboardingRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DesignationRepository designationRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @PersistenceContext private EntityManager entityManager;

    private String tag;
    private long seq;
    private User crmActor;
    private User rm1;
    private User rm2;
    private User sc1;

    @BeforeEach
    void setUp() {
        tag = "CAH" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        Department dept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES).orElseThrow();
        Team team = teamRepository.findByTeamCodeIgnoreCase(BootstrapConstants.TEAM_ST1)
                .orElseGet(() -> teamRepository.findAll().stream().findFirst().orElseThrow());
        Role rmRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER).orElseThrow();
        Role scRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_COORDINATOR).orElseThrow();
        Designation desigRm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_RM).orElseThrow();
        Designation desigSc = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SC).orElseThrow();

        crmActor = createUser("CRM", rmRole, desigRm, dept, team);
        rm1 = createUser("RM1", rmRole, desigRm, dept, team);
        rm2 = createUser("RM2", rmRole, desigRm, dept, team);
        sc1 = createUser("SC1", scRole, desigSc, dept, team);
    }

    private User createUser(String prefix, Role role, Designation desig, Department dept, Team team) {
        seq++;
        String code = prefix + "_" + tag;
        return userRepository.save(User.builder()
                .employeeCode(code)
                .firstName(prefix)
                .lastName("Hist" + seq)
                .email(code.toLowerCase() + "@test.local")
                .mobileNumber("8" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .password(passwordEncoder.encode("Test@1234"))
                .status(Status.ACTIVE)
                .accountEnabled(true)
                .accountLocked(false)
                .credentialsNonExpired(true)
                .failedLoginAttempts(0)
                .role(role)
                .designation(desig)
                .department(dept)
                .team(team)
                .gender(Gender.MALE)
                .deleted(false)
                .build());
    }

    private String uniquePan() {
        String letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        long n = System.nanoTime() + (++seq) * 17L;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.append(letters.charAt((int) Math.abs((n >> (i * 3)) % 26)));
        sb.append(String.format("%04d", Math.abs(n % 10000)));
        sb.append(letters.charAt((int) Math.abs((n >> 17) % 26)));
        return sb.toString();
    }

    @Test
    @DisplayName("Initial assignment, RM->RM reassignment, RM->SC reassignment, unchanged ownership & immutability")
    void assignmentHistoryLifecycleAndImmutability() {
        String pan = uniquePan();
        String iw = "IW-" + tag + "-1";
        Client client = clientRepository.save(Client.builder()
                .clientCode("CLN-" + tag + "-1")
                .clientName("Hist Client")
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + (++seq)) % 1000000000L))
                .clientStatus(ClientStatus.ACTIVE)
                .salesPerson(null)
                .createdBySalesPerson(rm1)
                .clientSince(LocalDate.now())
                .build());

        // 1. Initial assignment -> RM1
        crmService.assignClient(client.getClientCode(), CrmClientAssignRequest.builder()
                .salesPersonId(rm1.getId()).panNumber(pan).investwellId(iw).build(), crmActor.getEmail());

        // 2. Unchanged ownership (RM1 -> RM1) -> NO duplicate history entry!
        crmService.assignClient(client.getClientCode(), CrmClientAssignRequest.builder()
                .salesPersonId(rm1.getId()).build(), crmActor.getEmail());

        // 3. Reassignment RM1 -> RM2 (without re-entering PAN/IW)
        crmService.assignClient(client.getClientCode(), CrmClientAssignRequest.builder()
                .salesPersonId(rm2.getId()).build(), crmActor.getEmail());

        // 4. Reassignment RM2 -> SC1
        crmService.assignClient(client.getClientCode(), CrmClientAssignRequest.builder()
                .salesPersonId(sc1.getId()).build(), crmActor.getEmail());

        entityManager.flush();
        entityManager.clear();

        List<ClientAssignmentHistory> rows = historyRepository.findByClientIdOrderByAssignedAtDesc(client.getId());
        assertThat(rows).hasSize(3);

        // Verify immutable chain (handle nullable assignedFromUser cleanly inside anySatisfy)
        assertThat(rows).anySatisfy(h -> {
            assertThat(h.getAssignedFromUser()).isNull();
            assertThat(h.getAssignedToUser().getId()).isEqualTo(rm1.getId());
            assertThat(h.getAssignedByUser().getId()).isEqualTo(crmActor.getId());
            assertThat(h.getReason()).isEqualTo("CRM_INITIAL_ASSIGNMENT");
        });
        assertThat(rows).anySatisfy(h -> {
            assertThat(h.getAssignedFromUser()).isNotNull();
            assertThat(h.getAssignedFromUser().getId()).isEqualTo(rm1.getId());
            assertThat(h.getAssignedToUser().getId()).isEqualTo(rm2.getId());
            assertThat(h.getReason()).isEqualTo("CRM_REASSIGNMENT");
        });
        assertThat(rows).anySatisfy(h -> {
            assertThat(h.getAssignedFromUser()).isNotNull();
            assertThat(h.getAssignedFromUser().getId()).isEqualTo(rm2.getId());
            assertThat(h.getAssignedToUser().getId()).isEqualTo(sc1.getId());
            assertThat(h.getReason()).isEqualTo("CRM_REASSIGNMENT");
        });

        Client reloaded = clientRepository.findById(client.getId()).orElseThrow();
        assertThat(reloaded.getClientCode()).isEqualTo("CLN-" + tag + "-1");
        assertThat(reloaded.getPanNumber()).isEqualTo(pan);
        assertThat(reloaded.getInvestwellId()).isEqualTo(iw);
        assertThat(reloaded.getPreviousSalesPerson().getId()).isEqualTo(rm2.getId());
        assertThat(reloaded.getCreatedBySalesPerson().getId()).isEqualTo(rm1.getId());
    }

    @Test
    @DisplayName("verifyCrm writes initial history on success and writes zero history on validation failure")
    void verifyCrmHistoryAndRollbackOnFailure() {
        String pan = uniquePan();
        Lead lead = leadRepository.save(Lead.builder()
                .leadCode("LD-" + tag + "-V1")
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName("Verify Lead")
                .mobileNumber("7" + String.format("%09d", (System.nanoTime() + (++seq)) % 1000000000L))
                .location("Delhi")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(LeadStatus.CONVERTED)
                .leadStage(LeadStage.CRM_HANDOVER)
                .assignedSalesPerson(rm1)
                .convertedAt(LocalDateTime.now())
                .convertedSalesPerson(rm1)
                .build());

        Meeting pcMeeting = meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + tag + "-V1")
                .meetingNumber(1)
                .meetingType(MeetingType.INTRO)
                .lead(lead)
                .assignedEmployee(rm1)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(LocalDate.now())
                .meetingTime(LocalTime.of(10, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .leadStatus(MeetingLeadStatus.CONVERTED_CLIENT)
                .verifiedByProcessCoordinator(true)
                .status(Status.ACTIVE)
                .build());
        meetingVerificationRepository.save(MeetingVerification.builder()
                .meeting(pcMeeting)
                .verificationStatus(VerificationStatus.VERIFIED)
                .verifiedBy("pc@test.local")
                .verifiedAt(LocalDateTime.now())
                .build());

        crmOnboardingRepository.save(CrmOnboarding.builder()
                .lead(lead)
                .createdBySalesPerson(rm1)
                .investorName("Verify Lead")
                .contactDetail(lead.getMobileNumber())
                .paymentDone(Boolean.TRUE)
                .onboardingStatus(CrmOnboardingStatus.PAYMENT_DONE)
                .submittedAt(LocalDateTime.now())
                .submittedBy(crmActor.getEmail())
                .build());

        // Failing call (missing PAN & IW) -> must throw and leave zero history rows
        assertThatThrownBy(() -> crmService.verifyCrm(lead.getLeadCode(),
                CrmVerificationRequest.builder().kycVerified(true).build(), crmActor.getEmail()))
                .isInstanceOf(RuntimeException.class);
        assertThat(clientRepository.findByLeadId(lead.getId())).isEmpty();

        // Successful call -> writes 1 initial history row
        crmService.verifyCrm(lead.getLeadCode(),
                CrmVerificationRequest.builder()
                        .panNumber(pan)
                        .investwellId("IW-" + tag + "-V1")
                        .kycVerified(true)
                        .build(),
                crmActor.getEmail());

        Client created = clientRepository.findByLeadId(lead.getId()).orElseThrow();
        List<ClientAssignmentHistory> rows = historyRepository.findByClientId(created.getId());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getAssignedFromUser()).isNull();
        assertThat(rows.get(0).getAssignedToUser().getId()).isEqualTo(rm1.getId());
        assertThat(rows.get(0).getReason()).isEqualTo("CRM_VERIFICATION_INITIAL_ASSIGNMENT");
    }

    @Test
    @DisplayName("ClientWorkflowServiceImpl.createClientFromLead records initial assignment history")
    void clientWorkflowInitialHistory() {
        Lead lead = leadRepository.save(Lead.builder()
                .leadCode("LD-" + tag + "-WF1")
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName("Workflow Lead")
                .mobileNumber("7" + String.format("%09d", (System.nanoTime() + (++seq)) % 1000000000L))
                .location("Delhi")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(LeadStatus.CONVERTED)
                .leadStage(LeadStage.CLIENT_ONBOARDED)
                .assignedSalesPerson(sc1)
                .build());

        Client created = clientWorkflowService.createClientFromLead(lead, uniquePan(), crmActor.getEmail());
        List<ClientAssignmentHistory> rows = historyRepository.findByClientId(created.getId());
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getAssignedFromUser()).isNull();
        assertThat(rows.get(0).getAssignedToUser().getId()).isEqualTo(sc1.getId());
        assertThat(rows.get(0).getAssignedByUser().getId()).isEqualTo(crmActor.getId());
        assertThat(rows.get(0).getReason()).isEqualTo("LEAD_CONVERSION_INITIAL_ASSIGNMENT");
    }
}
