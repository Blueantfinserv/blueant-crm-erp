package com.blueant_crm_erp.meeting;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.lead.enums.DuplicateLeadStatus;
import com.blueant_crm_erp.lead.enums.LeadPriority;
import com.blueant_crm_erp.lead.enums.LeadSource;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.lead.enums.LeadType;
import com.blueant_crm_erp.lead.repository.LeadRepository;
import com.blueant_crm_erp.meeting.dto.request.ConversionDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest.TaskScope;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest.ProspectBucket;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.repository.MeetingVerificationRepository;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.role.repository.RolePermissionRepository;
import com.blueant_crm_erp.role.repository.RoleRepository;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import com.blueant_crm_erp.user.dto.request.CreateUserRequest;
import com.blueant_crm_erp.user.dto.request.UpdateUserRequest;
import com.blueant_crm_erp.user.dto.response.UserResponse;
import com.blueant_crm_erp.user.entity.Department;
import com.blueant_crm_erp.user.entity.Designation;
import com.blueant_crm_erp.user.entity.Team;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.DepartmentRepository;
import com.blueant_crm_erp.user.repository.DesignationRepository;
import com.blueant_crm_erp.user.repository.TeamRepository;
import com.blueant_crm_erp.user.repository.UserRepository;
import com.blueant_crm_erp.user.service.UserService;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
@DisplayName("RM + SC -> RM_TL Dashboard Hierarchy Integration Tests")
class RmTlHierarchyDashboardIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private Clock applicationClock;
    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @PersistenceContext private EntityManager entityManager;

    @Autowired private UserDetailsService customUserDetailsService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserService userService;

    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private RolePermissionRepository rolePermissionRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DesignationRepository designationRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private LeadRepository leadRepository;
    @Autowired private MeetingRepository meetingRepository;
    @Autowired private MeetingVerificationRepository meetingVerificationRepository;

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

    // Team 1 under RM_TL_1: RM_TL_1 (own) -> {RM_1, RM_2, SC_1, SC_2} + ineligible inactive/disabled/deleted
    private User rmTl1;
    private User rm1;
    private User rm2;
    private User sc1;
    private User sc2;
    private User rmInactive;
    private User scDisabled;
    private User rmDeleted;

    // Team 2 under RM_TL_2 (isolated) -> {RM_3, SC_3}
    private User rmTl2;
    private User rm3;
    private User sc3;

    // Empty RM_TL + SM_TL regression fixtures
    private User emptyRmTl;
    private User smTl1;
    private User sm1;
    private User bhUser;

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

        tag = "RMTL" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        today = DateTimeUtil.today(applicationClock);

        salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES)
                .orElseThrow(() -> new IllegalStateException("SALES department missing"));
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

        bhUser = createUser("BH", bhRole, desigBh, null, Status.ACTIVE, true, false, false);

        // RM_TL Team 1
        rmTl1 = createUser("RMTL1", rmTlRole, desigTl, bhUser, Status.ACTIVE, true, false, false);
        rm1 = createUser("RM1", rmRole, desigRm, rmTl1, Status.ACTIVE, true, false, false);
        rm2 = createUser("RM2", rmRole, desigRm, rmTl1, Status.ACTIVE, true, false, false);
        sc1 = createUser("SC1", scRole, desigSc, rmTl1, Status.ACTIVE, true, false, false);
        sc2 = createUser("SC2", scRole, desigSc, rmTl1, Status.ACTIVE, true, false, false);

        // Ineligible direct reportees (must be excluded from RM_TL team scope)
        rmInactive = createUser("RMINACT", rmRole, desigRm, rmTl1, Status.INACTIVE, true, false, false);
        scDisabled = createUser("SCDIS", scRole, desigSc, rmTl1, Status.ACTIVE, false, false, false);
        rmDeleted = createUser("RMDEL", rmRole, desigRm, rmTl1, Status.ACTIVE, true, false, true);

        // Isolated RM_TL Team 2
        rmTl2 = createUser("RMTL2", rmTlRole, desigTl, bhUser, Status.ACTIVE, true, false, false);
        rm3 = createUser("RM3", rmRole, desigRm, rmTl2, Status.ACTIVE, true, false, false);
        sc3 = createUser("SC3", scRole, desigSc, rmTl2, Status.ACTIVE, true, false, false);

        // Empty RM_TL + SM_TL chain for regression checks
        emptyRmTl = createUser("RMTLE", rmTlRole, desigTl, bhUser, Status.ACTIVE, true, false, false);
        smTl1 = createUser("SMTL1", smTlRole, desigTl, null, Status.ACTIVE, true, false, false);
        sm1 = createUser("SM1", smRole, desigSm, smTl1, Status.ACTIVE, true, false, false);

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
            boolean locked,
            boolean deleted) {
        seq++;
        String empCode = prefix + "_" + tag;
        return userRepository.save(User.builder()
                .employeeCode(empCode)
                .firstName(prefix)
                .lastName("Tester" + seq)
                .email(empCode.toLowerCase() + "@test.local")
                .mobileNumber("7" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .password(passwordEncoder.encode("Test@1234"))
                .status(status)
                .accountEnabled(enabled)
                .accountLocked(locked)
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
                .leadCode("LDRMTL-" + tag + "-" + seq)
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName("Client " + tag + " " + seq)
                .mobileNumber("6" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .location("Mumbai")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(status)
                .leadStage(LeadStage.FOLLOW_UP)
                .assignedSalesPerson(owner)
                .assignmentDate(assignDate)
                .assignedAt(assignDate.atTime(9, 0))
                .convertedAt(convertedAt)
                .convertedSalesPerson(convertedBy)
                .build());
    }

    private Meeting createMeeting(
            Lead lead,
            User owner,
            LocalDate date,
            MeetingStatus mStatus,
            MeetingMode mode,
            MeetingType type,
            VerificationStatus vStatus) {
        seq++;
        Meeting m = meetingRepository.save(Meeting.builder()
                .meetingCode("MTGRMTL-" + tag + "-" + seq)
                .meetingNumber((int) seq)
                .meetingType(type)
                .meetingTitle("RM TL Test " + seq)
                .lead(lead)
                .assignedEmployee(owner)
                .meetingMode(mode)
                .meetingDate(date)
                .meetingTime(LocalTime.of(11, 0))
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
                    .aloneWith("SELF")
                    .build());
        }
        return m;
    }

    private void seedData() {
        // RM_TL_1 OWN data:
        //   2 leads: L_own1 (pending + 1 COMPLETED VERIFIED today), L_own2 (CONVERTED today)
        //   Total own meetings: 2 (1 COMPLETED+VERIFIED today, 1 SCHEDULED today FOLLOW_UP)
        Lead ownLead1 = createLead(rmTl1, LeadStatus.WORK_IN_PROGRESS, null, null, false);
        createMeeting(ownLead1, rmTl1, today, MeetingStatus.COMPLETED, MeetingMode.PHYSICAL, MeetingType.INTRO, VerificationStatus.VERIFIED);
        createMeeting(ownLead1, rmTl1, today, MeetingStatus.SCHEDULED, MeetingMode.ONLINE, MeetingType.FOLLOW_UP, null);
        createLead(rmTl1, LeadStatus.CONVERTED, today.atTime(12, 0), rmTl1, false);

        // RM_1 data (Team 1):
        //   3 leads: L_rm1_a (pending, 2 COMPLETED same lead today -> tests unique prospect deduplication),
        //            L_rm1_b (overdue), L_rm1_c (CONVERTED today)
        //   Meetings: 3 (2 COMPLETED: 1 VERIFIED + 1 PENDING, 1 RESCHEDULED)
        Lead rm1LeadA = createLead(rm1, LeadStatus.WORK_IN_PROGRESS, null, null, false);
        createMeeting(rm1LeadA, rm1, today, MeetingStatus.COMPLETED, MeetingMode.PHYSICAL, MeetingType.INTRO, VerificationStatus.VERIFIED);
        createMeeting(rm1LeadA, rm1, today.minusDays(1), MeetingStatus.COMPLETED, MeetingMode.PHONE, MeetingType.FOLLOW_UP, VerificationStatus.PENDING);
        Lead rm1LeadB = createLead(rm1, LeadStatus.ASSIGNED, null, null, true);
        createMeeting(rm1LeadB, rm1, today.plusDays(1), MeetingStatus.RESCHEDULED, MeetingMode.ONLINE, MeetingType.FOLLOW_UP, null);
        createLead(rm1, LeadStatus.CONVERTED, today.atTime(13, 0), rm1, false);

        // RM_2 data (Team 1):
        //   1 lead: L_rm2 (pending)
        //   Meetings: 2 (1 SCHEDULED today, 1 COMPLETED + REJECTED)
        Lead rm2Lead = createLead(rm2, LeadStatus.WORK_IN_PROGRESS, null, null, false);
        createMeeting(rm2Lead, rm2, today, MeetingStatus.SCHEDULED, MeetingMode.ONLINE, MeetingType.FOLLOW_UP, null);
        createMeeting(rm2Lead, rm2, today, MeetingStatus.COMPLETED, MeetingMode.PHYSICAL, MeetingType.FOLLOW_UP, VerificationStatus.REJECTED);

        // SC_1 data (Team 1):
        //   2 leads: L_sc1_a (pending, 1 COMPLETED VERIFIED today), L_sc1_b (CONVERTED today)
        //   Meetings: 2 (1 COMPLETED+VERIFIED today, 1 NOT_CONDUCTED today)
        Lead sc1LeadA = createLead(sc1, LeadStatus.WORK_IN_PROGRESS, null, null, false);
        createMeeting(sc1LeadA, sc1, today, MeetingStatus.COMPLETED, MeetingMode.PHONE, MeetingType.INTRO, VerificationStatus.VERIFIED);
        createMeeting(sc1LeadA, sc1, today, MeetingStatus.NOT_CONDUCTED, MeetingMode.PHONE, MeetingType.FOLLOW_UP, null);
        createLead(sc1, LeadStatus.CONVERTED, today.atTime(14, 0), sc1, false);

        // SC_2 data (Team 1):
        //   1 lead: L_sc2 (pending, 1 CANCELLED meeting)
        Lead sc2Lead = createLead(sc2, LeadStatus.FOLLOW_UP_PENDING, null, null, false);
        createMeeting(sc2Lead, sc2, today, MeetingStatus.CANCELLED, MeetingMode.ONLINE, MeetingType.FOLLOW_UP, null);

        // Ineligible inactive/disabled/deleted team members under RM_TL_1 (must NEVER enter aggregates)
        Lead inactLead = createLead(rmInactive, LeadStatus.WORK_IN_PROGRESS, null, null, false);
        createMeeting(inactLead, rmInactive, today, MeetingStatus.COMPLETED, MeetingMode.PHYSICAL, MeetingType.INTRO, VerificationStatus.VERIFIED);
        Lead disLead = createLead(scDisabled, LeadStatus.WORK_IN_PROGRESS, null, null, false);
        createMeeting(disLead, scDisabled, today, MeetingStatus.COMPLETED, MeetingMode.ONLINE, MeetingType.INTRO, VerificationStatus.VERIFIED);
        Lead delLead = createLead(rmDeleted, LeadStatus.CONVERTED, today.atTime(10, 0), rmDeleted, false);
        createMeeting(delLead, rmDeleted, today, MeetingStatus.COMPLETED, MeetingMode.PHONE, MeetingType.INTRO, VerificationStatus.VERIFIED);

        // Team 2 (RM_TL_2 -> RM_3, SC_3): isolated data, must NEVER leak into RM_TL_1
        Lead rm3Lead = createLead(rm3, LeadStatus.WORK_IN_PROGRESS, null, null, false);
        createMeeting(rm3Lead, rm3, today, MeetingStatus.COMPLETED, MeetingMode.PHYSICAL, MeetingType.INTRO, VerificationStatus.VERIFIED);
        Lead sc3Lead = createLead(sc3, LeadStatus.CONVERTED, today.atTime(15, 0), sc3, false);
        createMeeting(sc3Lead, sc3, today, MeetingStatus.COMPLETED, MeetingMode.ONLINE, MeetingType.INTRO, VerificationStatus.VERIFIED);

        // SM_TL_1 -> SM_1 regression fixture
        Lead sm1Lead = createLead(sm1, LeadStatus.WORK_IN_PROGRESS, null, null, false);
        createMeeting(sm1Lead, sm1, today, MeetingStatus.COMPLETED, MeetingMode.PHYSICAL, MeetingType.INTRO, VerificationStatus.VERIFIED);
    }

    private UserDetails principal(User u) {
        return customUserDetailsService.loadUserByUsername(u.getEmployeeCode());
    }

    @Test
    @DisplayName("1. V64 creates active RM_TL role with dashboard permissions and leaves existing SM/RM/SC roles intact")
    void test01_v64MigrationAndPermissions() {
        List<String> versions = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1", String.class);
        assertThat(versions).contains("64");

        assertThat(rmTlRole.getCode()).isEqualTo(BootstrapConstants.ROLE_RM_TL);
        assertThat(rmTlRole.getStatus()).isEqualTo(Status.ACTIVE);
        assertThat(rmTlRole.isDeleted()).isFalse();

        Set<String> auths = principal(rmTl1).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        assertThat(auths).contains(
                "ROLE_RM_TL",
                "MEETING_DASHBOARD_OWN",
                "MEETING_DASHBOARD_TEAM",
                "MEETING_TEAM_MEMBER_VIEW"
        ).doesNotContain(
                "MEETING_VERIFY",
                "MEETING_DELETE",
                "PHYSICAL_LEAD_ASSIGN",
                "MEETING_DASHBOARD_HIERARCHY",
                "MEETING_TL_MEMBER_VIEW"
        );

        // SALES_MANAGER and BUSINESS_HEAD permissions preserved
        Role smRoleCheck = roleRepository.findById(7L).orElseThrow();
        assertThat(rolePermissionRepository.findAllByRole(smRoleCheck)).hasSize(30);
        Role bhRoleCheck = roleRepository.findById(3L).orElseThrow();
        assertThat(rolePermissionRepository.findAllByRole(bhRoleCheck)).hasSize(26);
    }

    @Test
    @DisplayName("2. RM_TL /summary returns own, RM, SC, combined RM+SC, and overall hierarchy totals without double counting")
    void test02_rmTlSummaryOwnRmScCombinedAndOverall() throws Exception {
        MvcResult res = mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.callerRoleCode").value("RM_TL"))
                .andExpect(jsonPath("$.data.authorizedEmployeeCount").value(5)) // rmTl1 + rm1 + rm2 + sc1 + sc2 (inactive/disabled/deleted excluded)
                .andExpect(jsonPath("$.data.authorizedTeamCount").value(1))
                // Overall legacy meeting counters: own(2) + rm1(3) + rm2(2) + sc1(2) + sc2(1) = 10
                .andExpect(jsonPath("$.data.totalMeetings").value(10))
                .andExpect(jsonPath("$.data.completedMeetings").value(5)) // own(1) + rm1(2) + rm2(1) + sc1(1)
                .andExpect(jsonPath("$.data.scheduledMeetings").value(2)) // own(1) + rm2(1)
                .andExpect(jsonPath("$.data.rescheduledMeetings").value(1)) // rm1(1)
                .andExpect(jsonPath("$.data.cancelledMeetings").value(1)) // sc2(1)
                .andExpect(jsonPath("$.data.notConductedMeetings").value(1)) // sc1(1)
                .andExpect(jsonPath("$.data.verifiedMeetings").value(3)) // own(1) + rm1(1) + sc1(1)
                .andExpect(jsonPath("$.data.pendingVerificationMeetings").value(1)) // rm1(1)
                .andExpect(jsonPath("$.data.rejectedMeetings").value(1)) // rm2(1)
                // Own metrics
                .andExpect(jsonPath("$.data.ownMetrics.totalMeetings").value(2))
                .andExpect(jsonPath("$.data.ownMetrics.completedMeetings").value(1))
                .andExpect(jsonPath("$.data.ownDashboardMetrics.totalMembers").value(1))
                .andExpect(jsonPath("$.data.ownDashboardMetrics.totalLeads").value(1))
                .andExpect(jsonPath("$.data.ownDashboardMetrics.conversions.thisMonth").value(1))
                .andExpect(jsonPath("$.data.ownDashboardMetrics.meetings.today").value(1))
                // Combined RM + SC team metrics (excludes RM_TL own): rm1(2 active + 1 conv) + rm2(1) + sc1(1 active + 1 conv) + sc2(1)
                .andExpect(jsonPath("$.data.teamMetrics.totalMembers").value(4))
                .andExpect(jsonPath("$.data.teamMetrics.totalLeads").value(5)) // rm1(2) + rm2(1) + sc1(1) + sc2(1)
                .andExpect(jsonPath("$.data.teamMetrics.pendingLeads").value(4))
                .andExpect(jsonPath("$.data.teamMetrics.overdueLeads").value(1))
                .andExpect(jsonPath("$.data.teamMetrics.conversions.thisMonth").value(2)) // rm1(1) + sc1(1)
                .andExpect(jsonPath("$.data.teamMetrics.meetings.today").value(3)) // rm1(1 today + 1 yesterday) + rm2(1) + sc1(1) -> 3 today!
                .andExpect(jsonPath("$.data.teamMetrics.meetings.thisMonth").value(4)) // all 4 team completed meetings in month
                // RM team breakdown (RM1 + RM2)
                .andExpect(jsonPath("$.data.rmTeamMetrics.roleCode").value("RELATIONSHIP_MANAGER"))
                .andExpect(jsonPath("$.data.rmTeamMetrics.memberCount").value(2))
                .andExpect(jsonPath("$.data.rmTeamMetrics.meetingMetrics.totalMeetings").value(5))
                .andExpect(jsonPath("$.data.rmTeamMetrics.meetingMetrics.completedMeetings").value(3))
                .andExpect(jsonPath("$.data.rmTeamMetrics.dashboardMetrics.totalLeads").value(3))
                .andExpect(jsonPath("$.data.rmTeamMetrics.dashboardMetrics.overdueLeads").value(1))
                .andExpect(jsonPath("$.data.rmTeamMetrics.dashboardMetrics.conversions.thisMonth").value(1))
                .andExpect(jsonPath("$.data.rmTeamMetrics.dashboardMetrics.meetings.thisMonth").value(3))
                // SC team breakdown (SC1 + SC2)
                .andExpect(jsonPath("$.data.scTeamMetrics.roleCode").value("SALES_COORDINATOR"))
                .andExpect(jsonPath("$.data.scTeamMetrics.memberCount").value(2))
                .andExpect(jsonPath("$.data.scTeamMetrics.meetingMetrics.totalMeetings").value(3))
                .andExpect(jsonPath("$.data.scTeamMetrics.meetingMetrics.completedMeetings").value(1))
                .andExpect(jsonPath("$.data.scTeamMetrics.dashboardMetrics.totalLeads").value(2))
                .andExpect(jsonPath("$.data.scTeamMetrics.dashboardMetrics.conversions.thisMonth").value(1))
                .andExpect(jsonPath("$.data.scTeamMetrics.dashboardMetrics.meetings.thisMonth").value(1))
                // Overall hierarchy metrics (RM_TL own + RM + SC = 5 members, zero double counting)
                .andExpect(jsonPath("$.data.overallHierarchyMetrics.roleCode").value("RM_TL"))
                .andExpect(jsonPath("$.data.overallHierarchyMetrics.memberCount").value(5))
                .andExpect(jsonPath("$.data.overallHierarchyMetrics.meetingMetrics.totalMeetings").value(10))
                .andExpect(jsonPath("$.data.overallHierarchyMetrics.dashboardMetrics.totalLeads").value(6))
                .andExpect(jsonPath("$.data.overallHierarchyMetrics.dashboardMetrics.conversions.thisMonth").value(3))
                .andExpect(jsonPath("$.data.overallHierarchyMetrics.dashboardMetrics.meetings.thisMonth").value(5))
                .andReturn();

        JsonNode data = objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
        // Verify overall = own + rm + sc exactly (no double count!)
        long overallLeads = data.path("overallHierarchyMetrics").path("dashboardMetrics").path("totalLeads").asLong();
        long ownLeads = data.path("ownDashboardMetrics").path("totalLeads").asLong();
        long rmLeads = data.path("rmTeamMetrics").path("dashboardMetrics").path("totalLeads").asLong();
        long scLeads = data.path("scTeamMetrics").path("dashboardMetrics").path("totalLeads").asLong();
        assertThat(overallLeads).isEqualTo(ownLeads + rmLeads + scLeads);
        assertThat(data.path("teamMetrics").path("totalLeads").asLong()).isEqualTo(rmLeads + scLeads);
    }

    @Test
    @DisplayName("3. RM_TL /member-performance and /team-performance return accurate individual RM/SC rows and aggregates without double counting")
    void test03_rmTlMemberAndTeamPerformanceConsistency() throws Exception {
        MvcResult memberRes = mockMvc.perform(post("/v1/meetings/dashboard/member-performance")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(5)) // rmTl1 + rm1 + rm2 + sc1 + sc2
                .andReturn();

        JsonNode membersNode = objectMapper.readTree(memberRes.getResponse().getContentAsString()).path("data");
        Map<String, JsonNode> byCode = new LinkedHashMap<>();
        for (JsonNode m : membersNode) {
            byCode.put(m.path("employeeCode").asText(), m);
        }
        assertThat(byCode.keySet()).containsExactlyInAnyOrder(
                rmTl1.getEmployeeCode(),
                rm1.getEmployeeCode(),
                rm2.getEmployeeCode(),
                sc1.getEmployeeCode(),
                sc2.getEmployeeCode()
        );
        assertThat(byCode.get(rmTl1.getEmployeeCode()).path("roleCode").asText()).isEqualTo("RM_TL");
        assertThat(byCode.get(rm1.getEmployeeCode()).path("roleCode").asText()).isEqualTo("RELATIONSHIP_MANAGER");
        assertThat(byCode.get(sc1.getEmployeeCode()).path("roleCode").asText()).isEqualTo("SALES_COORDINATOR");

        // Individual RM/SC metrics match single-member filtered /summary exactly
        for (User member : List.of(rm1, rm2, sc1, sc2)) {
            MeetingDashboardRequest filterReq = MeetingDashboardRequest.builder()
                    .smEmployeeId(member.getId())
                    .build();
            MvcResult singleRes = mockMvc.perform(post("/v1/meetings/dashboard/summary")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(filterReq)))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode singleData = objectMapper.readTree(singleRes.getResponse().getContentAsString()).path("data");
            JsonNode memberPerf = byCode.get(member.getEmployeeCode());

            assertThat(memberPerf.path("totalMeetings").asLong()).isEqualTo(singleData.path("totalMeetings").asLong());
            assertThat(memberPerf.path("completedMeetings").asLong()).isEqualTo(singleData.path("completedMeetings").asLong());
            assertThat(memberPerf.path("verifiedMeetings").asLong()).isEqualTo(singleData.path("verifiedMeetings").asLong());
            assertThat(memberPerf.path("rejectedMeetings").asLong()).isEqualTo(singleData.path("rejectedMeetings").asLong());
            assertThat(memberPerf.path("totalLeads").asLong()).isEqualTo(singleData.path("teamMetrics").path("totalLeads").asLong());
            assertThat(memberPerf.path("pendingTask").asLong()).isEqualTo(singleData.path("teamMetrics").path("pendingTask").asLong());
            assertThat(memberPerf.path("conversionsThisMonth").asLong())
                    .isEqualTo(singleData.path("teamMetrics").path("conversions").path("thisMonth").asLong());
        }

        // Team-performance returns own, RM aggregate, SC aggregate, combined RM+SC aggregate, and individual breakdowns
        MvcResult teamRes = mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].smTlId").value(rmTl1.getId()))
                .andExpect(jsonPath("$.data[0].memberCount").value(4))
                .andExpect(jsonPath("$.data[0].totalMeetings").value(10))
                .andExpect(jsonPath("$.data[0].totalLeads").value(5))
                .andExpect(jsonPath("$.data[0].ownPerformance.employeeCode").value(rmTl1.getEmployeeCode()))
                .andExpect(jsonPath("$.data[0].ownPerformance.totalMeetings").value(2))
                .andExpect(jsonPath("$.data[0].rmTeamSummary.roleCode").value("RELATIONSHIP_MANAGER"))
                .andExpect(jsonPath("$.data[0].rmTeamSummary.memberCount").value(2))
                .andExpect(jsonPath("$.data[0].rmTeamSummary.totalMeetings").value(5))
                .andExpect(jsonPath("$.data[0].rmTeamSummary.totalLeads").value(3))
                .andExpect(jsonPath("$.data[0].scTeamSummary.roleCode").value("SALES_COORDINATOR"))
                .andExpect(jsonPath("$.data[0].scTeamSummary.memberCount").value(2))
                .andExpect(jsonPath("$.data[0].scTeamSummary.totalMeetings").value(3))
                .andExpect(jsonPath("$.data[0].scTeamSummary.totalLeads").value(2))
                .andExpect(jsonPath("$.data[0].combinedTeamSummary.memberCount").value(4))
                .andExpect(jsonPath("$.data[0].combinedTeamSummary.totalMeetings").value(8))
                .andExpect(jsonPath("$.data[0].combinedTeamSummary.totalLeads").value(5))
                .andExpect(jsonPath("$.data[0].rmMembers.length()").value(2))
                .andExpect(jsonPath("$.data[0].scMembers.length()").value(2))
                .andReturn();

        JsonNode teamNode = objectMapper.readTree(teamRes.getResponse().getContentAsString()).path("data").get(0);
        assertThat(teamNode.path("totalMeetings").asLong()).isEqualTo(
                teamNode.path("ownPerformance").path("totalMeetings").asLong()
                        + teamNode.path("combinedTeamSummary").path("totalMeetings").asLong()
        );
    }

    @Test
    @DisplayName("4. RM_TL /meetings and drilldowns respect scope, filters, pagination, and RM/SC filters")
    void test04_rmTlMeetingsAndDrilldownsWithFilters() throws Exception {
        // Default combined meetings scope: rmTl1(2) + rm1(3) + rm2(2) + sc1(2) + sc2(1) = 10
        mockMvc.perform(post("/v1/meetings/dashboard/meetings?page=0&size=4")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(10))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.content.length()").value(4));

        // smOnly=true restricts to direct RM+SC team meetings only (8)
        MeetingDashboardRequest teamOnlyReq = MeetingDashboardRequest.builder().smOnly(true).build();
        mockMvc.perform(post("/v1/meetings/dashboard/meetings?page=0&size=20")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(teamOnlyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(8));

        // Filter by RM1 + SC1 -> 3 + 2 = 5 meetings
        MeetingDashboardRequest rmAndScFilter = MeetingDashboardRequest.builder()
                .rmEmployeeIds(List.of(rm1.getId()))
                .scEmployeeIds(List.of(sc1.getId()))
                .build();
        mockMvc.perform(post("/v1/meetings/dashboard/meetings?page=0&size=20")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rmAndScFilter)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5));

        // Drilldowns match teamMetrics counts cleanly
        ProspectDashboardDrilldownRequest prospectsReq = ProspectDashboardDrilldownRequest.builder()
                .bucket(ProspectBucket.ALL)
                .build();
        mockMvc.perform(post("/v1/meetings/dashboard/prospects?page=0&size=20")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(prospectsReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5));

        ConversionDashboardDrilldownRequest convReq = ConversionDashboardDrilldownRequest.builder().build();
        mockMvc.perform(post("/v1/meetings/dashboard/conversions?page=0&size=20")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(convReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        PendingTaskDrilldownRequest pendingReq = PendingTaskDrilldownRequest.builder()
                .taskScope(TaskScope.PENDING)
                .build();
        mockMvc.perform(post("/v1/meetings/dashboard/pending-tasks?page=0&size=20")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pendingReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(4));
    }

    @Test
    @DisplayName("5. Cross-hierarchy isolation (403), unchanged RM/SC individual access (403), and unchanged SM_TL isolation")
    void test05_authorizationAndCrossHierarchyIsolation() throws Exception {
        // RM_TL_1 cannot filter by another RM_TL's RM or SC or SM
        List<MeetingDashboardRequest> unauthorizedRequests = List.of(
                MeetingDashboardRequest.builder().rmEmployeeId(rm3.getId()).build(),
                MeetingDashboardRequest.builder().scEmployeeId(sc3.getId()).build(),
                MeetingDashboardRequest.builder().smEmployeeId(rm3.getId()).build(),
                MeetingDashboardRequest.builder().smEmployeeId(sc3.getId()).build(),
                MeetingDashboardRequest.builder().smEmployeeId(sm1.getId()).build(),
                MeetingDashboardRequest.builder().smTlEmployeeId(rmTl2.getId()).build(),
                MeetingDashboardRequest.builder().smTlEmployeeId(smTl1.getId()).build(),
                // Role mismatch: passing SC ID into rmEmployeeId or RM ID into scEmployeeId
                MeetingDashboardRequest.builder().rmEmployeeId(sc1.getId()).build(),
                MeetingDashboardRequest.builder().scEmployeeId(rm1.getId()).build()
        );
        for (MeetingDashboardRequest req : unauthorizedRequests) {
            mockMvc.perform(post("/v1/meetings/dashboard/summary")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(req)))
                    .andExpect(status().isForbidden());
        }

        // Individual RM & SC cannot access MeetingDashboardController (access preserved unchanged)
        for (User nonTl : List.of(rm1, sc1)) {
            for (String path : List.of(
                    "/v1/meetings/dashboard/summary",
                    "/v1/meetings/dashboard/member-performance",
                    "/v1/meetings/dashboard/team-performance",
                    "/v1/meetings/dashboard/meetings")) {
                mockMvc.perform(post(path)
                                .with(user(principal(nonTl)))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                        .andExpect(status().isForbidden());
            }
        }

        // Existing SM_TL regression: sees only own SM1 (1 meeting), cannot filter by RM/SC/RM_TL, and non-RM_TL omits RM/SC fields
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(smTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.callerRoleCode").value("SM_TL"))
                .andExpect(jsonPath("$.data.totalMeetings").value(1))
                .andExpect(jsonPath("$.data.rmTeamMetrics").doesNotExist())
                .andExpect(jsonPath("$.data.scTeamMetrics").doesNotExist());

        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(smTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                MeetingDashboardRequest.builder().rmEmployeeId(rm1.getId()).build())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("6. Empty RM_TL reporting team returns zero/empty aggregates and query counts stay bounded without N+1")
    void test06_emptyTeamAndQueryCountBounded() throws Exception {
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(emptyRmTl)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authorizedEmployeeCount").value(1))
                .andExpect(jsonPath("$.data.totalMeetings").value(0))
                .andExpect(jsonPath("$.data.teamMetrics.totalMembers").value(0))
                .andExpect(jsonPath("$.data.teamMetrics.totalLeads").value(0))
                .andExpect(jsonPath("$.data.rmTeamMetrics.memberCount").value(0))
                .andExpect(jsonPath("$.data.scTeamMetrics.memberCount").value(0));

        mockMvc.perform(post("/v1/meetings/dashboard/member-performance")
                        .with(user(principal(emptyRmTl)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].roleCode").value("RM_TL"));

        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(emptyRmTl)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].memberCount").value(0))
                .andExpect(jsonPath("$.data[0].members.length()").value(0));

        mockMvc.perform(post("/v1/meetings/dashboard/meetings?page=0&size=10")
                        .with(user(principal(emptyRmTl)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"smOnly\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        // Bounded SQL query counts across 5 team members (no N+1)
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
    @DisplayName("7. UserService reporting validation accepts RM/SC -> RM_TL and blocks unauthorized subordinates or unsafe role changes")
    void test07_userServiceReportingValidationForRmTl() {
        UserResponse createdRm = userService.createUser(buildCreateUser("CRM_TL", rmRole.getId(), desigRm.getId(), rmTl1.getId()));
        UserResponse createdSc = userService.createUser(buildCreateUser("CSC_TL", scRole.getId(), desigSc.getId(), rmTl1.getId()));
        assertThat(createdRm.getReportingManagerId()).isEqualTo(rmTl1.getId());
        assertThat(createdSc.getReportingManagerId()).isEqualTo(rmTl1.getId());

        // SM cannot report to RM_TL
        assertThatThrownBy(() -> userService.createUser(buildCreateUser("ISM_RMTL", smRole.getId(), desigSm.getId(), rmTl1.getId())))
                .isInstanceOf(BadRequestException.class);

        // RM cannot report to inactive RM_TL
        assertThatThrownBy(() -> userService.createUser(buildCreateUser("IRM_INACT", rmRole.getId(), desigRm.getId(), rmInactive.getId())))
                .isInstanceOf(BadRequestException.class);

        // Cannot demote RM_TL while active RM/SC reportees exist
        UpdateUserRequest demoteRmTl = UpdateUserRequest.builder()
                .firstName(rmTl1.getFirstName())
                .lastName(rmTl1.getLastName())
                .email(rmTl1.getEmail())
                .mobileNumber(rmTl1.getMobileNumber())
                .departmentId(salesDept.getId())
                .designationId(desigTl.getId())
                .teamId(defaultTeam.getId())
                .roleId(rmRole.getId())
                .status(Status.ACTIVE)
                .build();
        assertThatThrownBy(() -> userService.updateUser(rmTl1.getId(), demoteRmTl))
                .isInstanceOf(BadRequestException.class);
    }

    private CreateUserRequest buildCreateUser(String prefix, Long roleId, Long desigId, Long managerId) {
        seq++;
        String empCode = prefix + "_" + tag + "_" + seq;
        return CreateUserRequest.builder()
                .employeeCode(empCode)
                .firstName("First" + seq)
                .lastName("Last")
                .email(empCode.toLowerCase() + "@test.local")
                .mobileNumber("7" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .password("Test@1234")
                .departmentId(salesDept.getId())
                .designationId(desigId)
                .teamId(defaultTeam.getId())
                .roleId(roleId)
                .reportingManagerId(managerId)
                .gender(Gender.MALE)
                .status(Status.ACTIVE)
                .build();
    }
}
