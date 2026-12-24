package com.blueant_crm_erp.meeting;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.client.entity.ClientMeetingVerificationBusinessItem;
import com.blueant_crm_erp.client.enums.ClientPaymentStatus;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.repository.ClientMeetingRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingVerificationBusinessItemRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingVerificationRepository;
import com.blueant_crm_erp.client.repository.ClientRepository;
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
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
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
import com.blueant_crm_erp.util.date.DateTimeUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@DisplayName("RM_TL Client 360 API Integration Tests")
class RmTlClient360IntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private Clock applicationClock;
    @Autowired private DataSource dataSource;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @PersistenceContext private EntityManager entityManager;

    @Autowired private UserDetailsService customUserDetailsService;
    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DesignationRepository designationRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private LeadRepository leadRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private ClientMeetingRepository clientMeetingRepository;
    @Autowired private ClientMeetingVerificationRepository verificationRepository;
    @Autowired private ClientMeetingVerificationBusinessItemRepository businessItemRepository;

    private String tag;
    private LocalDate today;
    private Department salesDept;
    private Team defaultTeam;

    private User rmTl1;
    private User rmTl2;
    private User rm1;
    private User sc1;
    private User rm2Other;
    private User smTl1;
    private User sm1;
    private User bhUser;

    private Client rmOwnedCrmClient;
    private Client scOwnedConvClient;
    private Client rmEmptyHistoryClient;
    private Client rmTlPersonalClient;
    private Client otherTeamClient;
    private Client deletedClient;

    private long seq = 0L;

    @BeforeEach
    void setUp() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            String catalog = conn.getCatalog();
            if (catalog == null || (!"blueant_crm_test".equalsIgnoreCase(catalog)
                    && !"blueant_crm_test_isolated".equalsIgnoreCase(catalog))) {
                throw new IllegalStateException("SAFETY ABORT: Expected blueant_crm_test* but connected to " + catalog);
            }
        }

        tag = "C360" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        today = DateTimeUtil.today(applicationClock);

        salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES).orElseThrow();
        defaultTeam = teamRepository.findByTeamCodeIgnoreCase(BootstrapConstants.TEAM_ST1)
                .orElseGet(() -> teamRepository.findAll().stream().findFirst().orElseThrow());

        Designation desigTl = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_TL).orElseThrow();
        Designation desigRm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_RM).orElseThrow();
        Designation desigSc = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SC).orElseThrow();
        Designation desigSm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SM).orElseThrow();
        Designation desigBh = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_BH).orElseThrow();

        Role rmTlRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RM_TL).orElseThrow();
        Role rmRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER).orElseThrow();
        Role scRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_COORDINATOR).orElseThrow();
        Role smRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_MANAGER).orElseThrow();
        Role smTlRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SM_TL).orElseThrow();
        Role bhRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_BUSINESS_HEAD).orElseThrow();

        bhUser = createUser("BH", bhRole, desigBh, null, Status.ACTIVE, true, false);
        rmTl1 = createUser("RMTL1", rmTlRole, desigTl, bhUser, Status.ACTIVE, true, false);
        rmTl2 = createUser("RMTL2", rmTlRole, desigTl, bhUser, Status.ACTIVE, true, false);

        rm1 = createUser("RM1", rmRole, desigRm, rmTl1, Status.ACTIVE, true, false);
        sc1 = createUser("SC1", scRole, desigSc, rmTl1, Status.ACTIVE, true, false);
        rm2Other = createUser("RM2O", rmRole, desigRm, rmTl2, Status.ACTIVE, true, false);

        smTl1 = createUser("SMTL1", smTlRole, desigTl, null, Status.ACTIVE, true, false);
        sm1 = createUser("SM1", smRole, desigSm, smTl1, Status.ACTIVE, true, false);

        seedData();
        entityManager.flush();
        entityManager.clear();
    }

    private User createUser(
            String prefix,
            Role role,
            Designation desig,
            User manager,
            Status status,
            boolean enabled,
            boolean deleted) {
        seq++;
        String empCode = prefix + "_" + tag;
        return userRepository.save(User.builder()
                .employeeCode(empCode)
                .firstName(prefix)
                .lastName("User" + seq)
                .email(empCode.toLowerCase() + "@test.local")
                .mobileNumber("8" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .password(passwordEncoder.encode("Test@1234"))
                .status(status)
                .accountEnabled(enabled)
                .accountLocked(false)
                .credentialsNonExpired(true)
                .failedLoginAttempts(0)
                .role(role)
                .designation(desig)
                .department(salesDept)
                .team(defaultTeam)
                .reportingManager(manager)
                .gender(Gender.MALE)
                .deleted(deleted)
                .build());
    }

    private void seedData() {
        // 1. RM-owned independently registered client (lead_id IS NULL), rich verification + items + historical employee attribution
        rmOwnedCrmClient = clientRepository.save(Client.builder()
                .clientCode("CLN360-" + tag + "-RM")
                .clientName("Dr. Aarav Mehta " + tag)
                .clientStatus(ClientStatus.ACTIVE)
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + (++seq)) % 1000000000L))
                .alternateMobileNumber("9111222333")
                .email("aarav_" + tag.toLowerCase() + "@test.local")
                .speciality("Cardiology")
                .location("Pune")
                .clinicAddress("Clinic 12, FC Road")
                .panNumber("ABCDE1234F")
                .city("Pune")
                .state("Maharashtra")
                .pinCode("411004")
                .lead(null)
                .salesPerson(rm1)
                .createdBySalesPerson(rm1)
                .relationshipManager(rm2Other) // bogus RM ignored
                .clientSince(today.minusDays(40))
                .assignmentDate(today.minusDays(35))
                .assignedAt(today.minusDays(35).atTime(10, 0))
                .clientSource("REFERRAL")
                .sourceDescription("Doctor Conference")
                .createdByRole("CRM_ONBOARDING")
                .applicationMode("Digital")
                .applicationReceivedDate(today.minusDays(36))
                .investmentType("Mutual Fund")
                .amc("HDFC MF")
                .scheme("HDFC Mid Cap")
                .firstInvestmentAmount(new BigDecimal("100000.00"))
                .expectedMaxSIP(new BigDecimal("25000.00"))
                .investwellId("IW-" + tag)
                .clientReportDate(today.minusDays(30))
                .paymentStatus(ClientPaymentStatus.YES)
                .paymentAmount(new BigDecimal("50000.00"))
                .paymentDate(today.minusDays(34))
                .paymentReference("UTR-" + tag)
                .nextFollowupDate(today.plusDays(14))
                .bestTimeToMeet("EVENING")
                .remarks("Priority doctor client")
                .deleted(false)
                .build());

        // Meeting 1 (older, held historically by sm1 before reassignment): rejected attempt 1 (99999) -> verified attempt 2 (25000 split into 10k + 15k items)
        ClientMeeting mtg1 = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("BA-CLM-" + tag + "-1")
                .meetingNumber(1)
                .client(rmOwnedCrmClient)
                .assignedEmployee(sm1) // historical employee distinct from current owner rm1
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(today.minusDays(20))
                .meetingTime(LocalTime.of(11, 0))
                .meetingLocation("Pune Clinic")
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .clientMeetingStatus("COMPLETED")
                .aloneWith("SELF")
                .businessGenerated("YES")
                .businessTypes("SIP_STP_START, LUMPSUM_SWITCH_CHANGE")
                .remarks("Discussed SIP and Lumpsum allocation")
                .nextPlanDate(today.plusDays(7))
                .nextPlanTime(LocalTime.of(16, 30))
                .verifiedByPc(true)
                .deleted(false)
                .build());

        // Attempt 1 (historical REJECTED with 99999 -> MUST appear in verificationHistory, MUST NOT count in businessSummary)
        verificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(mtg1)
                .attemptNumber(1)
                .isCurrent(false)
                .verificationStatus(VerificationStatus.REJECTED)
                .verifiedBy("PC_01")
                .verifiedAt(today.minusDays(19).atTime(15, 0))
                .rejectionReason("Missing PAN proof")
                .newMeetingDate(today.minusDays(20))
                .meetingTime(LocalTime.of(11, 0))
                .blueantAppUsed("YES")
                .aloneWith("SELF")
                .businessGenerated("YES")
                .investmentType("SIP")
                .businessTypes("SIP_STP_START")
                .investmentAmount(new BigDecimal("99999.00"))
                .remarks("Rejected attempt 1")
                .nextFollowupDate(today.plusDays(2))
                .deleted(false)
                .build());

        // Attempt 2 (current VERIFIED, investmentAmount = 25000 AND businessItems sum 10000 + 15000 -> MUST count 25000 NOT 50000)
        ClientMeetingVerification mtg1CurrentVerif = verificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(mtg1)
                .attemptNumber(2)
                .isCurrent(true)
                .verificationStatus(VerificationStatus.VERIFIED)
                .verifiedBy("PC_02")
                .verifiedAt(today.minusDays(18).atTime(17, 15))
                .newMeetingDate(today.minusDays(20))
                .meetingTime(LocalTime.of(11, 15))
                .blueantAppUsed("YES")
                .aloneWith("SOMEONE")
                .personName("Dr. Spouse")
                .position("PARTNER")
                .businessGenerated("YES")
                .investmentType("Mutual Fund")
                .businessTypes("SIP_STP_START, LUMPSUM_SWITCH_CHANGE")
                .investmentAmount(new BigDecimal("25000.00"))
                .remarks("Verified after PAN upload")
                .nextFollowupDate(today.plusDays(7))
                .deleted(false)
                .build());

        businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                .verification(mtg1CurrentVerif)
                .businessType("SIP_STP_START")
                .amount(new BigDecimal("10000.00"))
                .createdAt(LocalDateTime.now())
                .createdBy("PC_02")
                .build());
        businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                .verification(mtg1CurrentVerif)
                .businessType("LUMPSUM_SWITCH_CHANGE")
                .amount(new BigDecimal("15000.00"))
                .createdAt(LocalDateTime.now())
                .createdBy("PC_02")
                .build());

        // Meeting 2 (newer): current VERIFIED with investmentAmount=null and itemized fallback 12500.50 (different businessTypes + same SIP_STP_START to check aggregation without duplication)
        ClientMeeting mtg2 = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("BA-CLM-" + tag + "-2")
                .meetingNumber(2)
                .client(rmOwnedCrmClient)
                .assignedEmployee(rm1)
                .meetingMode(MeetingMode.ONLINE)
                .meetingDate(today.minusDays(2))
                .meetingTime(LocalTime.of(14, 0))
                .meetingLocation("Zoom")
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .clientMeetingStatus("COMPLETED")
                .aloneWith("SELF")
                .businessGenerated("YES")
                .businessTypes("SIP_STP_START")
                .remarks("Top-up SIP discussion")
                .nextPlanDate(today.plusDays(21))
                .nextPlanTime(LocalTime.of(11, 0))
                .verifiedByPc(true)
                .deleted(false)
                .build());

        ClientMeetingVerification mtg2CurrentVerif = verificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(mtg2)
                .attemptNumber(1)
                .isCurrent(true)
                .verificationStatus(VerificationStatus.VERIFIED)
                .verifiedBy("PC_02")
                .verifiedAt(today.minusDays(1).atTime(12, 0))
                .newMeetingDate(today.minusDays(2))
                .meetingTime(LocalTime.of(14, 0))
                .blueantAppUsed("NO")
                .aloneWith("SELF")
                .businessGenerated("YES")
                .investmentType("SIP")
                .businessTypes("SIP_STP_START")
                .investmentAmount(null) // exercises COALESCE(investment_amount, items_sum) fallback
                .remarks("Top-up SIP verified")
                .nextFollowupDate(today.plusDays(21))
                .deleted(false)
                .build());

        businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                .verification(mtg2CurrentVerif)
                .businessType("SIP_STP_START")
                .amount(new BigDecimal("12500.50"))
                .createdAt(LocalDateTime.now())
                .createdBy("PC_02")
                .build());

        // Meeting 3: PENDING current verification with amount 77777 -> MUST NOT count in businessSummary, MUST appear in meetings & verificationHistory
        ClientMeeting mtg3 = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("BA-CLM-" + tag + "-3")
                .meetingNumber(3)
                .client(rmOwnedCrmClient)
                .assignedEmployee(rm1)
                .meetingMode(MeetingMode.PHONE)
                .meetingDate(today)
                .meetingTime(LocalTime.of(10, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .businessGenerated("YES")
                .remarks("Pending PC review")
                .nextPlanDate(today.plusDays(30))
                .verifiedByPc(false)
                .deleted(false)
                .build());

        ClientMeetingVerification mtg3PendingVerif = verificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(mtg3)
                .attemptNumber(1)
                .isCurrent(true)
                .verificationStatus(VerificationStatus.PENDING)
                .blueantAppUsed("YES")
                .aloneWith("SELF")
                .businessGenerated("YES")
                .investmentType("Insurance")
                .businessTypes("OTHER_TRANSACTION")
                .investmentAmount(new BigDecimal("77777.00"))
                .remarks("Awaiting PC verification")
                .nextFollowupDate(today.plusDays(30))
                .deleted(false)
                .build());

        businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                .verification(mtg3PendingVerif)
                .businessType("OTHER_TRANSACTION")
                .amount(new BigDecimal("77777.00"))
                .createdAt(LocalDateTime.now())
                .createdBy("EMP")
                .build());

        // 2. SC-owned Lead-converted client
        Lead scLead = leadRepository.save(Lead.builder()
                .leadCode("LDR360-" + tag)
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName("SC Converted Client " + tag)
                .mobileNumber("7" + String.format("%09d", (System.nanoTime() + (++seq)) % 1000000000L))
                .location("Nashik")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.HIGH)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(LeadStatus.CONVERTED)
                .leadStage(LeadStage.CLIENT_ONBOARDED)
                .assignedSalesPerson(sc1)
                .convertedAt(today.minusDays(10).atTime(12, 0))
                .convertedSalesPerson(sc1)
                .build());

        scOwnedConvClient = clientRepository.save(Client.builder()
                .clientCode("CLN360-" + tag + "-SC")
                .clientName("SC Converted Client " + tag)
                .clientStatus(ClientStatus.ACTIVE)
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + (++seq)) % 1000000000L))
                .email("sc_client_" + tag.toLowerCase() + "@test.local")
                .location("Nashik")
                .lead(scLead)
                .salesPerson(sc1)
                .createdBySalesPerson(sc1)
                .relationshipManager(rm1) // non-owner RM field must NOT populate currentRm for SC-owned client
                .clientSince(today.minusDays(10))
                .assignmentDate(today.minusDays(10))
                .deleted(false)
                .build());

        // 3. In-scope client with EMPTY meetings and verification history
        rmEmptyHistoryClient = clientRepository.save(Client.builder()
                .clientCode("CLN360-" + tag + "-EMPTY")
                .clientName("Empty History Client " + tag)
                .clientStatus(ClientStatus.INACTIVE)
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + (++seq)) % 1000000000L))
                .location("Nagpur")
                .lead(null)
                .salesPerson(rm1)
                .createdBySalesPerson(rm1)
                .clientSince(today)
                .deleted(false)
                .build());

        // 4. Exclusions: RM_TL personal client, cross-RM_TL client, and soft-deleted client
        rmTlPersonalClient = clientRepository.save(Client.builder()
                .clientCode("CLN360-" + tag + "-OWN")
                .clientName("RM_TL Personal Client " + tag)
                .clientStatus(ClientStatus.ACTIVE)
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + (++seq)) % 1000000000L))
                .salesPerson(rmTl1)
                .createdBySalesPerson(rmTl1)
                .clientSince(today)
                .deleted(false)
                .build());

        otherTeamClient = clientRepository.save(Client.builder()
                .clientCode("CLN360-" + tag + "-OTHER")
                .clientName("Other Team Client " + tag)
                .clientStatus(ClientStatus.ACTIVE)
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + (++seq)) % 1000000000L))
                .salesPerson(rm2Other)
                .createdBySalesPerson(rm2Other)
                .clientSince(today)
                .deleted(false)
                .build());

        deletedClient = clientRepository.save(Client.builder()
                .clientCode("CLN360-" + tag + "-DEL")
                .clientName("Deleted Client " + tag)
                .clientStatus(ClientStatus.ACTIVE)
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + (++seq)) % 1000000000L))
                .salesPerson(rm1)
                .createdBySalesPerson(rm1)
                .clientSince(today)
                .deleted(true)
                .build());
    }

    private UserDetails principal(User u) {
        return customUserDetailsService.loadUserByUsername(u.getEmployeeCode());
    }

    @Test
    @DisplayName("1. Authorized RM_TL Client 360: full profile (NULL lead_id), RM ownership, historical meeting attribution, verification history (rejected + verified + pending), exact businessSummary without double-counting, follow-ups, and bounded queries")
    void test01_authorizedRmOwnedNullLeadIdFullVerificationHistoryAndFinancialIntegrity() throws Exception {
        UserDetails tlPrincipal = principal(rmTl1);
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();

        MvcResult res = mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", rmOwnedCrmClient.getId())
                        .with(user(tlPrincipal)))
                .andExpect(status().isOk())
                // Client profile (NULL lead_id + full contact & registration)
                .andExpect(jsonPath("$.data.client.clientId").value(rmOwnedCrmClient.getId()))
                .andExpect(jsonPath("$.data.client.leadId").doesNotExist())
                .andExpect(jsonPath("$.data.client.clientOrigin").value("CRM_ASSIGNED"))
                .andExpect(jsonPath("$.data.client.clientCode").value("CLN360-" + tag + "-RM"))
                .andExpect(jsonPath("$.data.client.clientName").value("Dr. Aarav Mehta " + tag))
                .andExpect(jsonPath("$.data.client.clientStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.data.client.email").value("aarav_" + tag.toLowerCase() + "@test.local"))
                .andExpect(jsonPath("$.data.client.panNumber").value("ABCDE1234F"))
                .andExpect(jsonPath("$.data.client.speciality").value("Cardiology"))
                .andExpect(jsonPath("$.data.client.applicationMode").value("Digital"))
                .andExpect(jsonPath("$.data.client.paymentStatus").value("YES"))
                .andExpect(jsonPath("$.data.client.nextFollowupDate").value(today.plusDays(14).toString()))
                .andExpect(jsonPath("$.data.client.remarks").value("Priority doctor client"))
                // Assignment (RM owner, SC null)
                .andExpect(jsonPath("$.data.assignment.currentOwnerEmployeeId").value(rm1.getId()))
                .andExpect(jsonPath("$.data.assignment.currentOwnerRole").value("RELATIONSHIP_MANAGER"))
                .andExpect(jsonPath("$.data.assignment.currentRmId").value(rm1.getId()))
                .andExpect(jsonPath("$.data.assignment.currentRmName").value(rm1.getFullName()))
                .andExpect(jsonPath("$.data.assignment.currentScId").doesNotExist())
                .andExpect(jsonPath("$.data.assignment.assignmentDate").value(today.minusDays(35).toString()))
                // Financial Business Summary: mtg1 (25000, not 50000!) + mtg2 (12500.50 fallback) = 37500.50 (rejected 99999 & pending 77777 excluded)
                .andExpect(jsonPath("$.data.businessSummary.totalEligibleVerifiedBusiness").value(37500.50))
                .andExpect(jsonPath("$.data.businessSummary.businessGeneratingMeetingCount").value(2))
                .andExpect(jsonPath("$.data.businessSummary.firstBusinessDate").value(today.minusDays(20).toString()))
                .andExpect(jsonPath("$.data.businessSummary.lastBusinessDate").value(today.minusDays(2).toString()))
                // Meetings (3 ordered DESC by meetingNumber: mtg3, mtg2, mtg1)
                .andExpect(jsonPath("$.data.meetings.length()").value(3))
                .andExpect(jsonPath("$.data.meetings[0].meetingNumber").value(3))
                .andExpect(jsonPath("$.data.meetings[0].currentVerificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.meetings[1].meetingNumber").value(2))
                .andExpect(jsonPath("$.data.meetings[1].nextPlanDate").value(today.plusDays(21).toString()))
                .andExpect(jsonPath("$.data.meetings[1].nextFollowupDate").value(today.plusDays(21).toString()))
                .andExpect(jsonPath("$.data.meetings[2].meetingNumber").value(1))
                // Historical meeting employee attribution preserved as sm1 even though current owner is rm1
                .andExpect(jsonPath("$.data.meetings[2].assignedEmployeeId").value(sm1.getId()))
                .andExpect(jsonPath("$.data.meetings[2].assignedEmployeeRole").value("SALES_MANAGER"))
                .andExpect(jsonPath("$.data.meetings[2].nextPlanTime").value("16:30:00"))
                // All 4 verification attempts across 3 meetings preserved (including historical REJECTED attempt 1!)
                .andExpect(jsonPath("$.data.verificationHistory.length()").value(4))
                // Audit metadata present
                .andExpect(jsonPath("$.data.audit.createdAt").exists())
                .andReturn();

        assertThat(stats.getCollectionFetchCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(6L);

        JsonNode data = objectMapper.readTree(res.getResponse().getContentAsString()).path("data");

        // Verify investmentTypeBreakdown sums cleanly to 37500.50 (Mutual Fund: 25000.00, SIP: 12500.50; pending Insurance excluded)
        Map<String, JsonNode> invMap = new LinkedHashMap<>();
        for (JsonNode n : data.path("businessSummary").path("investmentTypeBreakdown")) {
            invMap.put(n.path("investmentType").asText(), n);
        }
        assertThat(invMap.keySet()).containsExactlyInAnyOrder("Mutual Fund", "SIP");
        assertThat(invMap.get("Mutual Fund").path("totalAmount").decimalValue()).isEqualByComparingTo("25000.00");
        assertThat(invMap.get("SIP").path("totalAmount").decimalValue()).isEqualByComparingTo("12500.50");

        // Verify businessItemBreakdown has zero duplication (SIP_STP_START: 2 items totaling 22500.50; LUMPSUM_SWITCH_CHANGE: 1 item 15000.00; OTHER_TRANSACTION pending excluded)
        Map<String, JsonNode> itemMap = new LinkedHashMap<>();
        for (JsonNode n : data.path("businessSummary").path("businessItemBreakdown")) {
            itemMap.put(n.path("businessType").asText(), n);
        }
        assertThat(itemMap.keySet()).containsExactlyInAnyOrder("SIP_STP_START", "LUMPSUM_SWITCH_CHANGE");
        assertThat(itemMap.get("SIP_STP_START").path("itemCount").asLong()).isEqualTo(2L);
        assertThat(itemMap.get("SIP_STP_START").path("totalAmount").decimalValue()).isEqualByComparingTo("22500.50");
        assertThat(itemMap.get("LUMPSUM_SWITCH_CHANGE").path("itemCount").asLong()).isEqualTo(1L);
        assertThat(itemMap.get("LUMPSUM_SWITCH_CHANGE").path("totalAmount").decimalValue()).isEqualByComparingTo("15000.00");

        // Verify exact verificationHistory ordering and rejected + verified + pending attempt details
        JsonNode vh = data.path("verificationHistory");
        // Index 0: mtg3 attempt 1 PENDING
        assertThat(vh.get(0).path("verificationStatus").asText()).isEqualTo("PENDING");
        assertThat(vh.get(0).path("isCurrent").asBoolean()).isTrue();
        // Index 1: mtg2 attempt 1 VERIFIED
        assertThat(vh.get(1).path("verificationStatus").asText()).isEqualTo("VERIFIED");
        assertThat(vh.get(1).path("businessItems")).hasSize(1);
        assertThat(vh.get(1).path("businessItems").get(0).path("displayName").asText()).isEqualTo("SIP STP Start");
        // Index 2: mtg1 attempt 2 VERIFIED (isCurrent=true)
        assertThat(vh.get(2).path("attemptNumber").asInt()).isEqualTo(2);
        assertThat(vh.get(2).path("isCurrent").asBoolean()).isTrue();
        assertThat(vh.get(2).path("verificationStatus").asText()).isEqualTo("VERIFIED");
        assertThat(vh.get(2).path("aloneWith").asText()).isEqualTo("SOMEONE");
        assertThat(vh.get(2).path("personName").asText()).isEqualTo("Dr. Spouse");
        assertThat(vh.get(2).path("businessItems")).hasSize(2);
        assertThat(vh.get(2).path("meetingRemarks").asText()).isEqualTo("Discussed SIP and Lumpsum allocation");
        assertThat(vh.get(2).path("nextPlanDate").asText()).isEqualTo(today.plusDays(7).toString());
        assertThat(vh.get(2).path("nextFollowupDate").asText()).isEqualTo(today.plusDays(7).toString());
        // Index 3: mtg1 attempt 1 REJECTED (historical isCurrent=false preserved!)
        assertThat(vh.get(3).path("attemptNumber").asInt()).isEqualTo(1);
        assertThat(vh.get(3).path("isCurrent").asBoolean()).isFalse();
        assertThat(vh.get(3).path("verificationStatus").asText()).isEqualTo("REJECTED");
        assertThat(vh.get(3).path("rejectionReason").asText()).isEqualTo("Missing PAN proof");
        assertThat(vh.get(3).path("investmentAmount").decimalValue()).isEqualByComparingTo("99999.00");
        assertThat(vh.get(3).path("nextFollowupDate").asText()).isEqualTo(today.plusDays(2).toString());

        // Optional date-range query parameter filters businessSummary by meeting_date cleanly
        mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", rmOwnedCrmClient.getId())
                        .param("fromDate", today.minusDays(5).toString())
                        .param("toDate", today.toString())
                        .with(user(principal(rmTl1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.businessSummary.totalEligibleVerifiedBusiness").value(12500.50))
                .andExpect(jsonPath("$.data.businessSummary.businessGeneratingMeetingCount").value(1))
                .andExpect(jsonPath("$.data.businessSummary.appliedFromDate").value(today.minusDays(5).toString()))
                .andExpect(jsonPath("$.data.businessSummary.appliedToDate").value(today.toString()))
                .andExpect(jsonPath("$.data.meetings.length()").value(3));
    }

    @Test
    @DisplayName("2. SC-owned Lead-converted client maps currentScId/Name cleanly without RM leakage and handles empty meeting/verification history")
    void test02_scOwnedClientAndEmptyHistory() throws Exception {
        mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", scOwnedConvClient.getId())
                        .with(user(principal(rmTl1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.client.clientOrigin").value("LEAD_CONVERTED"))
                .andExpect(jsonPath("$.data.assignment.currentOwnerEmployeeId").value(sc1.getId()))
                .andExpect(jsonPath("$.data.assignment.currentOwnerRole").value("SALES_COORDINATOR"))
                .andExpect(jsonPath("$.data.assignment.currentScId").value(sc1.getId()))
                .andExpect(jsonPath("$.data.assignment.currentScName").value(sc1.getFullName()))
                .andExpect(jsonPath("$.data.assignment.currentRmId").doesNotExist())
                .andExpect(jsonPath("$.data.assignment.currentRmName").doesNotExist())
                .andExpect(jsonPath("$.data.businessSummary.totalEligibleVerifiedBusiness").value(0))
                .andExpect(jsonPath("$.data.businessSummary.businessGeneratingMeetingCount").value(0))
                .andExpect(jsonPath("$.data.meetings").isEmpty())
                .andExpect(jsonPath("$.data.verificationHistory").isEmpty());

        // RM-owned client with empty meeting & verification history
        mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", rmEmptyHistoryClient.getId())
                        .with(user(principal(rmTl1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.client.clientStatus").value("INACTIVE"))
                .andExpect(jsonPath("$.data.businessSummary.totalEligibleVerifiedBusiness").value(0))
                .andExpect(jsonPath("$.data.businessSummary.investmentTypeBreakdown").isEmpty())
                .andExpect(jsonPath("$.data.businessSummary.businessItemBreakdown").isEmpty())
                .andExpect(jsonPath("$.data.meetings").isEmpty())
                .andExpect(jsonPath("$.data.verificationHistory").isEmpty());
    }

    @Test
    @DisplayName("3. Strict authorization (cross-RM_TL, RM_TL personal client, non-RM_TL roles) and 404/400 error handling")
    void test03_authorizationMissingDeletedAndValidationErrors() throws Exception {
        // Another RM_TL's client -> 403 Forbidden
        mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", otherTeamClient.getId())
                        .with(user(principal(rmTl1))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", rmOwnedCrmClient.getId())
                        .with(user(principal(rmTl2))))
                .andExpect(status().isForbidden());

        // RM_TL's own personal client excluded -> 403 Forbidden
        mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", rmTlPersonalClient.getId())
                        .with(user(principal(rmTl1))))
                .andExpect(status().isForbidden());

        // Non-RM_TL roles strictly rejected -> 403 Forbidden
        for (User nonRmTl : List.of(rm1, sc1, sm1, smTl1, bhUser)) {
            mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", rmOwnedCrmClient.getId())
                            .with(user(principal(nonRmTl))))
                    .andExpect(status().isForbidden());
        }

        // Missing & soft-deleted clients -> 404 Not Found
        mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", 999999999L)
                        .with(user(principal(rmTl1))))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", deletedClient.getId())
                        .with(user(principal(rmTl1))))
                .andExpect(status().isNotFound());

        // Invalid path ID or invalid date range -> 400 Bad Request
        mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", 0L)
                        .with(user(principal(rmTl1))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/v1/meetings/dashboard/clients/{clientId}/360", rmOwnedCrmClient.getId())
                        .param("fromDate", today.toString())
                        .param("toDate", today.minusDays(1).toString())
                        .with(user(principal(rmTl1))))
                .andExpect(status().isBadRequest());
    }
}
