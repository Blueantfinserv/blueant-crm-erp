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
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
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
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.SQL=DEBUG"
})
public class SalesManagementHierarchyDashboardIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;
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
    private Department salesDept;
    private Team defaultTeam;
    private Designation desigSm;
    private Designation desigTl;
    private Designation desigBh;
    private Designation desigRm;
    private Role smRole;
    private Role smTlRole;
    private Role smHeadRole;
    private Role bhRole;
    private Role rmRole;

    // Hierarchy 1: SM_HEAD_1 -> {SM_TL_1 -> {SM_1..SM_3}, SM_TL_2 -> {SM_4, SM_5}}
    private User smHead1;
    private User smTl1;
    private User smTl2;
    private User sm1;
    private User sm2;
    private User sm3;
    private User sm4;
    private User sm5;

    // Hierarchy 2 (unrelated): SM_HEAD_2 -> {SM_TL_3 -> {SM_6}}
    private User smHead2;
    private User smTl3;
    private User sm6;

    // Empty team SM_TL + protected BUSINESS_HEAD user
    private User emptySmTl;
    private User bhUser;

    private LocalDate baseDate;

    @BeforeEach
    void setUp() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            String catalog = conn.getCatalog();
            if (catalog == null || (!"blueant_crm_test".equalsIgnoreCase(catalog)
                    && !"blueant_crm_test_isolated".equalsIgnoreCase(catalog))) {
                throw new IllegalStateException("SAFETY ABORT: Expected blueant_crm_test* but connected to " + catalog);
            }
        }

        tag = "SMH" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        baseDate = LocalDate.of(2026, 12, 1);

        salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES)
                .orElseThrow(() -> new IllegalStateException("SALES department missing"));
        defaultTeam = teamRepository.findByTeamCodeIgnoreCase(BootstrapConstants.TEAM_ST1)
                .orElseGet(() -> teamRepository.findAll().stream().findFirst().orElseThrow());

        desigSm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SM).orElseThrow();
        desigTl = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_TL).orElseThrow();
        desigBh = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_BH).orElseThrow();
        desigRm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_RM).orElseThrow();

        smRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_MANAGER).orElseThrow();
        smTlRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SM_TL).orElseThrow();
        smHeadRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SM_HEAD).orElseThrow();
        bhRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_BUSINESS_HEAD).orElseThrow();
        rmRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER).orElseThrow();

        smHead1 = createUser("SH1_" + tag, "HeadOne", "Patel", smHeadRole, desigBh, null);
        smHead2 = createUser("SH2_" + tag, "HeadTwo", "Nair", smHeadRole, desigBh, null);

        smTl1 = createUser("TL1_" + tag, "LeaderOne", "Sharma", smTlRole, desigTl, smHead1);
        smTl2 = createUser("TL2_" + tag, "LeaderTwo", "Verma", smTlRole, desigTl, smHead1);
        smTl3 = createUser("TL3_" + tag, "LeaderThree", "Rao", smTlRole, desigTl, smHead2);
        emptySmTl = createUser("TLE_" + tag, "EmptyLeader", "Joshi", smTlRole, desigTl, null);

        sm1 = createUser("SM1_" + tag, "ManagerOne", "Kapoor", smRole, desigSm, smTl1);
        sm2 = createUser("SM2_" + tag, "ManagerTwo", "Gupta", smRole, desigSm, smTl1);
        sm3 = createUser("SM3_" + tag, "ManagerThree", "Iyer", smRole, desigSm, smTl1);
        sm4 = createUser("SM4_" + tag, "ManagerFour", "Mehta", smRole, desigSm, smTl2);
        sm5 = createUser("SM5_" + tag, "ManagerFive", "Bhat", smRole, desigSm, smTl2);
        sm6 = createUser("SM6_" + tag, "ManagerSix", "Kulkarni", smRole, desigSm, smTl3);

        bhUser = createUser("BH1_" + tag, "BizHead", "Sinha", bhRole, desigBh, null);

        seedMeetings();
    }

    @AfterEach
    void tearDownTestData() {
        if (tag == null) {
            return;
        }
        String mtgPattern = "MTG-" + tag + "-%";
        String leadPattern = "LD-" + tag + "-%";
        String userPattern = "%_" + tag;
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbcTemplate.update(
                    "DELETE mv FROM meeting_verifications mv INNER JOIN meetings m ON m.id = mv.meeting_id WHERE m.meeting_code LIKE ?",
                    mtgPattern);
            jdbcTemplate.update("DELETE FROM meetings WHERE meeting_code LIKE ?", mtgPattern);
            jdbcTemplate.update("DELETE FROM leads WHERE lead_code LIKE ?", leadPattern);
            jdbcTemplate.update("UPDATE users SET reporting_manager_id = NULL WHERE employee_code LIKE ?", userPattern);
            jdbcTemplate.update("DELETE FROM users WHERE employee_code LIKE ?", userPattern);
        });
    }

    private User createUser(String empCode, String firstName, String lastName, Role role, Designation desig, User manager) {
        String numSuffix = String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L));
        return userRepository.save(User.builder()
                .employeeCode(empCode)
                .firstName(firstName)
                .lastName(lastName)
                .email(empCode.toLowerCase() + "@test.local")
                .mobileNumber("9" + numSuffix)
                .password(passwordEncoder.encode("Test@1234"))
                .status(Status.ACTIVE)
                .accountEnabled(true)
                .credentialsNonExpired(true)
                .failedLoginAttempts(0)
                .role(role)
                .designation(desig)
                .department(salesDept)
                .team(defaultTeam)
                .reportingManager(manager)
                .gender(Gender.MALE)
                .deleted(false)
                .build());
    }

    private Lead createLead(String codeSuffix, String clientName, User owner) {
        return leadRepository.save(Lead.builder()
                .leadCode("LD-" + tag + "-" + codeSuffix)
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName(clientName)
                .mobileNumber("8" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                .location("Mumbai")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(LeadStatus.WORK_IN_PROGRESS)
                .leadStage(LeadStage.FOLLOW_UP)
                .assignedSalesPerson(owner)
                .build());
    }

    private void seedMeeting(
            String suffix,
            User owner,
            String clientName,
            LocalDate date,
            MeetingStatus mStatus,
            VerificationStatus vStatus) {
        Meeting m = meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + tag + "-" + suffix)
                .meetingNumber(1)
                .meetingType(MeetingType.INTRO)
                .meetingTitle(tag + " Financial Review " + suffix)
                .lead(createLead(suffix, clientName, owner))
                .assignedEmployee(owner)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(date)
                .meetingTime(LocalTime.of(10, 30))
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
                    .verifiedAt(LocalDateTime.now())
                    .aloneWith("SELF")
                    .build());
        }
    }

    private void seedMeetings() {
        // SM1 (3 meetings: 1 SCHEDULED, 1 COMPLETED+VERIFIED, 1 COMPLETED+REJECTED)
        seedMeeting("S1A", sm1, tag + " Client Alpha", baseDate, MeetingStatus.SCHEDULED, null);
        seedMeeting("S1B", sm1, tag + " Client Beta", baseDate.plusDays(1), MeetingStatus.COMPLETED, VerificationStatus.VERIFIED);
        seedMeeting("S1C", sm1, tag + " Client Gamma", baseDate.plusDays(2), MeetingStatus.COMPLETED, VerificationStatus.REJECTED);

        // SM2 (2 meetings: 1 COMPLETED+PENDING, 1 NOT_CONDUCTED+PENDING)
        seedMeeting("S2A", sm2, tag + " Client Delta", baseDate.plusDays(1), MeetingStatus.COMPLETED, VerificationStatus.PENDING);
        seedMeeting("S2B", sm2, tag + " Client Epsilon", baseDate.plusDays(3), MeetingStatus.NOT_CONDUCTED, VerificationStatus.PENDING);

        // SM3 (2 meetings: 1 RESCHEDULED, 1 CANCELLED)
        seedMeeting("S3A", sm3, tag + " Client Zeta", baseDate.plusDays(2), MeetingStatus.RESCHEDULED, null);
        seedMeeting("S3B", sm3, tag + " Client Eta", baseDate.plusDays(4), MeetingStatus.CANCELLED, null);

        // SM_TL_1 own meeting (1 meeting: NO_SHOW)
        seedMeeting("T1A", smTl1, tag + " TL Own Client", baseDate.plusDays(5), MeetingStatus.NO_SHOW, null);

        // SM4 under SM_TL_2 (2 meetings: 1 COMPLETED+VERIFIED, 1 COMPLETED+CLARIFICATION)
        seedMeeting("S4A", sm4, tag + " Client Theta", baseDate.plusDays(1), MeetingStatus.COMPLETED, VerificationStatus.VERIFIED);
        seedMeeting("S4B", sm4, tag + " Client Iota", baseDate.plusDays(6), MeetingStatus.COMPLETED, VerificationStatus.CLARIFICATION);

        // SM5 under SM_TL_2 (1 meeting: SCHEDULED)
        seedMeeting("S5A", sm5, tag + " Client Kappa", baseDate.plusDays(2), MeetingStatus.SCHEDULED, null);

        // SM_HEAD_1 own meeting (1 meeting: COMPLETED+VERIFIED)
        seedMeeting("H1A", smHead1, tag + " Head Own Client", baseDate.plusDays(1), MeetingStatus.COMPLETED, VerificationStatus.VERIFIED);

        // Hierarchy 2 (SM6 under SM_TL_3 under SM_HEAD_2) - must NEVER leak to Hierarchy 1
        seedMeeting("S6A", sm6, tag + " Unrelated Client", baseDate.plusDays(1), MeetingStatus.COMPLETED, VerificationStatus.VERIFIED);
        seedMeeting("S6B", sm6, tag + " Unrelated Client 2", baseDate.plusDays(2), MeetingStatus.SCHEDULED, null);

        // Summary of counts:
        // SM_1: 3
        // SM_TL_1 scope (SM_TL_1 + SM_1 + SM_2 + SM_3): 1 + 3 + 2 + 2 = 8
        // SM_TL_2 scope (SM_TL_2 + SM_4 + SM_5): 0 + 2 + 1 = 3
        // SM_HEAD_1 scope (SM_HEAD_1 + SM_TL_1..2 + SM_1..5): 1 + 8 + 3 = 12
        // Hierarchy 2 (SM6): 2
    }

    private UserDetails principal(User user) {
        return customUserDetailsService.loadUserByUsername(user.getEmployeeCode());
    }

    @Test
    @DisplayName("1. V58 role migration, permissions, and BUSINESS_HEAD / SALES_MANAGER preservation")
    void test01_v58MigrationPreservesRoleIdsAndPermissions() {
        assertThat(roleRepository.findByCodeIgnoreCase("TEAM_LEADER")).isEmpty();

        assertThat(smTlRole.getId()).isEqualTo(5L);
        assertThat(smTlRole.getName()).isEqualTo("Sales Manager Team Leader");
        assertThat(smTlRole.getStatus()).isEqualTo(Status.ACTIVE);

        assertThat(smHeadRole.getId()).isNotEqualTo(bhRole.getId());
        assertThat(smHeadRole.getStatus()).isEqualTo(Status.ACTIVE);

        // SALES_MANAGER (id = 7) completely untouched (exact 30 permissions)
        assertThat(smRole.getId()).isEqualTo(7L);
        long smPermCount = rolePermissionRepository.findAllByRole(smRole).size();
        assertThat(smPermCount).isEqualTo(30L);

        // BUSINESS_HEAD (id = 3) completely untouched (exact 26 permissions)
        assertThat(bhRole.getId()).isEqualTo(3L);
        long bhPermCount = rolePermissionRepository.findAllByRole(bhRole).size();
        assertThat(bhPermCount).isEqualTo(26L);

        // Spring Security authorities loaded accurately for SM_TL and SM_HEAD
        Set<String> tlAuths = principal(smTl1).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        assertThat(tlAuths).contains(
                "ROLE_SM_TL",
                "MEETING_DASHBOARD_OWN",
                "MEETING_DASHBOARD_TEAM",
                "MEETING_TEAM_MEMBER_VIEW"
        ).doesNotContain("MEETING_VERIFY", "MEETING_DELETE", "PHYSICAL_LEAD_ASSIGN", "MEETING_DASHBOARD_HIERARCHY", "MEETING_TL_MEMBER_VIEW");

        Set<String> headAuths = principal(smHead1).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        assertThat(headAuths).contains(
                "ROLE_SM_HEAD",
                "MEETING_DASHBOARD_OWN",
                "MEETING_DASHBOARD_TEAM",
                "MEETING_DASHBOARD_HIERARCHY",
                "MEETING_TEAM_MEMBER_VIEW",
                "MEETING_TL_MEMBER_VIEW"
        ).doesNotContain("MEETING_VERIFY", "MEETING_DELETE", "PHYSICAL_LEAD_ASSIGN");

        // Local Flyway migrated to at least 58 cleanly
        List<String> versions = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1", String.class);
        assertThat(versions).contains("58");
    }

    @Test
    @DisplayName("2. SALES_MANAGER sees only own dashboard and gets 403 on cross-SM / team endpoints")
    void test02_salesManagerOwnScopeAndIsolation() throws Exception {
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(sm1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.callerRoleCode").value("SALES_MANAGER"))
                .andExpect(jsonPath("$.data.totalMeetings").value(3))
                .andExpect(jsonPath("$.data.scheduledMeetings").value(1))
                .andExpect(jsonPath("$.data.completedMeetings").value(2))
                .andExpect(jsonPath("$.data.verifiedMeetings").value(1))
                .andExpect(jsonPath("$.data.rejectedMeetings").value(1));

        // Own meetings paginated list only contains SM1's 3 records
        mockMvc.perform(post("/v1/meetings/dashboard/meetings?page=0&size=2")
                        .with(user(principal(sm1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.content.length()").value(2));

        // SM cannot access another SM's data via filter
        MeetingDashboardRequest hijackSm = MeetingDashboardRequest.builder().smEmployeeId(sm2.getId()).build();
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(sm1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(hijackSm)))
                .andExpect(status().isForbidden());

        // SM cannot filter by SM_TL
        MeetingDashboardRequest hijackTl = MeetingDashboardRequest.builder().smTlEmployeeId(smTl1.getId()).build();
        mockMvc.perform(post("/v1/meetings/dashboard/meetings")
                        .with(user(principal(sm1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(hijackTl)))
                .andExpect(status().isForbidden());

        // SM cannot call SM_TL / SM_HEAD team-performance endpoint
        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(sm1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("3. SM_TL sees own + direct SM reportees combined, member-wise, filtered, and rejects other teams (403)")
    void test03_smTlTeamScopeAndCrossTeamIsolation() throws Exception {
        // Combined summary across {SM_TL_1, SM_1, SM_2, SM_3} = 8 total (1 own NO_SHOW)
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(smTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.callerRoleCode").value("SM_TL"))
                .andExpect(jsonPath("$.data.authorizedEmployeeCount").value(4))
                .andExpect(jsonPath("$.data.totalMeetings").value(8))
                .andExpect(jsonPath("$.data.scheduledMeetings").value(1))
                .andExpect(jsonPath("$.data.completedMeetings").value(3))
                .andExpect(jsonPath("$.data.rescheduledMeetings").value(1))
                .andExpect(jsonPath("$.data.cancelledMeetings").value(1))
                .andExpect(jsonPath("$.data.noShowMeetings").value(1))
                .andExpect(jsonPath("$.data.notConductedMeetings").value(1))
                .andExpect(jsonPath("$.data.pendingVerificationMeetings").value(2))
                .andExpect(jsonPath("$.data.verifiedMeetings").value(1))
                .andExpect(jsonPath("$.data.rejectedMeetings").value(1))
                .andExpect(jsonPath("$.data.ownMetrics.totalMeetings").value(1))
                .andExpect(jsonPath("$.data.ownMetrics.noShowMeetings").value(1));

        // Individual SM-wise metrics (SM1, SM2, SM3 only — never SM4/SM5/SM6)
        MvcResult memberRes = mockMvc.perform(post("/v1/meetings/dashboard/member-performance")
                        .with(user(principal(smTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andReturn();
        JsonNode members = objectMapper.readTree(memberRes.getResponse().getContentAsString()).path("data");
        List<String> memberCodes = List.of(
                members.get(0).path("employeeCode").asText(),
                members.get(1).path("employeeCode").asText(),
                members.get(2).path("employeeCode").asText()
        );
        assertThat(memberCodes).containsExactlyInAnyOrder(
                sm1.getEmployeeCode(), sm2.getEmployeeCode(), sm3.getEmployeeCode());

        // Filter by single direct SM (SM2 = 2 meetings)
        MeetingDashboardRequest filterSm2 = MeetingDashboardRequest.builder().smEmployeeId(sm2.getId()).build();
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(smTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(filterSm2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalMeetings").value(2))
                .andExpect(jsonPath("$.data.pendingVerificationMeetings").value(2));

        // Cross-team rejection: SM_TL_1 filtering SM4 (under SM_TL_2) or SM_TL_2 itself -> 403
        mockMvc.perform(post("/v1/meetings/dashboard/meetings")
                        .with(user(principal(smTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                MeetingDashboardRequest.builder().smEmployeeId(sm4.getId()).build())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(smTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                MeetingDashboardRequest.builder().smTlEmployeeId(smTl2.getId()).build())))
                .andExpect(status().isForbidden());

        // Empty SM_TL returns valid zero/empty responses without error
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(emptySmTl)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalMeetings").value(0));

        mockMvc.perform(post("/v1/meetings/dashboard/member-performance")
                        .with(user(principal(emptySmTl)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    @DisplayName("4. SM_HEAD sees own + SM_TL_1 + SM_TL_2 + SM_1..SM_5 combined & individual performance, isolates SM_HEAD_2")
    void test04_smHeadHierarchyScopeAndIsolation() throws Exception {
        // Total across Hierarchy 1 = 12 (Head own 1 + TL1 team 8 + TL2 team 3); SM6 excluded!
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(smHead1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.callerRoleCode").value("SM_HEAD"))
                .andExpect(jsonPath("$.data.authorizedTeamCount").value(2))
                .andExpect(jsonPath("$.data.authorizedEmployeeCount").value(8))
                .andExpect(jsonPath("$.data.totalMeetings").value(12))
                .andExpect(jsonPath("$.data.verifiedMeetings").value(3))
                .andExpect(jsonPath("$.data.clarificationMeetings").value(1))
                .andExpect(jsonPath("$.data.ownMetrics.totalMeetings").value(1))
                .andExpect(jsonPath("$.data.ownMetrics.verifiedMeetings").value(1));

        // Team-wise breakdown returns SM_TL_1 (8) and SM_TL_2 (3) separately
        MvcResult teamRes = mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(principal(smHead1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andReturn();
        JsonNode teams = objectMapper.readTree(teamRes.getResponse().getContentAsString()).path("data");
        assertThat(teams.get(0).path("smTlEmployeeCode").asText()).isIn(smTl1.getEmployeeCode(), smTl2.getEmployeeCode());
        long sumTeamMeetings = teams.get(0).path("totalMeetings").asLong() + teams.get(1).path("totalMeetings").asLong();
        assertThat(sumTeamMeetings).isEqualTo(11L); // TL1 (8) + TL2 (3); Head own is 1

        // Filter by SM_TL_2 narrows cleanly to SM_TL_2's team (3 meetings across SM4, SM5)
        mockMvc.perform(post("/v1/meetings/dashboard/meetings?page=0&size=10")
                        .with(user(principal(smHead1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                MeetingDashboardRequest.builder().smTlEmployeeId(smTl2.getId()).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3));

        // Filter by SM4 directly narrows to SM4 (2 meetings)
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(smHead1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                MeetingDashboardRequest.builder().smEmployeeId(sm4.getId()).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalMeetings").value(2))
                .andExpect(jsonPath("$.data.clarificationMeetings").value(1));

        // Cross-hierarchy rejection: SM_HEAD_1 requesting SM_TL_3 or SM_6 (under SM_HEAD_2) -> 403
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(smHead1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                MeetingDashboardRequest.builder().smTlEmployeeId(smTl3.getId()).build())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/v1/meetings/dashboard/member-performance")
                        .with(user(principal(smHead1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                MeetingDashboardRequest.builder().smEmployeeId(sm6.getId()).build())))
                .andExpect(status().isForbidden());

        // BUSINESS_HEAD and unauthenticated users are denied cleanly
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(bhUser)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("5. Date, status, keyword, validation limits, and bounded single-query performance verification")
    void test05_filtersValidationAndPerformance() throws Exception {
        // Inclusive date range + status filter on SM_HEAD_1
        MeetingDashboardRequest filtered = MeetingDashboardRequest.builder()
                .fromDate(baseDate.plusDays(1))
                .toDate(baseDate.plusDays(2))
                .meetingStatuses(List.of(MeetingStatus.COMPLETED, MeetingStatus.RESCHEDULED))
                .build();

        mockMvc.perform(post("/v1/meetings/dashboard/meetings?page=0&size=10&sort=meetingDate,asc")
                        .with(user(principal(smHead1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(filtered)))
                .andExpect(status().isOk())
                // S1B (d+1 COMPLETED), S1C (d+2 COMPLETED), S2A (d+1 COMPLETED), S3A (d+2 RESCHEDULED), S4A (d+1 COMPLETED), H1A (d+1 COMPLETED) = 6
                .andExpect(jsonPath("$.data.totalElements").value(6));

        // Invalid date range & oversized page size rejected with 400
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(smHead1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                MeetingDashboardRequest.builder()
                                        .fromDate(baseDate.plusDays(5))
                                        .toDate(baseDate)
                                        .build())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/v1/meetings/dashboard/meetings?page=0&size=101")
                        .with(user(principal(smHead1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Pre-load principals BEFORE clearing stats so Spring Security authority loading isn't counted as dashboard SQL
        UserDetails headPrincipal = principal(smHead1);

        // Hibernate Statistics: SM_HEAD team-performance executes bounded queries (ZERO N+1, ZERO collection fetch)
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();

        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .with(user(headPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        long queryCountTeam = stats.getPrepareStatementCount();
        long collectionFetchTeam = stats.getCollectionFetchCount();
        assertThat(collectionFetchTeam).isZero();
        assertThat(queryCountTeam).isLessThanOrEqualTo(6L);

        // Paginated dashboard meetings executes bounded queries without N+1 or collection fetch
        stats.clear();
        mockMvc.perform(post("/v1/meetings/dashboard/meetings?page=0&size=5")
                        .with(user(headPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(12))
                .andExpect(jsonPath("$.data.content.length()").value(5));

        assertThat(stats.getCollectionFetchCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(6L);
    }

    @Test
    @DisplayName("6. Reporting hierarchy enforces strict SM -> SM_TL -> SM_HEAD rules, preserves unrelated roles, and prevents concurrent cycles")
    void test06_reportingHierarchyValidationAndConcurrentCycleLock() throws Exception {
        // Valid: Create SM -> SM_TL_1 (even though DESIG_SM=2 < DESIG_TL=3)
        UserResponse createdSm = userService.createUser(buildCreateUser(
                "CSM_" + tag, smRole.getId(), desigSm.getId(), smTl1.getId()));
        assertThat(createdSm.getReportingManagerId()).isEqualTo(smTl1.getId());

        // Valid: Create SM_TL -> SM_HEAD_1
        UserResponse createdTl = userService.createUser(buildCreateUser(
                "CTL_" + tag, smTlRole.getId(), desigTl.getId(), smHead1.getId()));
        assertThat(createdTl.getReportingManagerId()).isEqualTo(smHead1.getId());

        // Valid: Create SM_HEAD -> BUSINESS_HEAD (executive non-SM manager)
        UserResponse createdHead = userService.createUser(buildCreateUser(
                "CH_" + tag, smHeadRole.getId(), desigBh.getId(), bhUser.getId()));
        assertThat(createdHead.getReportingManagerId()).isEqualTo(bhUser.getId());

        // Invalid: SALES_MANAGER reporting directly to SM_HEAD (skips SM_TL)
        assertThatThrownBy(() -> userService.createUser(buildCreateUser(
                "ISM1_" + tag, smRole.getId(), desigSm.getId(), smHead1.getId())))
                .isInstanceOf(BadRequestException.class);

        // Invalid: SALES_MANAGER reporting to another SALES_MANAGER
        assertThatThrownBy(() -> userService.createUser(buildCreateUser(
                "ISM2_" + tag, smRole.getId(), desigSm.getId(), sm1.getId())))
                .isInstanceOf(BadRequestException.class);

        // Invalid: SM_TL reporting to another SM_TL or SALES_MANAGER
        assertThatThrownBy(() -> userService.createUser(buildCreateUser(
                "ITL1_" + tag, smTlRole.getId(), desigTl.getId(), smTl1.getId())))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> userService.createUser(buildCreateUser(
                "ITL2_" + tag, smTlRole.getId(), desigTl.getId(), sm1.getId())))
                .isInstanceOf(BadRequestException.class);

        // Invalid: SM_HEAD reporting to SM_TL or another SM_HEAD
        assertThatThrownBy(() -> userService.createUser(buildCreateUser(
                "IH1_" + tag, smHeadRole.getId(), desigBh.getId(), smTl1.getId())))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> userService.createUser(buildCreateUser(
                "IH2_" + tag, smHeadRole.getId(), desigBh.getId(), smHead1.getId())))
                .isInstanceOf(BadRequestException.class);

        // Invalid: Changing SM_TL role while active SM reportees still exist
        UpdateUserRequest demoteTl = UpdateUserRequest.builder()
                .firstName(smTl1.getFirstName())
                .lastName(smTl1.getLastName())
                .email(smTl1.getEmail())
                .mobileNumber(smTl1.getMobileNumber())
                .departmentId(salesDept.getId())
                .designationId(desigTl.getId())
                .teamId(defaultTeam.getId())
                .roleId(smRole.getId())
                .status(Status.ACTIVE)
                .build();
        assertThatThrownBy(() -> userService.updateUser(smTl1.getId(), demoteTl))
                .isInstanceOf(BadRequestException.class);

        // M1: SM_TL with 0 reportees and existing SM_HEAD manager cannot change to SALES_MANAGER without a valid SM_TL manager
        User leafSmTl = createUser("TLL_" + tag, "LeafLeader", "Bose", smTlRole, desigTl, smHead1);
        UpdateUserRequest demoteLeafWithoutManager = UpdateUserRequest.builder()
                .firstName(leafSmTl.getFirstName())
                .lastName(leafSmTl.getLastName())
                .email(leafSmTl.getEmail())
                .mobileNumber(leafSmTl.getMobileNumber())
                .departmentId(salesDept.getId())
                .designationId(desigSm.getId())
                .teamId(defaultTeam.getId())
                .roleId(smRole.getId())
                .status(Status.ACTIVE)
                .build();
        assertThatThrownBy(() -> userService.updateUser(leafSmTl.getId(), demoteLeafWithoutManager))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("SM_TL");

        // M1: SM_TL -> SALES_MANAGER with valid SM_TL manager supplied succeeds
        UpdateUserRequest demoteLeafWithValidTl = UpdateUserRequest.builder()
                .firstName(leafSmTl.getFirstName())
                .lastName(leafSmTl.getLastName())
                .email(leafSmTl.getEmail())
                .mobileNumber(leafSmTl.getMobileNumber())
                .departmentId(salesDept.getId())
                .designationId(desigSm.getId())
                .teamId(defaultTeam.getId())
                .roleId(smRole.getId())
                .reportingManagerId(smTl1.getId())
                .status(Status.ACTIVE)
                .build();
        UserResponse demotedSm = userService.updateUser(leafSmTl.getId(), demoteLeafWithValidTl);
        assertThat(demotedSm.getReportingManagerId()).isEqualTo(smTl1.getId());
        assertThat(demotedSm.getRoleId()).isEqualTo(smRole.getId());

        // Strict SM_TL policy: changing SALES_MANAGER -> RELATIONSHIP_MANAGER while retaining SM_TL manager must fail
        User smForRoleChange = createUser("SMRC_" + tag, "RoleChange", "Rao", smRole, desigSm, smTl1);
        UpdateUserRequest smToRmKeepManager = UpdateUserRequest.builder()
                .firstName(smForRoleChange.getFirstName())
                .lastName(smForRoleChange.getLastName())
                .email(smForRoleChange.getEmail())
                .mobileNumber(smForRoleChange.getMobileNumber())
                .departmentId(salesDept.getId())
                .designationId(desigRm.getId())
                .teamId(defaultTeam.getId())
                .roleId(rmRole.getId())
                .status(Status.ACTIVE)
                .build();
        assertThatThrownBy(() -> userService.updateUser(smForRoleChange.getId(), smToRmKeepManager))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("SM_TL");

        // Changing SALES_MANAGER -> RELATIONSHIP_MANAGER with a valid non-Sales manager (desigBh=1 < desigRm=4) succeeds
        UpdateUserRequest smToRmValidManager = UpdateUserRequest.builder()
                .firstName(smForRoleChange.getFirstName())
                .lastName(smForRoleChange.getLastName())
                .email(smForRoleChange.getEmail())
                .mobileNumber(smForRoleChange.getMobileNumber())
                .departmentId(salesDept.getId())
                .designationId(desigRm.getId())
                .teamId(defaultTeam.getId())
                .roleId(rmRole.getId())
                .reportingManagerId(bhUser.getId())
                .status(Status.ACTIVE)
                .build();
        UserResponse changedToRm = userService.updateUser(smForRoleChange.getId(), smToRmValidManager);
        assertThat(changedToRm.getRoleId()).isEqualTo(rmRole.getId());
        assertThat(changedToRm.getReportingManagerId()).isEqualTo(bhUser.getId());

        // Unrelated role compatibility: RELATIONSHIP_MANAGER (level 4) -> SALES_MANAGER (level 2) still succeeds
        UserResponse createdRm = userService.createUser(buildCreateUser(
                "CRM_" + tag, rmRole.getId(), desigRm.getId(), sm1.getId()));
        assertThat(createdRm.getReportingManagerId()).isEqualTo(sm1.getId());

        // Cyclic reporting check (sequential + concurrent lock safety):
        // Use valid designation levels (SM=2, TL=3, RM=4) while testing cycle rejection
        User nodeA = userRepository.save(User.builder()
                .employeeCode("CA_" + tag)
                .firstName("CycleA").lastName("Test")
                .email("ca_" + tag.toLowerCase() + "@test.local")
                .mobileNumber("91" + String.format("%08d", Math.abs(UUID.randomUUID().hashCode() % 100000000L)))
                .password(passwordEncoder.encode("Test@1234"))
                .status(Status.ACTIVE).accountEnabled(true).credentialsNonExpired(true)
                .role(rmRole).designation(desigTl).department(salesDept).team(defaultTeam).gender(Gender.MALE).deleted(false)
                .build());
        User nodeB = userRepository.save(User.builder()
                .employeeCode("CB_" + tag)
                .firstName("CycleB").lastName("Test")
                .email("cb_" + tag.toLowerCase() + "@test.local")
                .mobileNumber("92" + String.format("%08d", Math.abs(UUID.randomUUID().hashCode() % 100000000L)))
                .password(passwordEncoder.encode("Test@1234"))
                .status(Status.ACTIVE).accountEnabled(true).credentialsNonExpired(true)
                .role(rmRole).designation(desigSm).department(salesDept).team(defaultTeam).gender(Gender.MALE).deleted(false)
                .build());

        // Sequential cycle check: A (TL=3) -> B (SM=2) succeeds; then updating B -> RM(4) with manager A (TL=3)
        // passes designation check (3 < 4) and MUST fail strictly in validateCyclicReporting
        userService.updateUser(nodeA.getId(), buildUpdateWithManager(nodeA, desigTl.getId(), nodeB.getId()));
        assertThatThrownBy(() -> userService.updateUser(nodeB.getId(), buildUpdateWithManager(nodeB, desigRm.getId(), nodeA.getId())))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Cyclic reporting");

        // Reset nodeA/nodeB for concurrent update test:
        // nodeA starts BH(1), nodeB starts SM(2); Thread 1 sets A -> TL(3) under B(SM=2), Thread 2 sets B -> TL(3) under A
        nodeA.setReportingManager(null);
        nodeA.setDesignation(desigBh);
        userRepository.save(nodeA);
        nodeB.setReportingManager(null);
        nodeB.setDesignation(desigSm);
        userRepository.save(nodeB);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> assignAtoB = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                userService.updateUser(nodeA.getId(), buildUpdateWithManager(nodeA, desigTl.getId(), nodeB.getId()));
                return true;
            } catch (Exception ex) {
                return false;
            }
        };
        Callable<Boolean> assignBtoA = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                userService.updateUser(nodeB.getId(), buildUpdateWithManager(nodeB, desigTl.getId(), nodeA.getId()));
                return true;
            } catch (Exception ex) {
                return false;
            }
        };
        try {
            Future<Boolean> f1 = pool.submit(assignAtoB);
            Future<Boolean> f2 = pool.submit(assignBtoA);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            boolean r1 = f1.get(15, TimeUnit.SECONDS);
            boolean r2 = f2.get(15, TimeUnit.SECONDS);
            // Sorted pessimistic locking guarantees at most ONE succeeds and zero cyclic state is saved
            assertThat(r1 && r2).isFalse();
            assertThat(r1 || r2).isTrue();
            Long aMgr = userRepository.findReportingManagerIdByUserIdAndDeletedFalse(nodeA.getId()).orElse(null);
            Long bMgr = userRepository.findReportingManagerIdByUserIdAndDeletedFalse(nodeB.getId()).orElse(null);
            assertThat(aMgr != null && bMgr != null).isFalse();
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("7. V59 adds SMH designation idempotently under SALES and preserves existing designations and hierarchy rules")
    void test07_v59SmhDesignationAndHierarchyPreservation() {
        List<String> versions = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1", String.class);
        assertThat(versions).contains("59");

        Long smhCodeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM designations WHERE UPPER(code) = 'SMH'", Long.class);
        Long smhNameCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM designations WHERE UPPER(name) = 'SALES MANAGEMENT HEAD'", Long.class);
        assertThat(smhCodeCount).isEqualTo(1L);
        assertThat(smhNameCount).isEqualTo(1L);

        Designation desigSmh = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SMH)
                .orElseThrow(() -> new AssertionError("SMH designation missing"));
        assertThat(desigSmh.getCode()).isEqualTo("SMH");
        assertThat(desigSmh.getName()).isEqualTo("Sales Management Head");
        assertThat(desigSmh.getDescription()).isEqualTo("Sales Management Head Designation");
        assertThat(desigSmh.getStatus()).isEqualTo(Status.ACTIVE);
        assertThat(desigSmh.getDeleted()).isFalse();
        assertThat(desigSmh.getHierarchyLevel()).isEqualTo(1);
        assertThat(desigSmh.getDepartment().getId()).isEqualTo(salesDept.getId());
        assertThat(salesDept.getCode()).isEqualTo("SALES");
        String smhDeptCode = jdbcTemplate.queryForObject(
                "SELECT dept.code FROM designations d JOIN departments dept ON dept.id = d.department_id WHERE UPPER(d.code) = 'SMH'",
                String.class);
        assertThat(smhDeptCode).isEqualTo("SALES");

        // Verify existing designations BH, TL, SM remain intact
        assertThat(desigBh.getName()).isEqualTo("Business Head");
        assertThat(desigBh.getHierarchyLevel()).isEqualTo(1);
        assertThat(desigBh.getStatus()).isEqualTo(Status.ACTIVE);
        assertThat(desigBh.getDepartment().getId()).isEqualTo(salesDept.getId());

        assertThat(desigTl.getName()).isEqualTo("Team Leader");
        assertThat(desigTl.getHierarchyLevel()).isEqualTo(3);
        assertThat(desigTl.getStatus()).isEqualTo(Status.ACTIVE);
        assertThat(desigTl.getDepartment().getId()).isEqualTo(salesDept.getId());

        assertThat(desigSm.getName()).isEqualTo("Sales Manager");
        assertThat(desigSm.getHierarchyLevel()).isEqualTo(2);
        assertThat(desigSm.getStatus()).isEqualTo(Status.ACTIVE);
        assertThat(desigSm.getDepartment().getId()).isEqualTo(salesDept.getId());

        // Verify SMH was not automatically assigned to existing non-test users
        Long nonTestSmhUsers = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE designation_id = ? AND employee_code NOT LIKE 'SMHU_%'",
                Long.class,
                desigSmh.getId());
        assertThat(nonTestSmhUsers).isZero();

        // Verify V59 SQL insert is idempotent when executed again
        int secondInsertRows = jdbcTemplate.update("""
                INSERT INTO designations (
                    code, name, description, remarks, department_id,
                    hierarchy_level, display_order, status, is_deleted, created_at, created_by
                )
                SELECT
                    'SMH', 'Sales Management Head', 'Sales Management Head Designation',
                    'Standardized Designation Master', d.id, 1, 8, 'ACTIVE', b'0', NOW(), 'SYSTEM'
                FROM departments d
                WHERE d.code = 'SALES'
                  AND d.is_deleted = b'0'
                  AND NOT EXISTS (
                      SELECT 1
                      FROM designations existing
                      WHERE existing.code = 'SMH'
                         OR existing.name = 'Sales Management Head'
                  )
                LIMIT 1
                """);
        assertThat(secondInsertRows).isZero();

        // Valid chain using SMH designation: SM_HEAD (SMH) -> BUSINESS_HEAD (BH), SM_TL -> SM_HEAD (SMH), SALES_MANAGER -> SM_TL
        UserResponse createdSmhHead = userService.createUser(buildCreateUser(
                "SMHU_" + tag, smHeadRole.getId(), desigSmh.getId(), bhUser.getId()));
        assertThat(createdSmhHead.getDesignationId()).isEqualTo(desigSmh.getId());
        assertThat(createdSmhHead.getDesignationName()).isEqualTo("Sales Management Head");
        assertThat(createdSmhHead.getReportingManagerId()).isEqualTo(bhUser.getId());

        // Existing SM_HEAD user can also be updated to SMH designation while keeping valid executive reporting
        UserResponse updatedSmHead2 = userService.updateUser(
                smHead2.getId(), buildUpdateWithManager(smHead2, desigSmh.getId(), bhUser.getId()));
        assertThat(updatedSmHead2.getDesignationId()).isEqualTo(desigSmh.getId());
        assertThat(updatedSmHead2.getReportingManagerId()).isEqualTo(bhUser.getId());

        UserResponse createdTlUnderSmh = userService.createUser(buildCreateUser(
                "SMHTL_" + tag, smTlRole.getId(), desigTl.getId(), createdSmhHead.getId()));
        assertThat(createdTlUnderSmh.getReportingManagerId()).isEqualTo(createdSmhHead.getId());

        UserResponse createdSmUnderTl = userService.createUser(buildCreateUser(
                "SMHSM_" + tag, smRole.getId(), desigSm.getId(), createdTlUnderSmh.getId()));
        assertThat(createdSmUnderTl.getReportingManagerId()).isEqualTo(createdTlUnderSmh.getId());

        // Role-aware validation continues rejecting invalid SM_HEAD / SALES_MANAGER links with SMH
        User rmManager = createUser("RMM_" + tag, "RmMgr", "Test", rmRole, desigRm, bhUser);
        assertThatThrownBy(() -> userService.createUser(buildCreateUser(
                "SMH_INV1_" + tag, smHeadRole.getId(), desigSmh.getId(), rmManager.getId())))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> userService.createUser(buildCreateUser(
                "SMH_INV2_" + tag, smRole.getId(), desigSm.getId(), createdSmhHead.getId())))
                .isInstanceOf(BadRequestException.class);

        // Unrelated role hierarchy remains intact (RM level 4 -> BH level 1 allowed; RM level 4 -> RM level 4 rejected)
        UserResponse createdRmUnderBh = userService.createUser(buildCreateUser(
                "RMOK_" + tag, rmRole.getId(), desigRm.getId(), bhUser.getId()));
        assertThat(createdRmUnderBh.getReportingManagerId()).isEqualTo(bhUser.getId());
        assertThatThrownBy(() -> userService.createUser(buildCreateUser(
                "RMFAIL_" + tag, rmRole.getId(), desigRm.getId(), rmManager.getId())))
                .isInstanceOf(BadRequestException.class);
    }

    private CreateUserRequest buildCreateUser(String empCode, Long roleId, Long desigId, Long managerId) {
        return CreateUserRequest.builder()
                .employeeCode(empCode)
                .firstName("First" + empCode)
                .lastName("Last")
                .email(empCode.toLowerCase() + "@test.local")
                .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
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

    private UpdateUserRequest buildUpdateWithManager(User u, Long designationId, Long managerId) {
        return UpdateUserRequest.builder()
                .firstName(u.getFirstName())
                .lastName(u.getLastName())
                .email(u.getEmail())
                .mobileNumber(u.getMobileNumber())
                .departmentId(salesDept.getId())
                .designationId(designationId)
                .teamId(defaultTeam.getId())
                .roleId(u.getRole().getId())
                .reportingManagerId(managerId)
                .status(Status.ACTIVE)
                .build();
    }
}
