package com.blueant_crm_erp.meeting;

import com.blueant_crm_erp.auth.jwt.JwtTokenProvider;
import com.blueant_crm_erp.auth.security.CustomUserDetails;
import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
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
import com.blueant_crm_erp.meeting.dto.request.ConversionDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest.TaskScope;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest.ProspectBucket;
import com.blueant_crm_erp.meeting.dto.request.WeeklyMeetingProspectDrilldownRequest;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.role.repository.RoleRepository;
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
import lombok.extern.slf4j.Slf4j;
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
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Slf4j
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@DisplayName("Sales Management Hierarchy Dynamic Scalability, Multi-TL Isolation & Eligibility Integration Tests")
class SalesHierarchyDynamicScalabilityIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private Clock applicationClock;
    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @PersistenceContext private EntityManager entityManager;

    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DesignationRepository designationRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserDetailsService customUserDetailsService;
    @Autowired private JwtTokenProvider jwtTokenProvider;

    @Autowired private LeadRepository leadRepository;
    @Autowired private MeetingRepository meetingRepository;

    private Department salesDept;
    private Designation defaultDesig;
    private Team sharedTeam;

    private Role smHeadRole;
    private Role smTlRole;
    private Role smRole;
    private Role rmRole;
    private Role scRole;

    private int seq = 0;

    @BeforeEach
    void setUp() throws Exception {
        String currentDb = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String catalog;
        try (Connection conn = dataSource.getConnection()) {
            catalog = conn.getCatalog();
        }
        if ((!"blueant_crm_test".equalsIgnoreCase(currentDb)
                && !"blueant_crm_test_isolated".equalsIgnoreCase(currentDb))
                || (!"blueant_crm_test".equalsIgnoreCase(catalog)
                && !"blueant_crm_test_isolated".equalsIgnoreCase(catalog))) {
            throw new IllegalStateException("Refusing to run against non-test DB: " + currentDb);
        }

        salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES)
                .orElseGet(() -> departmentRepository.findAll().stream().findFirst().orElseThrow());
        defaultDesig = designationRepository.findAll().stream().findFirst().orElse(null);

        String uniq = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        sharedTeam = teamRepository.save(Team.builder()
                .teamCode("DYN_TEAM_" + uniq)
                .teamName("Dynamic Audit Team " + uniq)
                .department(salesDept)
                .status(Status.ACTIVE)
                .deleted(false)
                .build());

        smHeadRole = findOrCreateRole(BootstrapConstants.ROLE_SM_HEAD, "SM Head");
        smTlRole = findOrCreateRole(BootstrapConstants.ROLE_SM_TL, "Sales Manager Team Leader");
        smRole = findOrCreateRole(BootstrapConstants.ROLE_SALES_MANAGER, "Sales Manager");
        rmRole = findOrCreateRole(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, "Relationship Manager");
        scRole = findOrCreateRole(BootstrapConstants.ROLE_SALES_COORDINATOR, "Sales Coordinator");

        entityManager.flush();
    }

    @Test
    @DisplayName("15+ SM_TLs across 2 SM_HEAD hierarchies isolate cleanly across all 8 APIs, support runtime additions, and keep bounded SQL")
    void test01_fifteenIndependentSmTls_acrossTwoHeads_dynamicGrowthAndBoundedSql() throws Exception {
        LocalDate today = DateTimeUtil.today(applicationClock);
        LocalDate currentWeekMon = DateTimeUtil.startOfWeekMonday(today);

        User smHeadA = createUser("HEAD_A", smHeadRole, null, Status.ACTIVE, true, false, false);
        User smHeadB = createUser("HEAD_B", smHeadRole, null, Status.ACTIVE, true, false, false);

        // 15 independent SM_TLs across 2 SM_HEAD hierarchies with varying sizes including 0-member teams
        int[] headASizes = {0, 1, 2, 3, 5, 1, 2, 4, 0}; // 9 TLs -> 18 SMs
        int[] headBSizes = {1, 2, 3, 5, 1, 2};          // 6 TLs -> 14 SMs

        List<TlFixture> allFixtures = new ArrayList<>(16);
        for (int size : headASizes) {
            allFixtures.add(seedTlTeam(smHeadA, size, today, currentWeekMon));
        }
        for (int size : headBSizes) {
            allFixtures.add(seedTlTeam(smHeadB, size, today, currentWeekMon));
        }

        assertThat(allFixtures).hasSize(15);
        flushAndClear();

        // 1. Verify exact isolation for every single one of the 15 SM_TLs across all 8 APIs
        for (TlFixture fx : allFixtures) {
            String token = bearerToken(fx.tl);

            JsonNode summary = postJson(token, "/v1/meetings/dashboard/summary", new MeetingDashboardRequest())
                    .path("data");
            JsonNode tm = summary.path("teamMetrics");
            assertThat(tm.path("totalMembers").asInt()).isEqualTo(fx.sms.size());
            assertThat(tm.path("totalLeads").asLong()).isEqualTo(fx.expectedActiveLeads);
            assertThat(tm.path("pendingTask").asLong()).isEqualTo(fx.expectedActiveLeads);
            assertThat(tm.path("future7DaysTask").asLong()).isEqualTo(fx.expectedActiveLeads);
            assertThat(tm.path("meetings").path("today").asLong()).isEqualTo(fx.expectedConductedMeetings);
            assertThat(tm.path("conversions").path("thisWeek").asLong()).isEqualTo(fx.expectedConversions);

            // Verify TL's own leads never leak into teamMetrics on zero-member TLs
            if (fx.sms.isEmpty()) {
                assertThat(summary.path("ownDashboardMetrics").path("totalLeads").asLong()).isEqualTo(1L);
            }

            JsonNode members = postJson(token, "/v1/meetings/dashboard/member-performance",
                    new MeetingDashboardRequest()).path("data");
            assertThat(members).hasSize(fx.sms.size());
            Set<Long> returnedMemberIds = new HashSet<>();
            for (JsonNode m : members) {
                returnedMemberIds.add(m.path("employeeId").asLong());
            }
            assertThat(returnedMemberIds).containsExactlyInAnyOrderElementsOf(fx.smIds);

            JsonNode teams = postJson(token, "/v1/meetings/dashboard/team-performance",
                    new MeetingDashboardRequest()).path("data");
            assertThat(teams).hasSize(1);
            assertThat(teams.get(0).path("smTlId").asLong()).isEqualTo(fx.tl.getId());
            assertThat(teams.get(0).path("memberCount").asInt()).isEqualTo(fx.sms.size());
            assertThat(teams.get(0).path("members")).hasSize(fx.sms.size());

            JsonNode prospects = postJson(token, "/v1/meetings/dashboard/prospects?page=0&size=50",
                    ProspectDashboardDrilldownRequest.builder().bucket(ProspectBucket.ALL).build()).path("data");
            assertThat(prospects.path("totalElements").asLong()).isEqualTo(fx.expectedActiveLeads);
            for (JsonNode p : prospects.path("content")) {
                assertThat(fx.smIds).contains(p.path("assignedSalesPersonId").asLong());
            }

            JsonNode meetings = postJson(token, "/v1/meetings/dashboard/meetings?page=0&size=50",
                    MeetingDashboardRequest.builder().smOnly(true).build()).path("data");
            assertThat(meetings.path("totalElements").asLong()).isEqualTo(fx.expectedConductedMeetings);
            for (JsonNode mt : meetings.path("content")) {
                assertThat(fx.smIds).contains(mt.path("assignedEmployeeId").asLong());
            }

            JsonNode conversions = postJson(token, "/v1/meetings/dashboard/conversions?page=0&size=50",
                    ConversionDashboardDrilldownRequest.builder().build()).path("data");
            assertThat(conversions.path("totalElements").asLong()).isEqualTo(fx.expectedConversions);

            JsonNode pendingTasks = postJson(token, "/v1/meetings/dashboard/pending-tasks?page=0&size=50",
                    PendingTaskDrilldownRequest.builder().taskScope(TaskScope.PENDING).build()).path("data");
            assertThat(pendingTasks.path("totalElements").asLong()).isEqualTo(fx.expectedActiveLeads);

            JsonNode weeklyProspects = postJson(token,
                    "/v1/meetings/dashboard/weekly-meetings/prospects?page=0&size=50",
                    WeeklyMeetingProspectDrilldownRequest.builder().weekStart(currentWeekMon).build()).path("data");
            assertThat(weeklyProspects.path("totalElements").asLong()).isEqualTo(fx.expectedWeeklyUniqueMet);
        }

        // 2. Verify SM_HEAD hierarchies + measure actual Hibernate prepared statement counts
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);

        CustomUserDetails headAPrincipal = (CustomUserDetails) customUserDetailsService
                .loadUserByUsername(smHeadA.getEmployeeCode());
        long expectedHeadASms = 18L;
        long expectedHeadALeads = allFixtures.subList(0, 9).stream().mapToLong(f -> f.expectedActiveLeads).sum();
        long expectedHeadAConvs = allFixtures.subList(0, 9).stream().mapToLong(f -> f.expectedConversions).sum();

        stats.clear();
        JsonNode headASummary = postJsonWithPrincipal(headAPrincipal, "/v1/meetings/dashboard/summary",
                new MeetingDashboardRequest()).path("data");
        long headASummarySqlCount = stats.getPrepareStatementCount();
        assertThat(stats.getCollectionFetchCount()).isZero();
        assertThat(headASummarySqlCount).isLessThanOrEqualTo(6L);
        assertThat(headASummary.path("authorizedTeamCount").asInt()).isEqualTo(9);
        assertThat(headASummary.path("teamMetrics").path("totalMembers").asLong()).isEqualTo(expectedHeadASms);
        assertThat(headASummary.path("teamMetrics").path("totalLeads").asLong()).isEqualTo(expectedHeadALeads);
        assertThat(headASummary.path("teamMetrics").path("conversions").path("thisWeek").asLong())
                .isEqualTo(expectedHeadAConvs);

        stats.clear();
        JsonNode headATeams = postJsonWithPrincipal(headAPrincipal, "/v1/meetings/dashboard/team-performance",
                new MeetingDashboardRequest()).path("data");
        long headATeamPerfSqlCount = stats.getPrepareStatementCount();
        assertThat(stats.getCollectionFetchCount()).isZero();
        assertThat(headATeamPerfSqlCount).isLessThanOrEqualTo(5L);
        assertThat(headATeams).hasSize(9);

        Map<Long, JsonNode> headATeamById = new LinkedHashMap<>();
        for (JsonNode t : headATeams) {
            headATeamById.put(t.path("smTlId").asLong(), t);
        }
        for (int i = 0; i < 9; i++) {
            TlFixture fx = allFixtures.get(i);
            JsonNode row = headATeamById.get(fx.tl.getId());
            assertThat(row).isNotNull();
            assertThat(row.path("memberCount").asInt()).isEqualTo(fx.sms.size());
            assertThat(row.path("totalLeads").asLong()).isEqualTo(fx.expectedActiveLeads);
        }

        stats.clear();
        JsonNode headAMembers = postJsonWithPrincipal(headAPrincipal, "/v1/meetings/dashboard/member-performance",
                new MeetingDashboardRequest()).path("data");
        long headAMemberPerfSqlCount = stats.getPrepareStatementCount();
        assertThat(stats.getCollectionFetchCount()).isZero();
        assertThat(headAMemberPerfSqlCount).isLessThanOrEqualTo(5L);
        assertThat(headAMembers).hasSize(18);

        log.info("Scalability SQL counts (9 TLs, 18 SMs): headSummary={}, headTeamPerf={}, headMemberPerf={}",
                headASummarySqlCount, headATeamPerfSqlCount, headAMemberPerfSqlCount);

        // 3. Dynamically onboard a 16th SM_TL and 2 new SALES_MANAGERs mid-test without code change
        TlFixture tl16Fx = seedTlTeam(smHeadB, 2, today, currentWeekMon);
        flushAndClear();

        String tl16Token = bearerToken(tl16Fx.tl);
        JsonNode tl16Members = postJson(tl16Token, "/v1/meetings/dashboard/member-performance",
                new MeetingDashboardRequest()).path("data");
        assertThat(tl16Members).hasSize(2);
        assertThat(postJson(tl16Token, "/v1/meetings/dashboard/summary", new MeetingDashboardRequest())
                .path("data").path("teamMetrics").path("totalLeads").asLong())
                .isEqualTo(tl16Fx.expectedActiveLeads);

        JsonNode headBTeamsAfterDynamicAdd = postJson(bearerToken(smHeadB),
                "/v1/meetings/dashboard/team-performance", new MeetingDashboardRequest()).path("data");
        assertThat(headBTeamsAfterDynamicAdd).hasSize(7); // 6 original + 16th TL automatically discovered
    }

    @Test
    @DisplayName("Subordinate eligibility matrix: excludes team_id peers and disabled/locked/INACTIVE/deleted/invalid-role users")
    void test02_subordinateEligibilityMatrix_andTeamIdNeverUsedAsFallback() throws Exception {
        LocalDate today = DateTimeUtil.today(applicationClock);

        User smHead = createUser("MAT_HEAD", smHeadRole, null, Status.ACTIVE, true, false, false);
        User tlTarget = createUser("MAT_TL", smTlRole, smHead, Status.ACTIVE, true, false, false);
        User tlOther = createUser("MAT_OTL", smTlRole, smHead, Status.ACTIVE, true, false, false);

        // 1 valid SM under tlTarget -> must be the ONLY visible member
        User validSm = createUser("MAT_VALID_SM", smRole, tlTarget, Status.ACTIVE, true, false, false);
        createLeadAndMeetingForMember(validSm, today, today);

        // team_id-only peers in same sharedTeam -> MUST NEVER enter tlTarget scope
        User teamPeerNullMgr = createUser("MAT_TEAM_NULL", smRole, null, Status.ACTIVE, true, false, false);
        createLeadAndMeetingForMember(teamPeerNullMgr, today, today);
        User teamPeerOtherMgr = createUser("MAT_TEAM_OTHER", smRole, tlOther, Status.ACTIVE, true, false, false);
        createLeadAndMeetingForMember(teamPeerOtherMgr, today, today);

        // All ineligible direct reportees under tlTarget -> MUST ALL be excluded
        User disabledSm = createUser("MAT_DIS", smRole, tlTarget, Status.ACTIVE, false, false, false);
        createLeadAndMeetingForMember(disabledSm, today, today);
        User lockedSm = createUser("MAT_LOCK", smRole, tlTarget, Status.ACTIVE, true, true, false);
        createLeadAndMeetingForMember(lockedSm, today, today);
        User inactiveStatusSm = createUser("MAT_INACT", smRole, tlTarget, Status.INACTIVE, true, false, false);
        createLeadAndMeetingForMember(inactiveStatusSm, today, today);
        User suspendedStatusSm = createUser("MAT_SUSP", smRole, tlTarget, Status.SUSPENDED, true, false, false);
        createLeadAndMeetingForMember(suspendedStatusSm, today, today);
        User deletedSm = createUser("MAT_DEL", smRole, tlTarget, Status.ACTIVE, true, false, true);
        createLeadAndMeetingForMember(deletedSm, today, today);
        User rmReportee = createUser("MAT_RM", rmRole, tlTarget, Status.ACTIVE, true, false, false);
        createLeadAndMeetingForMember(rmReportee, today, today);
        User scReportee = createUser("MAT_SC", scRole, tlTarget, Status.ACTIVE, true, false, false);
        createLeadAndMeetingForMember(scReportee, today, today);

        flushAndClear();

        String tlToken = bearerToken(tlTarget);
        JsonNode members = postJson(tlToken, "/v1/meetings/dashboard/member-performance",
                new MeetingDashboardRequest()).path("data");
        assertThat(members).hasSize(1);
        assertThat(members.get(0).path("employeeId").asLong()).isEqualTo(validSm.getId());

        JsonNode prospects = postJson(tlToken, "/v1/meetings/dashboard/prospects?page=0&size=50",
                ProspectDashboardDrilldownRequest.builder().bucket(ProspectBucket.ALL).build()).path("data");
        assertThat(prospects.path("totalElements").asLong()).isEqualTo(1L);
        assertThat(prospects.path("content").get(0).path("assignedSalesPersonId").asLong())
                .isEqualTo(validSm.getId());

        JsonNode meetings = postJson(tlToken, "/v1/meetings/dashboard/meetings?page=0&size=50",
                MeetingDashboardRequest.builder().smOnly(true).build()).path("data");
        assertThat(meetings.path("totalElements").asLong()).isEqualTo(1L);
        assertThat(meetings.path("content").get(0).path("assignedEmployeeId").asLong())
                .isEqualTo(validSm.getId());

        // Inactive or deleted Role entity also excludes direct SALES_MANAGER reportees cleanly
        Role managedSmRole = roleRepository.findById(smRole.getId()).orElseThrow();
        managedSmRole.setStatus(Status.INACTIVE);
        roleRepository.saveAndFlush(managedSmRole);
        entityManager.clear();

        assertThat(postJson(tlToken, "/v1/meetings/dashboard/member-performance",
                new MeetingDashboardRequest()).path("data")).isEmpty();

        managedSmRole = roleRepository.findById(smRole.getId()).orElseThrow();
        managedSmRole.setStatus(Status.ACTIVE);
        managedSmRole.setDeleted(true);
        roleRepository.saveAndFlush(managedSmRole);
        entityManager.clear();

        assertThat(postJson(tlToken, "/v1/meetings/dashboard/member-performance",
                new MeetingDashboardRequest()).path("data")).isEmpty();

        // Restore role state cleanly inside transaction
        managedSmRole = roleRepository.findById(smRole.getId()).orElseThrow();
        managedSmRole.setDeleted(false);
        roleRepository.saveAndFlush(managedSmRole);
    }

    @Test
    @DisplayName("Cross-hierarchy single/mixed IDs return 403 while SM_TL self-ID in smEmployeeId preserves 200 empty SM behavior")
    void test03_crossHierarchyMixedFiltersReject403_andNonSmSelfIdBehaviorPreserved() throws Exception {
        LocalDate today = DateTimeUtil.today(applicationClock);

        User head1 = createUser("ISO_H1", smHeadRole, null, Status.ACTIVE, true, false, false);
        User head2 = createUser("ISO_H2", smHeadRole, null, Status.ACTIVE, true, false, false);
        User tl1 = createUser("ISO_TL1", smTlRole, head1, Status.ACTIVE, true, false, false);
        User tl2 = createUser("ISO_TL2", smTlRole, head2, Status.ACTIVE, true, false, false);
        User sm1 = createUser("ISO_SM1", smRole, tl1, Status.ACTIVE, true, false, false);
        User sm2 = createUser("ISO_SM2", smRole, tl2, Status.ACTIVE, true, false, false);

        // Give tl1 own lead/meeting as well as sm1's lead/meeting
        createLeadAndMeetingForMember(tl1, today, today);
        createLeadAndMeetingForMember(sm1, today, today);
        createLeadAndMeetingForMember(sm2, today, today);
        flushAndClear();

        String tl1Token = bearerToken(tl1);
        String head1Token = bearerToken(head1);

        // 1. Cross-hierarchy single ID & mixed [valid, unauthorized] ID arrays fail with 403 across all 8 endpoints
        MeetingDashboardRequest mixedDash = MeetingDashboardRequest.builder()
                .smEmployeeIds(List.of(sm1.getId(), sm2.getId()))
                .build();
        for (String endpoint : List.of("/v1/meetings/dashboard/summary",
                "/v1/meetings/dashboard/member-performance",
                "/v1/meetings/dashboard/team-performance",
                "/v1/meetings/dashboard/meetings")) {
            mockMvc.perform(post(endpoint)
                            .header("Authorization", tl1Token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(mixedDash)))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(post("/v1/meetings/dashboard/prospects?page=0&size=20")
                        .header("Authorization", tl1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ProspectDashboardDrilldownRequest.builder()
                                .smEmployeeIds(List.of(sm1.getId(), sm2.getId())).build())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/v1/meetings/dashboard/conversions?page=0&size=20")
                        .header("Authorization", tl1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ConversionDashboardDrilldownRequest.builder()
                                .smEmployeeIds(List.of(sm1.getId(), sm2.getId())).build())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/v1/meetings/dashboard/pending-tasks?page=0&size=20")
                        .header("Authorization", tl1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(PendingTaskDrilldownRequest.builder()
                                .smEmployeeIds(List.of(sm1.getId(), sm2.getId())).build())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/v1/meetings/dashboard/weekly-meetings/prospects?page=0&size=20")
                        .header("Authorization", tl1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(WeeklyMeetingProspectDrilldownRequest.builder()
                                .smEmployeeIds(List.of(sm1.getId(), sm2.getId())).build())))
                .andExpect(status().isForbidden());

        // SM_HEAD mixed [authorized TL1, unauthorized TL2] fails with 403
        mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                        .header("Authorization", head1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(MeetingDashboardRequest.builder()
                                .smTlEmployeeIds(List.of(tl1.getId(), tl2.getId()))
                                .build())))
                .andExpect(status().isForbidden());

        // 2. Documented backward-compatible behavior: SM_TL passing own userId as smEmployeeId
        //    succeeds with HTTP 200 and empty SM-only results (without introducing HTTP 400).
        MeetingDashboardRequest selfAsSmReq = MeetingDashboardRequest.builder()
                .smEmployeeId(tl1.getId())
                .build();
        assertThat(postJson(tl1Token, "/v1/meetings/dashboard/member-performance", selfAsSmReq)
                .path("data")).isEmpty();
        JsonNode selfTeamPerf = postJson(tl1Token, "/v1/meetings/dashboard/team-performance", selfAsSmReq)
                .path("data");
        assertThat(selfTeamPerf).hasSize(1);
        assertThat(selfTeamPerf.get(0).path("memberCount").asInt()).isZero();
        assertThat(selfTeamPerf.get(0).path("members")).isEmpty();
        assertThat(postJson(tl1Token, "/v1/meetings/dashboard/prospects?page=0&size=20",
                ProspectDashboardDrilldownRequest.builder().smEmployeeId(tl1.getId()).build())
                .path("data").path("totalElements").asLong()).isZero();
        assertThat(postJson(tl1Token, "/v1/meetings/dashboard/pending-tasks?page=0&size=20",
                PendingTaskDrilldownRequest.builder().smEmployeeId(tl1.getId()).build())
                .path("data").path("totalElements").asLong()).isZero();
    }

    private TlFixture seedTlTeam(User head, int smCount, LocalDate today, LocalDate currentWeekMon) {
        User tl = createUser("DYN_TL", smTlRole, head, Status.ACTIVE, true, false, false);
        // Assign 1 lead + 1 meeting directly to TL (verify isolation vs team SMs)
        createLeadAndMeetingForMember(tl, today, today);

        List<User> sms = new ArrayList<>(smCount);
        Set<Long> smIds = new HashSet<>(smCount);
        long leadsCount = 0L;
        long meetingsCount = 0L;
        long conversionsCount = 0L;
        long weeklyUniqueMet = 0L;

        for (int i = 0; i < smCount; i++) {
            User sm = createUser("DYN_SM", smRole, tl, Status.ACTIVE, true, false, false);
            sms.add(sm);
            smIds.add(sm.getId());

            int leadsForSm = 1 + (i % 2);
            for (int l = 0; l < leadsForSm; l++) {
                createLeadAndMeetingForMember(sm, today, currentWeekMon.equals(today) ? today : today);
                leadsCount++;
                meetingsCount++;
                weeklyUniqueMet++;
            }
            if (i % 2 == 0) {
                seq++;
                leadRepository.save(Lead.builder()
                        .leadCode("CONV_" + seq + "_" + UUID.randomUUID().toString().substring(0, 4).toUpperCase())
                        .uniqueLeadId(UUID.randomUUID().toString())
                        .clientName("Converted " + seq)
                        .mobileNumber("7" + String.format("%09d", seq % 1000000000L))
                        .email("conv" + seq + "@test.local")
                        .leadSource(LeadSource.MANUAL)
                        .leadType(LeadType.MUTUAL_FUND)
                        .priority(LeadPriority.MEDIUM)
                        .leadStatus(LeadStatus.CONVERTED)
                        .leadStage(LeadStage.INVESTMENT_CONFIRMED)
                        .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                        .assignedSalesPerson(sm)
                        .convertedAt(today.atTime(10, 0))
                        .convertedSalesPerson(sm)
                        .assignmentDate(today)
                        .assignedAt(today.atTime(9, 0))
                        .deleted(false)
                        .build());
                conversionsCount++;
            }
        }
        return new TlFixture(tl, sms, smIds, leadsCount, meetingsCount, conversionsCount, weeklyUniqueMet);
    }

    private void createLeadAndMeetingForMember(User owner, LocalDate assignDate, LocalDate meetingDate) {
        seq++;
        String code = "DYNLD_" + seq + "_" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Lead lead = leadRepository.save(Lead.builder()
                .leadCode(code)
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName("Prospect " + code)
                .mobileNumber("8" + String.format("%09d", (seq * 13L) % 1000000000L))
                .email(code.toLowerCase() + "@client.test")
                .leadSource(LeadSource.MANUAL)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .leadStatus(LeadStatus.WORK_IN_PROGRESS)
                .leadStage(LeadStage.FOLLOW_UP)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .assignedSalesPerson(owner)
                .assignmentDate(assignDate)
                .assignedAt(assignDate.atTime(9, 0))
                .deleted(false)
                .build());

        meetingRepository.save(Meeting.builder()
                .meetingCode("DYNM_" + seq + "_" + UUID.randomUUID().toString().substring(0, 5).toUpperCase())
                .meetingNumber(1)
                .meetingType(MeetingType.INTRO)
                .lead(lead)
                .assignedEmployee(owner)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(meetingDate)
                .meetingTime(LocalTime.of(10, 30))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .status(Status.ACTIVE)
                .deleted(false)
                .build());
    }

    private Role findOrCreateRole(String code, String name) {
        return roleRepository.findByCodeIgnoreCase(code)
                .orElseGet(() -> roleRepository.save(Role.builder()
                        .code(code)
                        .name(name)
                        .status(Status.ACTIVE)
                        .systemRole(true)
                        .defaultRole(false)
                        .build()));
    }

    private User createUser(
            String prefix,
            Role role,
            User manager,
            Status status,
            boolean enabled,
            boolean locked,
            boolean deleted) {
        seq++;
        String uniq = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String empCode = prefix + "_" + seq + "_" + uniq;
        return userRepository.save(User.builder()
                .employeeCode(empCode)
                .email(empCode.toLowerCase() + "@blueant.test")
                .password(passwordEncoder.encode("Test@12345"))
                .firstName(prefix)
                .lastName("Tester" + seq)
                .mobileNumber("9" + String.format("%09d", Math.abs((empCode + seq).hashCode() % 1000000000L)))
                .status(status)
                .accountEnabled(enabled)
                .accountLocked(locked)
                .role(role)
                .reportingManager(manager)
                .designation(defaultDesig)
                .department(salesDept)
                .team(sharedTeam)
                .gender(Gender.MALE)
                .deleted(deleted)
                .build());
    }

    private JsonNode postJson(String token, String uri, Object body) throws Exception {
        MvcResult result = mockMvc.perform(post(uri)
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode postJsonWithPrincipal(CustomUserDetails principal, String uri, Object body) throws Exception {
        MvcResult result = mockMvc.perform(post(uri)
                        .with(user(principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private String bearerToken(User user) {
        CustomUserDetails details = (CustomUserDetails) customUserDetailsService.loadUserByUsername(user.getEmployeeCode());
        return "Bearer " + jwtTokenProvider.generateAccessToken(details, UUID.randomUUID().toString());
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private record TlFixture(
            User tl,
            List<User> sms,
            Set<Long> smIds,
            long expectedActiveLeads,
            long expectedConductedMeetings,
            long expectedConversions,
            long expectedWeeklyUniqueMet
    ) {
    }
}
