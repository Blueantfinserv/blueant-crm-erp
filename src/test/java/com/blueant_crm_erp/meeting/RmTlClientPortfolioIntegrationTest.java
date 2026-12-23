package com.blueant_crm_erp.meeting;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.client.entity.ClientMeetingVerificationBusinessItem;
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
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingUpdate;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.repository.MeetingUpdateRepository;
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
import org.springframework.http.MediaType;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@DisplayName("Complete RM_TL Management Dashboard Integration Tests")
class RmTlClientPortfolioIntegrationTest {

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
    @Autowired private MeetingRepository meetingRepository;
    @Autowired private MeetingUpdateRepository meetingUpdateRepository;
    @Autowired private MeetingVerificationRepository meetingVerificationRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private ClientMeetingRepository clientMeetingRepository;
    @Autowired private ClientMeetingVerificationRepository clientMeetingVerificationRepository;
    @Autowired private ClientMeetingVerificationBusinessItemRepository businessItemRepository;

    private String tag;
    private LocalDate today;
    private Department salesDept;
    private Team defaultTeam;
    private Designation desigTl;
    private Designation desigRm;
    private Designation desigSc;
    private Designation desigSm;
    private Designation desigBh;

    private Role rmTlRole;
    private Role rmRole;
    private Role scRole;
    private Role smRole;
    private Role smTlRole;
    private Role bhRole;

    private User bhUser;
    private User rmTl1;
    private User rm1;
    private User rm2;
    private User sc1;
    private User sc2;
    private User rmInactive;
    private User scDisabled;
    private User rmDeleted;

    private User rmTl2;
    private User rm3;
    private User sc3;

    private User smTl1;
    private User sm1;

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

        tag = "RMFT" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        today = DateTimeUtil.today(applicationClock);

        salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES).orElseThrow();
        defaultTeam = teamRepository.findByTeamCodeIgnoreCase(BootstrapConstants.TEAM_ST1)
                .orElseGet(() -> teamRepository.findAll().stream().findFirst().orElseThrow());

        desigTl = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_TL).orElseThrow();
        desigRm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_RM).orElseThrow();
        desigSc = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SC).orElseThrow();
        desigSm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SM).orElseThrow();
        desigBh = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_BH).orElseThrow();

        rmTlRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RM_TL).orElseThrow();
        rmRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER).orElseThrow();
        scRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_COORDINATOR).orElseThrow();
        smRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_MANAGER).orElseThrow();
        smTlRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SM_TL).orElseThrow();
        bhRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_BUSINESS_HEAD).orElseThrow();

        bhUser = createUser("BH", bhRole, desigBh, null, Status.ACTIVE, true, false);
        rmTl1 = createUser("RMTL1", rmTlRole, desigTl, bhUser, Status.ACTIVE, true, false);
        rm1 = createUser("RM1", rmRole, desigRm, rmTl1, Status.ACTIVE, true, false);
        rm2 = createUser("RM2", rmRole, desigRm, rmTl1, Status.ACTIVE, true, false);
        sc1 = createUser("SC1", scRole, desigSc, rmTl1, Status.ACTIVE, true, false);
        sc2 = createUser("SC2", scRole, desigSc, rmTl1, Status.ACTIVE, true, false);

        rmInactive = createUser("RMINACT", rmRole, desigRm, rmTl1, Status.INACTIVE, true, false);
        scDisabled = createUser("SCDIS", scRole, desigSc, rmTl1, Status.ACTIVE, false, false);
        rmDeleted = createUser("RMDEL", rmRole, desigRm, rmTl1, Status.ACTIVE, true, true);

        rmTl2 = createUser("RMTL2", rmTlRole, desigTl, bhUser, Status.ACTIVE, true, false);
        rm3 = createUser("RM3", rmRole, desigRm, rmTl2, Status.ACTIVE, true, false);
        sc3 = createUser("SC3", scRole, desigSc, rmTl2, Status.ACTIVE, true, false);

        smTl1 = createUser("SMTL1", smTlRole, desigTl, null, Status.ACTIVE, true, false);
        sm1 = createUser("SM1", smRole, desigSm, smTl1, Status.ACTIVE, true, false);

        seedEnterpriseData();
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
                .lastName("Tester" + seq)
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

    private Lead createLead(User owner, LeadStatus status, LocalDateTime convertedAt, User convertedBy, boolean overdue) {
        seq++;
        LocalDate assignDate = overdue ? today.minusDays(25) : today;
        return leadRepository.save(Lead.builder()
                .leadCode("LDR4F-" + tag + "-" + seq)
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName("LeadClient " + tag + " " + seq)
                .mobileNumber("7" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .location("Delhi")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(status)
                .leadStage(status == LeadStatus.CONVERTED ? LeadStage.CLIENT_ONBOARDED : LeadStage.FOLLOW_UP)
                .assignedSalesPerson(owner)
                .assignmentDate(assignDate)
                .assignedAt(assignDate.atTime(9, 0))
                .convertedAt(convertedAt)
                .convertedSalesPerson(convertedBy)
                .build());
    }

    private Meeting createLeadMeeting(
            Lead lead,
            User owner,
            LocalDate date,
            MeetingStatus mStatus,
            VerificationStatus vStatus,
            boolean withUpdate) {
        seq++;
        Meeting m = meetingRepository.save(Meeting.builder()
                .meetingCode("MTG4F-" + tag + "-" + seq)
                .meetingNumber((int) seq)
                .meetingType(MeetingType.INTRO)
                .meetingTitle("Lead Meeting " + seq)
                .lead(lead)
                .assignedEmployee(owner)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(date)
                .meetingTime(LocalTime.of(10, 0))
                .meetingStatus(mStatus)
                .meetingConducted(mStatus == MeetingStatus.NOT_CONDUCTED
                        ? MeetingConductStatus.NOT_CONDUCTED
                        : MeetingConductStatus.CONDUCTED)
                .status(Status.ACTIVE)
                .aloneWith("SELF")
                .build());
        if (vStatus != null) {
            meetingVerificationRepository.save(MeetingVerification.builder()
                    .meeting(m)
                    .verificationStatus(vStatus)
                    .verifiedBy("PC_TEST")
                    .verifiedAt(date.atTime(15, 0))
                    .build());
        }
        if (withUpdate) {
            meetingUpdateRepository.save(MeetingUpdate.builder()
                    .meeting(m)
                    .updateNumber(1)
                    .meetingMode(MeetingMode.PHYSICAL)
                    .meetingDate(date)
                    .meetingTime(LocalTime.of(10, 0))
                    .meetingConducted(m.getMeetingConducted())
                    .remarks("Lead meeting update")
                    .submittedAt(date.atTime(12, 0))
                    .submittedBy(owner.getEmployeeCode())
                    .build());
        }
        return m;
    }

    private Client createClient(
            String nameTag,
            Lead lead,
            User ownerSalesPerson,
            User createdBySalesPerson,
            User bogusRelationshipManager,
            ClientStatus status,
            LocalDate nextFollowupDate,
            BigDecimal firstInvestmentIgnored,
            boolean deleted) {
        seq++;
        return clientRepository.save(Client.builder()
                .clientCode("CLN4F-" + tag + "-" + seq)
                .clientName(nameTag + "_" + tag)
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .email("client" + seq + "@test.local")
                .location("Pune")
                .lead(lead)
                .clientStatus(status)
                .salesPerson(ownerSalesPerson)
                .createdBySalesPerson(createdBySalesPerson)
                .relationshipManager(bogusRelationshipManager)
                .firstInvestmentAmount(firstInvestmentIgnored)
                .nextFollowupDate(nextFollowupDate)
                .assignmentDate(today)
                .assignedAt(today.atTime(10, 0))
                .clientSince(today)
                .deleted(deleted)
                .build());
    }

    private ClientMeeting createClientMeeting(
            Client client,
            User assignedEmployee,
            int number,
            LocalDate meetingDate,
            MeetingStatus mStatus,
            boolean deleted) {
        return createClientMeetingWithMode(client, assignedEmployee, number, meetingDate, mStatus, MeetingMode.PHYSICAL, deleted);
    }

    private ClientMeeting createClientMeetingWithMode(
            Client client,
            User assignedEmployee,
            int number,
            LocalDate meetingDate,
            MeetingStatus mStatus,
            MeetingMode mode,
            boolean deleted) {
        seq++;
        return clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("BA-CLM-" + tag + "-" + seq)
                .meetingNumber(number)
                .client(client)
                .assignedEmployee(assignedEmployee)
                .meetingMode(mode)
                .meetingDate(meetingDate)
                .meetingTime(LocalTime.of(11, 30))
                .meetingStatus(mStatus)
                .meetingConducted(mStatus == MeetingStatus.COMPLETED
                        ? MeetingConductStatus.CONDUCTED
                        : MeetingConductStatus.NOT_CONDUCTED)
                .verifiedByPc(false)
                .deleted(deleted)
                .build());
    }

    private ClientMeetingVerification addVerification(
            ClientMeeting meeting,
            int attempt,
            boolean isCurrent,
            VerificationStatus status,
            String businessGenerated,
            BigDecimal investmentAmount,
            boolean deleted) {
        return clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(meeting)
                .attemptNumber(attempt)
                .isCurrent(isCurrent)
                .verificationStatus(status)
                .businessGenerated(businessGenerated)
                .investmentAmount(investmentAmount)
                .verifiedBy("PC_TEST")
                .verifiedAt(today.atTime(16, 0))
                .remarks("Attempt " + attempt)
                .deleted(deleted)
                .build());
    }

    private void seedEnterpriseData() {
        LocalDate lastMonthDay = today.minusMonths(1).withDayOfMonth(10);

        // CRITICAL: RM_TL own client + meeting + verified business MUST NEVER appear in client/executive summary
        Client rmTlOwn = createClient("RMTL_OWN_EXCLUDED", null, rmTl1, rmTl1, null,
                ClientStatus.ACTIVE, today.plusDays(1), BigDecimal.valueOf(999999), false);
        ClientMeeting rmTlClientMtg = createClientMeeting(rmTlOwn, rmTl1, 1, today, MeetingStatus.COMPLETED, false);
        addVerification(rmTlClientMtg, 1, true, VerificationStatus.VERIFIED, "YES", BigDecimal.valueOf(500000), false);

        // --- LEADS & LEAD MEETINGS ---
        // RM1 leads: 1 NEW (pending), 1 FOLLOW_UP_PENDING (overdue), 1 MEETING_SCHEDULED (pending), 1 CONVERTED
        // Plus 1 lead meeting completed (today) + update, 1 lead meeting not conducted (last month)
        Lead rm1LNew = createLead(rm1, LeadStatus.NEW, null, null, false);
        Lead rm1LOverdue = createLead(rm1, LeadStatus.FOLLOW_UP_PENDING, null, null, true);
        Lead rm1LSched = createLead(rm1, LeadStatus.MEETING_SCHEDULED, null, null, false);
        createLead(rm1, LeadStatus.CONVERTED, today.atTime(11, 0), rm1, false);
        createLeadMeeting(rm1LNew, rm1, today, MeetingStatus.COMPLETED, VerificationStatus.VERIFIED, true);
        createLeadMeeting(rm1LSched, rm1, lastMonthDay, MeetingStatus.NOT_CONDUCTED, null, false);

        // RM2 leads: 1 CONTACTED (calling, pending)
        createLead(rm2, LeadStatus.CONTACTED, null, null, false);

        // SC1 leads: 1 ASSIGNED (calling, pending), 1 CONVERTED -> total assigned SC1 = 2, convRate = 50.0%
        Lead sc1LAssigned = createLead(sc1, LeadStatus.ASSIGNED, null, null, false);
        createLead(sc1, LeadStatus.CONVERTED, today.atTime(12, 0), sc1, false);
        createLeadMeeting(sc1LAssigned, sc1, today, MeetingStatus.COMPLETED, VerificationStatus.PENDING, true);

        // --- CLIENTS, CLIENT FOLLOW-UPS, CLIENT MEETINGS & BUSINESS GENERATED ---
        // RM1: 2 CRM-assigned (1 ACTIVE w/ upcoming followup, 1 INACTIVE w/ past date ignored as non-active) + 1 Lead-converted reassigned SM1 -> RM1 (ACTIVE w/ overdue followup)
        Client rm1CrmActive = createClient("RM1_CRM_Active", null, rm1, rm1, rmTl1,
                ClientStatus.ACTIVE, today.plusDays(5), BigDecimal.valueOf(77777), false);
        createClient("RM1_CRM_Inactive", null, rm1, rm1, null,
                ClientStatus.INACTIVE, today.minusDays(10), null, false);
        Lead smConvertedLead = createConvertedLeadLike(sm1);
        Client rm1ConvReassigned = createClient("RM1_Conv_Reassigned", smConvertedLead, rm1, sm1, rm3,
                ClientStatus.ACTIVE, today.minusDays(3), null, false);
        // Deleted client under RM1 -> excluded
        Client rm1Deleted = createClient("RM1_Deleted", null, rm1, rm1, null,
                ClientStatus.ACTIVE, today.plusDays(2), null, true);
        ClientMeeting rm1DelM = createClientMeeting(rm1Deleted, rm1, 1, today, MeetingStatus.COMPLETED, false);
        addVerification(rm1DelM, 1, true, VerificationStatus.VERIFIED, "YES", BigDecimal.valueOf(88888), false);

        // RM1 client meetings:
        // M1 (today): attempt 1 REJECTED 99999 -> attempt 2 VERIFIED YES 25,000.00 (2 itemized items)
        ClientMeeting rm1M1 = createClientMeeting(rm1CrmActive, rm1, 1, today, MeetingStatus.COMPLETED, false);
        addVerification(rm1M1, 1, false, VerificationStatus.REJECTED, "YES", BigDecimal.valueOf(99999), false);
        ClientMeetingVerification rm1M1Current = addVerification(rm1M1, 2, true, VerificationStatus.VERIFIED, "YES", BigDecimal.valueOf(25000), false);
        businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                .verification(rm1M1Current).businessType("SIP_STP_START").amount(BigDecimal.valueOf(10000)).createdBy("PC_TEST").build());
        businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                .verification(rm1M1Current).businessType("LUMPSUM_SWITCH_CHANGE").amount(BigDecimal.valueOf(15000)).createdBy("PC_TEST").build());
        // M2 (today): SCHEDULED -> pendingClientMeetings + scheduledClientMeetings
        createClientMeeting(rm1ConvReassigned, rm1, 1, today, MeetingStatus.SCHEDULED, false);
        // M3 (lastMonthDay): COMPLETED + PENDING verification -> NOT counted in business (even with investmentAmount set!)
        ClientMeeting rm1M3 = createClientMeeting(rm1CrmActive, rm1, 2, lastMonthDay, MeetingStatus.COMPLETED, false);
        addVerification(rm1M3, 1, true, VerificationStatus.PENDING, "YES", BigDecimal.valueOf(40000), false);

        // RM2: 1 Lead-converted SUSPENDED client, 1 meeting lastMonth verified YES 50,000.00
        Client rm2Conv = createClient("RM2_Conv_Susp", createConvertedLeadLike(rm2), rm2, rm2, null,
                ClientStatus.SUSPENDED, today.plusDays(1), null, false);
        ClientMeeting rm2M1 = createClientMeeting(rm2Conv, rm2, 1, lastMonthDay, MeetingStatus.COMPLETED, false);
        addVerification(rm2M1, 1, true, VerificationStatus.VERIFIED, "YES", BigDecimal.valueOf(50000), false);

        // SC1: 1 CRM-assigned ACTIVE (upcoming followup, today itemized fallback 12,500.50) + 1 Lead-converted ACTIVE (NOT_CONDUCTED, CLARIFICATION)
        Client sc1Crm = createClient("SC1_CRM_Active", null, sc1, sc1, rm3,
                ClientStatus.ACTIVE, today, null, false);
        Client sc1Conv = createClient("SC1_Conv_Active", createConvertedLeadLike(sc1), sc1, sc1, null,
                ClientStatus.ACTIVE, null, null, false);
        ClientMeeting sc1M1 = createClientMeeting(sc1Crm, sc1, 1, today, MeetingStatus.COMPLETED, false);
        ClientMeetingVerification sc1M1Verif = addVerification(sc1M1, 1, true, VerificationStatus.VERIFIED, "YES", null, false);
        businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                .verification(sc1M1Verif).businessType("LUMP_SUM").amount(new BigDecimal("12500.50")).createdBy("PC_TEST").build());
        ClientMeeting sc1M2 = createClientMeeting(sc1Conv, sc1, 1, today, MeetingStatus.NOT_CONDUCTED, false);
        addVerification(sc1M2, 1, true, VerificationStatus.CLARIFICATION, "YES", BigDecimal.valueOf(30000), false);

        // Cross-team & inactive/disabled/deleted rep records -> all excluded
        Client otherClient = createClient("RM3_Other", null, rm3, rm3, null, ClientStatus.ACTIVE, today, null, false);
        ClientMeeting otherM = createClientMeeting(otherClient, rm3, 1, today, MeetingStatus.COMPLETED, false);
        addVerification(otherM, 1, true, VerificationStatus.VERIFIED, "YES", BigDecimal.valueOf(123456), false);

        createClient("Inact_C", null, rmInactive, rmInactive, null, ClientStatus.ACTIVE, today, null, false);
        createClient("Dis_C", null, scDisabled, scDisabled, null, ClientStatus.ACTIVE, today, null, false);
        createClient("Del_C", null, rmDeleted, rmDeleted, null, ClientStatus.ACTIVE, today, null, false);
    }

    private Lead createConvertedLeadLike(User convertedBy) {
        return createLead(convertedBy, LeadStatus.CONVERTED, today.minusDays(5).atTime(15, 0), convertedBy, false);
    }

    private UserDetails principal(User u) {
        return customUserDetailsService.loadUserByUsername(u.getEmployeeCode());
    }

    @Test
    @DisplayName("1. RM_TL /summary, /member-performance, and /team-performance cover complete leads, clients, lead/client meetings, business generated, follow-ups, trends, and client business breakdown")
    void test01_completeExecutiveSummaryAndTeamReconciliation() throws Exception {
        // RM Team clients: rm1(3: 2 CRM, 1 Conv) + rm2(1: 0 CRM, 1 Conv) = 4 total, 2 CRM, 2 Conv, 2 ACTIVE, 1 INACTIVE, 1 SUSPENDED
        // SC Team clients: sc1(2: 1 CRM, 1 Conv; both ACTIVE) + sc2(0) = 2 total, 1 CRM, 1 Conv, 2 ACTIVE
        // Combined RM+SC clients: 6 total, 3 CRM, 3 Conv, 4 ACTIVE, 1 INACTIVE, 1 SUSPENDED
        // Client meetings RM(4: 1 SCHED, 3 COMP, 1 PEND_V, 2 VERIF -> 1 on rm1, 1 on rm2, 0 REJ) + SC(2: 1 COMP, 1 NOT_COND, 1 VERIF, 1 CLARIF) = 6 total, 4 completed
        // Business generated: RM = 25000.00 (today) + 50000.00 (lastMonth) = 75000.00; SC = 12500.50 (today); Combined = 87500.50
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.activeRmCount").value(2))
                .andExpect(jsonPath("$.data.executiveSummary.activeScCount").value(2))
                // Leads & Lead Meetings across RM + SC
                .andExpect(jsonPath("$.data.executiveSummary.totalLeads").value(5)) // rm1(3 active) + rm2(1) + sc1(1 active); converted leads excluded from active prospects
                .andExpect(jsonPath("$.data.executiveSummary.totalAssignedLeads").value(9)) // rm1(4) + rm2(2) + sc1(3)
                .andExpect(jsonPath("$.data.executiveSummary.totalLeadMeetings").value(3)) // rm1(2) + sc1(1)
                .andExpect(jsonPath("$.data.executiveSummary.completedLeadMeetings").value(2))
                .andExpect(jsonPath("$.data.executiveSummary.notConductedLeadMeetings").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.leadMeetingUpdates").value(2))
                // Clients & Follow-ups across RM + SC (RM_TL own client MUST be excluded)
                .andExpect(jsonPath("$.data.executiveSummary.totalClients").value(6))
                .andExpect(jsonPath("$.data.executiveSummary.crmAssignedClients").value(3))
                .andExpect(jsonPath("$.data.executiveSummary.leadConvertedClients").value(3))
                .andExpect(jsonPath("$.data.executiveSummary.activeClients").value(4))
                .andExpect(jsonPath("$.data.executiveSummary.inactiveClients").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.suspendedClients").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.pendingLeadFollowups").value(4))
                .andExpect(jsonPath("$.data.executiveSummary.overdueLeadFollowups").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.pendingClientFollowups").value(2)) // rm1CrmActive + sc1Crm (susp/inactive ignored)
                .andExpect(jsonPath("$.data.executiveSummary.overdueClientFollowups").value(1)) // rm1ConvReassigned
                // Client Meetings & Verification
                .andExpect(jsonPath("$.data.executiveSummary.totalClientMeetings").value(6))
                .andExpect(jsonPath("$.data.executiveSummary.scheduledClientMeetings").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.completedClientMeetings").value(4))
                .andExpect(jsonPath("$.data.executiveSummary.notConductedClientMeetings").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.pendingClientMeetings").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.pendingVerificationClientMeetings").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.verifiedClientMeetings").value(3))
                .andExpect(jsonPath("$.data.executiveSummary.rejectedClientMeetings").value(0))
                .andExpect(jsonPath("$.data.executiveSummary.clarificationClientMeetings").value(1))
                // Business Generated (Total + Date windows)
                .andExpect(jsonPath("$.data.executiveSummary.totalBusinessGenerated").value(87500.50))
                .andExpect(jsonPath("$.data.executiveSummary.businessGeneratedToday").value(37500.50))
                .andExpect(jsonPath("$.data.executiveSummary.businessGeneratedLastMonth").value(50000.00))
                // Role group cards & trends
                .andExpect(jsonPath("$.data.rmTeamClientMetrics.clientMeetingMonthlyTrend.length()").value(4))
                .andExpect(jsonPath("$.data.rmTeamClientMetrics.businessGeneratedMonthlyTrend.length()").value(4))
                .andExpect(jsonPath("$.data.scTeamClientMetrics.totalBusinessGenerated").value(12500.50))
                .andExpect(jsonPath("$.data.combinedTeamClientMetrics.totalBusinessGenerated").value(87500.50));

        // Verify /member-performance per RM & SC + SC1 conversion rate & pipeline breakdown
        MvcResult memberRes = mockMvc.perform(post("/v1/meetings/dashboard/member-performance")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(5))
                .andReturn();

        JsonNode members = objectMapper.readTree(memberRes.getResponse().getContentAsString()).path("data");
        Map<String, JsonNode> byCode = new LinkedHashMap<>();
        for (JsonNode m : members) {
            byCode.put(m.path("employeeCode").asText(), m);
        }
        assertThat(byCode.get(rmTl1.getEmployeeCode()).has("clientMetrics")).isFalse();

        JsonNode rm1Cm = byCode.get(rm1.getEmployeeCode()).path("clientMetrics");
        assertThat(rm1Cm.path("totalClients").asLong()).isEqualTo(3L);
        assertThat(rm1Cm.path("crmAssignedClients").asLong()).isEqualTo(2L);
        assertThat(rm1Cm.path("convertedClients").asLong()).isEqualTo(1L);
        assertThat(rm1Cm.path("totalClientMeetings").asLong()).isEqualTo(3L);
        assertThat(rm1Cm.path("completedClientMeetings").asLong()).isEqualTo(2L);
        assertThat(rm1Cm.path("totalBusinessGenerated").decimalValue()).isEqualByComparingTo("25000.00");
        assertThat(rm1Cm.path("newLeads").asLong()).isEqualTo(1L);
        assertThat(rm1Cm.path("followupPendingLeads").asLong()).isEqualTo(1L);
        assertThat(rm1Cm.path("meetingScheduledLeads").asLong()).isEqualTo(1L);
        assertThat(rm1Cm.path("leadMeetingUpdates").asLong()).isEqualTo(1L);

        JsonNode sc1Cm = byCode.get(sc1.getEmployeeCode()).path("clientMetrics");
        assertThat(sc1Cm.path("callingLeads").asLong()).isEqualTo(1L);
        assertThat(sc1Cm.path("totalBusinessGenerated").decimalValue()).isEqualByComparingTo("12500.50");

        // Verify /team-performance RM Section, SC Section, Combined Summary & Client-wise Business Details
        MvcResult teamRes = mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].ownPerformance.clientMetrics").doesNotExist())
                .andExpect(jsonPath("$.data[0].rmMembers.length()").value(2))
                .andExpect(jsonPath("$.data[0].scMembers.length()").value(2))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails.length()").value(3)) // rm2(50k), rm1CrmActive(25k), sc1Crm(12500.50)
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[0].totalBusinessGenerated").value(50000.00))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[1].totalBusinessGenerated").value(25000.00))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[2].totalBusinessGenerated").value(12500.50))
                .andReturn();

        JsonNode teamNode = objectMapper.readTree(teamRes.getResponse().getContentAsString()).path("data").get(0);
        // Client-wise business sums to combined team business generated
        BigDecimal clientWiseBizSum = BigDecimal.ZERO;
        for (JsonNode item : teamNode.path("clientBusinessDetails")) {
            clientWiseBizSum = clientWiseBizSum.add(item.path("totalBusinessGenerated").decimalValue());
        }
        assertThat(clientWiseBizSum).isEqualByComparingTo(
                teamNode.path("combinedTeamClientMetrics").path("totalBusinessGenerated").decimalValue());
    }

    @Test
    @DisplayName("2. Date filter (fromDate/toDate), RM/SC narrowing, cross-RM_TL 403 isolation, and SM_TL JSON invariance")
    void test02_dateFilteringIsolationAndBackwardCompat() throws Exception {
        // Date filter = today only excludes lastMonth 50,000.00 verified client meeting from rm2
        MeetingDashboardRequest todayOnly = MeetingDashboardRequest.builder()
                .fromDate(today)
                .toDate(today)
                .build();
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(todayOnly)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.totalClients").value(6)) // current portfolio stays 6
                .andExpect(jsonPath("$.data.executiveSummary.totalClientMeetings").value(4)) // today's 4 client meetings
                .andExpect(jsonPath("$.data.executiveSummary.totalBusinessGenerated").value(37500.50))
                .andExpect(jsonPath("$.data.executiveSummary.totalLeadMeetings").value(2));

        // Filter to RM2 only
        MeetingDashboardRequest rm2Only = MeetingDashboardRequest.builder().rmEmployeeId(rm2.getId()).build();
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rm2Only)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.activeRmCount").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.activeScCount").value(0))
                .andExpect(jsonPath("$.data.executiveSummary.totalBusinessGenerated").value(50000.00));

        // Cross-RM_TL & role-mismatch rejection (403)
        for (MeetingDashboardRequest forbidden : List.of(
                MeetingDashboardRequest.builder().rmEmployeeId(rm3.getId()).build(),
                MeetingDashboardRequest.builder().scEmployeeId(sc3.getId()).build(),
                MeetingDashboardRequest.builder().rmEmployeeId(sc1.getId()).build(),
                MeetingDashboardRequest.builder().scEmployeeId(rm1.getId()).build()
        )) {
            mockMvc.perform(post("/v1/meetings/dashboard/summary")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(forbidden)))
                    .andExpect(status().isForbidden());
        }

        // Unrelated SM_TL contract does not expose RM_TL fields
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(smTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary").doesNotExist())
                .andExpect(jsonPath("$.data.rmTeamClientMetrics").doesNotExist())
                .andExpect(jsonPath("$.data.scTeamClientMetrics").doesNotExist())
                .andExpect(jsonPath("$.data.combinedTeamClientMetrics").doesNotExist());

        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(smTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].clientBusinessDetails").doesNotExist());
    }

    @Test
    @DisplayName("3. Bounded SQL query count without N+1 across /summary and /team-performance")
    void test03_queryCountBounded() throws Exception {
        UserDetails tlPrincipal = principal(rmTl1);
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);

        stats.clear();
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(tlPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        assertThat(stats.getCollectionFetchCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(6L);

        stats.clear();
        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(tlPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        assertThat(stats.getCollectionFetchCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(6L);
    }

    @Test
    @DisplayName("4. Lifetime lead conversions include previous-month conversions while monthly counters stay monthly-scoped, and leadConversionRate rounds accurately")
    void test04_lifetimeLeadConversionsPreviousMonthAndRateReconciliation() throws Exception {
        // Seed includes 9 assigned leads (rm1:4, rm2:2, sc1:3) and 4 CONVERTED leads (all owner == converter).
        // Add 1 conversion on rm2 from 2 months ago -> lifetime conversions = 5, assigned leads = 10.
        LocalDateTime twoMonthsAgo = today.minusMonths(2).withDayOfMonth(15).atTime(14, 0);
        createLead(rm2, LeadStatus.CONVERTED, twoMonthsAgo, rm2, false);
        // Add 1 lead assigned to rm1 whose conversion was performed by sm1 (outside RM+SC) to verify attribution difference:
        // convertedStatusLeads = 6 (owned by rm1), totalAssignedLeads = 11 -> rate = 6/11 = 54.55%,
        // while totalLeadConversions (attributed by converted_sales_person_id in RM+SC) = 5.
        createLead(rm1, LeadStatus.CONVERTED, today.minusDays(1).atTime(10, 0), sm1, false);
        entityManager.flush();
        entityManager.clear();

        MvcResult res = mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.totalAssignedLeads").value(11))
                .andExpect(jsonPath("$.data.executiveSummary.convertedStatusLeads").value(6))
                .andExpect(jsonPath("$.data.executiveSummary.totalLeadConversions").value(5))
                .andExpect(jsonPath("$.data.executiveSummary.leadConversionRate").value(54.55))
                .andExpect(jsonPath("$.data.rmTeamClientMetrics.totalLeadConversions").value(3))
                .andExpect(jsonPath("$.data.scTeamClientMetrics.totalLeadConversions").value(2))
                .andExpect(jsonPath("$.data.combinedTeamClientMetrics.totalLeadConversions").value(5))
                .andReturn();

        JsonNode data = objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
        long rmMonthlyConv = data.path("rmTeamMetrics").path("dashboardMetrics").path("conversions").path("thisMonth").asLong();
        long rmLifetimeConv = data.path("rmTeamClientMetrics").path("totalLeadConversions").asLong();
        assertThat(rmLifetimeConv).isEqualTo(3L);
        assertThat(rmMonthlyConv).isLessThan(rmLifetimeConv);
    }

    @Test
    @DisplayName("5. Current REJECTED verification excluded from business; RESCHEDULED/CANCELLED/NO_SHOW client meetings and WORK_IN_PROGRESS/DOCUMENT_PENDING/ON_HOLD/MEETING_COMPLETED leads counted")
    void test05_rejectedVerificationAndFullMeetingAndLeadStatuses() throws Exception {
        Client sc2Crm = createClient("SC2_CRM", null, sc2, sc2, null, ClientStatus.ACTIVE, null, null, false);
        ClientMeeting rejectedCurrentMtg = createClientMeetingWithMode(
                sc2Crm, sc2, 1, today, MeetingStatus.COMPLETED, MeetingMode.PHYSICAL, false);
        addVerification(rejectedCurrentMtg, 1, true, VerificationStatus.REJECTED, "YES", BigDecimal.valueOf(77777), false);

        createClientMeetingWithMode(sc2Crm, sc2, 2, today, MeetingStatus.RESCHEDULED, MeetingMode.PHYSICAL, false);
        createClientMeetingWithMode(sc2Crm, sc2, 3, today, MeetingStatus.CANCELLED, MeetingMode.PHYSICAL, false);
        createClientMeetingWithMode(sc2Crm, sc2, 4, today, MeetingStatus.NO_SHOW, MeetingMode.PHYSICAL, false);

        createLead(sc2, LeadStatus.WORK_IN_PROGRESS, null, null, false);
        createLead(sc2, LeadStatus.DOCUMENT_PENDING, null, null, false);
        createLead(sc2, LeadStatus.ON_HOLD, null, null, false);
        createLead(sc2, LeadStatus.MEETING_COMPLETED, null, null, false);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.rejectedClientMeetings").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.totalBusinessGenerated").value(87500.50))
                .andExpect(jsonPath("$.data.combinedTeamClientMetrics.rescheduledClientMeetings").value(1))
                .andExpect(jsonPath("$.data.combinedTeamClientMetrics.cancelledClientMeetings").value(1))
                .andExpect(jsonPath("$.data.combinedTeamClientMetrics.noShowClientMeetings").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.pendingClientMeetings").value(2))
                .andExpect(jsonPath("$.data.executiveSummary.meetingCompletedLeads").value(1))
                .andExpect(jsonPath("$.data.scTeamClientMetrics.rescheduledClientMeetings").value(1))
                .andExpect(jsonPath("$.data.scTeamClientMetrics.cancelledClientMeetings").value(1))
                .andExpect(jsonPath("$.data.scTeamClientMetrics.noShowClientMeetings").value(1))
                .andExpect(jsonPath("$.data.scTeamClientMetrics.activeWorkingLeads").value(3))
                .andExpect(jsonPath("$.data.scTeamClientMetrics.meetingCompletedLeads").value(1));
    }

    @Test
    @DisplayName("6. CRM-assigned client reassignment updates attribution across RM/SCs and across RM_TL hierarchies without duplication")
    void test06_clientReassignmentAndCrossTeamIsolation() throws Exception {
        Client reassigned = createClient("CRM_Reassign", null, rm2, rm2, null, ClientStatus.ACTIVE, null, null, false);
        ClientMeeting mtg = createClientMeetingWithMode(reassigned, rm2, 1, today, MeetingStatus.COMPLETED, MeetingMode.PHYSICAL, false);
        addVerification(mtg, 1, true, VerificationStatus.VERIFIED, "YES", BigDecimal.valueOf(10000), false);
        entityManager.flush();
        entityManager.clear();

        // Intra-team reassignment: rm2 -> rm1
        Client reload = clientRepository.findById(reassigned.getId()).orElseThrow();
        reload.setSalesPerson(rm1);
        clientRepository.saveAndFlush(reload);
        entityManager.clear();

        MvcResult memberRes = mockMvc.perform(post("/v1/meetings/dashboard/member-performance")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        Map<String, JsonNode> byCode = new LinkedHashMap<>();
        for (JsonNode m : objectMapper.readTree(memberRes.getResponse().getContentAsString()).path("data")) {
            byCode.put(m.path("employeeCode").asText(), m);
        }
        assertThat(byCode.get(rm2.getEmployeeCode()).path("clientMetrics").path("totalClients").asLong()).isEqualTo(1L);
        assertThat(byCode.get(rm2.getEmployeeCode()).path("clientMetrics").path("totalBusinessGenerated").decimalValue())
                .isEqualByComparingTo("50000.00");
        assertThat(byCode.get(rm1.getEmployeeCode()).path("clientMetrics").path("totalClients").asLong()).isEqualTo(4L);
        assertThat(byCode.get(rm1.getEmployeeCode()).path("clientMetrics").path("totalBusinessGenerated").decimalValue())
                .isEqualByComparingTo("35000.00");

        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.totalClients").value(7))
                .andExpect(jsonPath("$.data.executiveSummary.crmAssignedClients").value(4))
                .andExpect(jsonPath("$.data.executiveSummary.totalBusinessGenerated").value(97500.50));

        // Cross-RM_TL reassignment: rm1 -> rm3 (moves client and business out of rmTl1 into rmTl2)
        reload = clientRepository.findById(reassigned.getId()).orElseThrow();
        reload.setSalesPerson(rm3);
        clientRepository.saveAndFlush(reload);
        entityManager.clear();

        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.totalClients").value(6))
                .andExpect(jsonPath("$.data.executiveSummary.crmAssignedClients").value(3))
                .andExpect(jsonPath("$.data.executiveSummary.totalBusinessGenerated").value(87500.50));

        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl2)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.totalClients").value(2))
                .andExpect(jsonPath("$.data.executiveSummary.crmAssignedClients").value(2))
                .andExpect(jsonPath("$.data.executiveSummary.totalBusinessGenerated").value(133456.00));

        MeetingDashboardRequest rm1Cross = MeetingDashboardRequest.builder().rmEmployeeId(rm1.getId()).build();
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl2)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rm1Cross)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("7. meetingModes and date filtering on /team-performance filter client meetings, business totals, monthly trends, and clientBusinessDetails")
    void test07_teamPerformanceModeAndDateFiltering() throws Exception {
        Client sc2Online = createClient("SC2_Online", null, sc2, sc2, null, ClientStatus.ACTIVE, null, null, false);
        ClientMeeting onlineVerified = createClientMeetingWithMode(
                sc2Online, sc2, 1, today, MeetingStatus.COMPLETED, MeetingMode.ONLINE, false);
        addVerification(onlineVerified, 1, true, VerificationStatus.VERIFIED, "YES", BigDecimal.valueOf(5000), false);
        createClientMeetingWithMode(sc2Online, sc2, 2, today, MeetingStatus.SCHEDULED, MeetingMode.ONLINE, false);
        entityManager.flush();
        entityManager.clear();

        MeetingDashboardRequest onlineOnly = MeetingDashboardRequest.builder()
                .meetingModes(List.of(MeetingMode.ONLINE))
                .build();

        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(onlineOnly)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.totalClientMeetings").value(2))
                .andExpect(jsonPath("$.data.executiveSummary.scheduledClientMeetings").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.completedClientMeetings").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.verifiedClientMeetings").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.totalBusinessGenerated").value(5000.00))
                .andExpect(jsonPath("$.data.executiveSummary.businessGeneratedToday").value(5000.00))
                .andExpect(jsonPath("$.data.executiveSummary.businessGeneratedLastMonth").value(0));

        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(onlineOnly)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].combinedTeamClientMetrics.totalClientMeetings").value(2))
                .andExpect(jsonPath("$.data[0].combinedTeamClientMetrics.verifiedClientMeetings").value(1))
                .andExpect(jsonPath("$.data[0].combinedTeamClientMetrics.totalBusinessGenerated").value(5000.00))
                .andExpect(jsonPath("$.data[0].combinedTeamClientMetrics.businessGeneratedToday").value(5000.00))
                .andExpect(jsonPath("$.data[0].combinedTeamClientMetrics.businessGeneratedLastMonth").value(0))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails.length()").value(1))
                .andExpect(jsonPath("$.data[0].clientBusinessDetailsTotalCount").value(1))
                .andExpect(jsonPath("$.data[0].clientBusinessDetailsTruncated").value(false))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[0].clientId").value(sc2Online.getId()))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[0].totalBusinessGenerated").value(5000.00));

        MeetingDashboardRequest todayOnly = MeetingDashboardRequest.builder()
                .fromDate(today)
                .toDate(today)
                .build();

        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(todayOnly)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].combinedTeamClientMetrics.totalBusinessGenerated").value(42500.50))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails.length()").value(3))
                .andExpect(jsonPath("$.data[0].clientBusinessDetailsTotalCount").value(3))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[0].totalBusinessGenerated").value(25000.00))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[1].totalBusinessGenerated").value(12500.50))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[2].totalBusinessGenerated").value(5000.00));
    }

    @Test
    @DisplayName("8. clientBusinessDetails is bounded with deterministic total_biz DESC, client_id DESC ordering and validates clientBusinessLimit")
    void test08_clientBusinessDetailsBoundedWithDeterministicTieBreaker() throws Exception {
        // Seed already has 3 verified business clients: 50000 (rm2), 25000 (rm1), 12500.50 (sc1).
        // Add a 4th client with tied 25000.00 -> must sort before the older 25000.00 client via client_id DESC.
        Client tiedHigherId = createClient("SC2_TiedBiz", null, sc2, sc2, null, ClientStatus.ACTIVE, null, null, false);
        ClientMeeting tiedMtg = createClientMeetingWithMode(
                tiedHigherId, sc2, 1, today, MeetingStatus.COMPLETED, MeetingMode.PHYSICAL, false);
        addVerification(tiedMtg, 1, true, VerificationStatus.VERIFIED, "YES", BigDecimal.valueOf(25000), false);
        entityManager.flush();
        entityManager.clear();

        MeetingDashboardRequest limited = MeetingDashboardRequest.builder()
                .clientBusinessLimit(2)
                .build();

        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(limited)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].clientBusinessDetails.length()").value(2))
                .andExpect(jsonPath("$.data[0].clientBusinessDetailsTotalCount").value(4))
                .andExpect(jsonPath("$.data[0].clientBusinessDetailsLimit").value(2))
                .andExpect(jsonPath("$.data[0].clientBusinessDetailsTruncated").value(true))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[0].totalBusinessGenerated").value(50000.00))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[1].clientId").value(tiedHigherId.getId()))
                .andExpect(jsonPath("$.data[0].clientBusinessDetails[1].totalBusinessGenerated").value(25000.00));

        // Validation boundary: 0 and 101 must fail with 400 Bad Request
        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientBusinessLimit\":0}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientBusinessLimit\":101}"))
                .andExpect(status().isBadRequest());
    }
}
