package com.blueant_crm_erp.meeting;

import com.blueant_crm_erp.auth.jwt.JwtTokenProvider;
import com.blueant_crm_erp.auth.security.CustomUserDetails;
import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.lead.dto.request.ConvertLeadRequest;
import com.blueant_crm_erp.lead.dto.request.CreateLeadRequest;
import com.blueant_crm_erp.lead.dto.request.UpdateLeadStatusRequest;
import com.blueant_crm_erp.lead.dto.response.LeadResponse;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.lead.enums.DuplicateLeadStatus;
import com.blueant_crm_erp.lead.enums.LeadPriority;
import com.blueant_crm_erp.lead.enums.LeadSource;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.lead.enums.LeadType;
import com.blueant_crm_erp.lead.repository.LeadRepository;
import com.blueant_crm_erp.lead.service.LeadService;
import com.blueant_crm_erp.meeting.dto.projection.WeeklyCountProjection;
import com.blueant_crm_erp.meeting.dto.request.ConversionDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest.TaskScope;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest.TaskType;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest.ProspectBucket;
import com.blueant_crm_erp.meeting.dto.request.WeeklyMeetingProspectDrilldownRequest;
import com.blueant_crm_erp.meeting.specification.SalesDashboardCriteria;
import com.blueant_crm_erp.meeting.specification.SalesDashboardDateUtil;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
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
import java.time.YearMonth;
import java.util.List;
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
@DisplayName("Sales TL Dashboard Aggregation, Conversion Attribution & Drill-Down Parity Integration Tests")
class SalesTlDashboardAggregationIntegrationTest {

        @Autowired
        private MockMvc mockMvc;
        @Autowired
        private ObjectMapper objectMapper;
        @Autowired
        private Clock applicationClock;
        @Autowired
        private DataSource dataSource;
        @Autowired
        private JdbcTemplate jdbcTemplate;
        @Autowired
        private EntityManagerFactory entityManagerFactory;
        @PersistenceContext
        private EntityManager entityManager;

        @Autowired
        private UserRepository userRepository;
        @Autowired
        private RoleRepository roleRepository;
        @Autowired
        private DepartmentRepository departmentRepository;
        @Autowired
        private DesignationRepository designationRepository;
        @Autowired
        private TeamRepository teamRepository;
        @Autowired
        private PasswordEncoder passwordEncoder;
        @Autowired
        private UserDetailsService customUserDetailsService;
        @Autowired
        private JwtTokenProvider jwtTokenProvider;

        @Autowired
        private LeadService leadService;
        @Autowired
        private LeadRepository leadRepository;
        @Autowired
        private MeetingRepository meetingRepository;
        @Autowired
        private MeetingVerificationRepository meetingVerificationRepository;

        private Department salesDept;
        private Designation defaultDesig;
        private Team defaultTeam;

        private Role smHeadRole;
        private Role smTlRole;
        private Role smRole;
        private Role rmRole;
        private Role scRole;

        private User smHead;
        private User smTl1;
        private User sm1;
        private User sm2;
        private User rmUnderTl1;
        private User scUnderTl1;
        private User disabledSmUnderTl1;
        private User lockedSmUnderTl1;
        private User otherTl;
        private User otherSm;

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
                defaultTeam = teamRepository.findAll().stream().findFirst().orElse(null);

                smHeadRole = findOrCreateRole(BootstrapConstants.ROLE_SM_HEAD, "SM Head");
                smTlRole = findOrCreateRole(BootstrapConstants.ROLE_SM_TL, "Sales Manager TL");
                smRole = findOrCreateRole(BootstrapConstants.ROLE_SALES_MANAGER, "Sales Manager");
                rmRole = findOrCreateRole(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, "Relationship Manager");
                scRole = findOrCreateRole(BootstrapConstants.ROLE_SALES_COORDINATOR, "Sales Coordinator");

                smHead = createUser("HEAD", smHeadRole, null, true, false);
                smTl1 = createUser("TL1", smTlRole, smHead, true, false);
                sm1 = createUser("SM1", smRole, smTl1, true, false);
                sm2 = createUser("SM2", smRole, smTl1, true, false);

                // Eligible-member exclusion fixtures under smTl1
                rmUnderTl1 = createUser("RM1", rmRole, smTl1, true, false);
                scUnderTl1 = createUser("SC1", scRole, smTl1, true, false);
                disabledSmUnderTl1 = createUser("DISSM", smRole, smTl1, false, false);
                lockedSmUnderTl1 = createUser("LCKSM", smRole, smTl1, true, true);

                // Second TL team for SM_HEAD hierarchy & cross-hierarchy 403 checks
                otherTl = createUser("TL2", smTlRole, smHead, true, false);
                otherSm = createUser("SM3", smRole, otherTl, true, false);

                entityManager.flush();
        }

        @Test
        void hierarchyScope_excludesCallerRmScAndInactiveUsers_andRejectsCrossHierarchyFilter() throws Exception {
                LocalDate today = DateTimeUtil.today(applicationClock);

                // Create 1 eligible prospect each for sm1 and smTl1 (caller own) + 1 for RM
                // under smTl1 + 1 for disabled SM
                createLeadAssigned(sm1, "SM1_Lead", LeadStatus.ASSIGNED, DuplicateLeadStatus.ORIGINAL, today, null,
                                false);
                createLeadAssigned(smTl1, "TL1_OwnLead", LeadStatus.ASSIGNED, DuplicateLeadStatus.ORIGINAL, today, null,
                                false);
                createLeadAssigned(rmUnderTl1, "RM_Lead", LeadStatus.ASSIGNED, DuplicateLeadStatus.ORIGINAL, today,
                                null, false);
                createLeadAssigned(disabledSmUnderTl1, "DisabledSM_Lead", LeadStatus.ASSIGNED,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createLeadAssigned(otherSm, "OtherTL_SM_Lead", LeadStatus.ASSIGNED, DuplicateLeadStatus.ORIGINAL, today,
                                null, false);

                flushAndClear();

                String tlToken = bearerToken(smTl1);
                JsonNode summary = postJson(tlToken, "/v1/meetings/dashboard/summary", new MeetingDashboardRequest());

                JsonNode teamMetrics = summary.path("data").path("teamMetrics");
                JsonNode ownDashboardMetrics = summary.path("data").path("ownDashboardMetrics");

                // Total Members must be strictly active, enabled, unlocked direct
                // SALES_MANAGERs (sm1 & sm2) = 2
                assertThat(teamMetrics.path("totalMembers").asInt()).isEqualTo(2);
                // Team totalLeads excludes smTl1's own lead, RM lead, Disabled SM lead, and
                // otherSm's lead
                assertThat(teamMetrics.path("totalLeads").asLong()).isEqualTo(1L);
                assertThat(teamMetrics.path("pendingLeads").asLong()).isEqualTo(1L);
                assertThat(teamMetrics.path("pendingTask").asLong()).isEqualTo(1L);

                // Caller own metrics stay cleanly separated
                assertThat(ownDashboardMetrics.path("totalMembers").asInt()).isEqualTo(1);
                assertThat(ownDashboardMetrics.path("totalLeads").asLong()).isEqualTo(1L);
                assertThat(ownDashboardMetrics.path("pendingTask").asLong()).isEqualTo(1L);

                // Member performance returns strictly sm1 and sm2 (not rmUnderTl1, scUnderTl1,
                // disabledSm, lockedSm, smTl1)
                JsonNode members = postJson(tlToken, "/v1/meetings/dashboard/member-performance",
                                new MeetingDashboardRequest())
                                .path("data");
                assertThat(members.size()).isEqualTo(2);
                assertThat(members).extracting(n -> n.path("employeeId").asLong())
                                .containsExactlyInAnyOrder(sm1.getId(), sm2.getId());

                // SM_HEAD sees both smTl1 (2 members, 1 lead) and otherTl (1 member, 1 lead)
                String headToken = bearerToken(smHead);
                JsonNode headSummary = postJson(headToken, "/v1/meetings/dashboard/summary",
                                new MeetingDashboardRequest());
                assertThat(headSummary.path("data").path("teamMetrics").path("totalMembers").asInt()).isEqualTo(3);
                assertThat(headSummary.path("data").path("teamMetrics").path("totalLeads").asLong()).isEqualTo(2L);
                assertThat(headSummary.path("data").path("teamMetrics").path("pendingTask").asLong()).isEqualTo(2L);

                // Cross-hierarchy filter (smTl1 requesting otherSm) must fail with 403 across
                // summary & drill-downs
                MeetingDashboardRequest crossSummary = MeetingDashboardRequest.builder().smEmployeeId(otherSm.getId())
                                .build();
                mockMvc.perform(post("/v1/meetings/dashboard/summary")
                                .header("Authorization", tlToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(crossSummary)))
                                .andExpect(status().isForbidden());

                ProspectDashboardDrilldownRequest crossProspect = ProspectDashboardDrilldownRequest.builder()
                                .smEmployeeId(otherSm.getId()).build();
                mockMvc.perform(post("/v1/meetings/dashboard/prospects?page=0&size=20")
                                .header("Authorization", tlToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(crossProspect)))
                                .andExpect(status().isForbidden());

                ConversionDashboardDrilldownRequest crossConv = ConversionDashboardDrilldownRequest.builder()
                                .smTlEmployeeId(otherTl.getId()).build();
                mockMvc.perform(post("/v1/meetings/dashboard/conversions?page=0&size=20")
                                .header("Authorization", tlToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(crossConv)))
                                .andExpect(status().isForbidden());
        }

        @Test
        void overdueBoundary_lastUpdatedFallback_excludedStatuses_30DayAnd4Plus_matchDrilldownTotalElements()
                        throws Exception {
                LocalDate today = DateTimeUtil.today(applicationClock);

                // Lead A (sm1): active SCHEDULED task + verified COMPLETED ONLINE meeting 16
                // days ago -> OVERDUE (0 in 30d) -> WAIT 16d IS inside 30d!
                Lead leadA = createLeadAssigned(sm1, "ActiveVerified16d", LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL,
                                today, today.atTime(9, 0), false);
                Meeting mA1 = createMeeting(leadA, sm1, 1, MeetingMode.ONLINE, today.minusDays(16),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                createVerification(mA1, VerificationStatus.VERIFIED, today.minusDays(16).atTime(15, 0));
                createMeeting(leadA, sm1, 2, MeetingMode.PHYSICAL, today.plusDays(2),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);

                // Lead B (sm1): active RESCHEDULED task + verified NOT_CONDUCTED PHONE meeting
                // 15 days ago -> PENDING (exactly 15d != overdue), 0 conducted in 30d (NOT_MET)
                Lead leadB = createLeadAssigned(sm1, "ActiveVerifiedNotConducted15d", LeadStatus.FOLLOW_UP_PENDING,
                                DuplicateLeadStatus.ORIGINAL,
                                today.minusDays(25), today.minusDays(25).atTime(10, 0), false);
                Meeting mB1 = createMeeting(leadB, sm1, 1, MeetingMode.PHONE, today.minusDays(15),
                                MeetingStatus.NOT_CONDUCTED, MeetingConductStatus.NOT_CONDUCTED);
                createVerification(mB1, VerificationStatus.VERIFIED, today.minusDays(15).atTime(12, 0));
                createMeeting(leadB, sm1, 2, MeetingMode.PHONE, today.plusDays(1),
                                MeetingStatus.RESCHEDULED, MeetingConductStatus.NOT_CONDUCTED);

                // Lead C (sm1): NO active meeting task, assignmentDate = 16 days ago,
                // historical unverified meeting -> uses assignmentDate -> OVERDUE, NOT_MET_30D
                // (since unverified/cancelled historical)
                Lead leadC = createLeadAssigned(sm1, "NoTaskAssignment16d", LeadStatus.ASSIGNED,
                                DuplicateLeadStatus.ORIGINAL,
                                today.minusDays(16), today.minusDays(10).atTime(10, 0), false);
                createMeeting(leadC, sm1, 1, MeetingMode.PHYSICAL, today.minusDays(10),
                                MeetingStatus.CANCELLED, MeetingConductStatus.NOT_CONDUCTED);

                // Lead D (sm1): NO active meeting task, assignmentDate = null, assignedAt = 15
                // days ago -> uses assignedAt -> PENDING, ONCE_MET_30D
                Lead leadD = createLeadAssigned(sm1, "FallbackAssignedAt15d", LeadStatus.CONTACTED,
                                DuplicateLeadStatus.ORIGINAL,
                                null, today.minusDays(15).atTime(8, 30), false);
                createMeeting(leadD, sm1, 1, MeetingMode.PHONE, today.minusDays(12),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);

                // Lead E (sm2): undated (assignmentDate=null, assignedAt=null) + 4 completed
                // CONDUCTED meetings (3 within 30d, 1 older) -> PENDING, TWICE_OR_MORE_MET_30D,
                // FOUR_PLUS_MEETINGS
                Lead leadE = createLeadAssigned(sm2, "UndatedFourPlus", LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL,
                                null, null, false);
                createMeeting(leadE, sm2, 1, MeetingMode.PHYSICAL, today.minusMonths(2).withDayOfMonth(5),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                createMeeting(leadE, sm2, 2, MeetingMode.ONLINE, today.minusDays(25),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                createMeeting(leadE, sm2, 3, MeetingMode.PHONE, today.minusDays(10),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                createMeeting(leadE, sm2, 4, MeetingMode.PHYSICAL, today,
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);

                // Lead F (sm2): meetingNumber = 5, but ONLY 1 CONDUCTED (rest
                // CANCELLED/SCHEDULED) -> must NOT count in 4+!
                Lead leadF = createLeadAssigned(sm2, "Seq5Only1Conducted", LeadStatus.MEETING_SCHEDULED,
                                DuplicateLeadStatus.ORIGINAL,
                                today, today.atTime(9, 0), false);
                createMeeting(leadF, sm2, 1, MeetingMode.PHYSICAL, today.minusDays(28), MeetingStatus.CANCELLED,
                                MeetingConductStatus.NOT_CONDUCTED);
                createMeeting(leadF, sm2, 5, MeetingMode.ONLINE, today.minusDays(5), MeetingStatus.COMPLETED,
                                MeetingConductStatus.CONDUCTED);
                createMeeting(leadF, sm2, 6, MeetingMode.PHONE, today.plusDays(3), MeetingStatus.SCHEDULED,
                                MeetingConductStatus.NOT_CONDUCTED);

                // Excluded prospects (must be ignored identically everywhere)
                createLeadAssigned(sm1, "ExclAlreadyClient", LeadStatus.ALREADY_CLIENT, DuplicateLeadStatus.ORIGINAL,
                                today, null, false);
                createLeadAssigned(sm1, "ExclRemoved", LeadStatus.REMOVED, DuplicateLeadStatus.ORIGINAL, today, null,
                                false);
                createLeadAssigned(sm1, "ExclNotInterested", LeadStatus.NOT_INTERESTED, DuplicateLeadStatus.ORIGINAL,
                                today, null, false);
                createLeadAssigned(sm1, "ExclLost", LeadStatus.LOST, DuplicateLeadStatus.ORIGINAL, today, null, false);
                createLeadAssigned(sm1, "ExclDupStatus", LeadStatus.DUPLICATE, DuplicateLeadStatus.ORIGINAL, today,
                                null, false);
                createLeadAssigned(sm1, "ExclDupFlag", LeadStatus.ASSIGNED, DuplicateLeadStatus.DUPLICATE, today, null,
                                false);
                createLeadAssigned(sm1, "ExclDeleted", LeadStatus.ASSIGNED, DuplicateLeadStatus.ORIGINAL, today, null,
                                true);

                flushAndClear();

                String tlToken = bearerToken(smTl1);
                CustomUserDetails tlPrincipal = (CustomUserDetails) customUserDetailsService
                                .loadUserByUsername(smTl1.getEmployeeCode());

                Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
                stats.setStatisticsEnabled(true);
                stats.clear();

                MvcResult perfResult = mockMvc.perform(post("/v1/meetings/dashboard/summary")
                                .with(user(tlPrincipal))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(new MeetingDashboardRequest())))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.success").value(true))
                                .andReturn();
                long summaryStmtCount = stats.getPrepareStatementCount();
                assertThat(stats.getCollectionFetchCount()).isZero();
                assertThat(summaryStmtCount).isLessThanOrEqualTo(6L);

                JsonNode summary = objectMapper.readTree(perfResult.getResponse().getContentAsString());

                JsonNode tm = summary.path("data").path("teamMetrics");
                // Eligible leads: A, B, C, D, E, F = 6
                assertThat(tm.path("totalLeads").asLong()).isEqualTo(6L);
                // Pending: B (15d), D (15d), E (undated), F (today) = 4; Overdue: A (16d
                // verified), C (16d assignment) = 2
                assertThat(tm.path("pendingLeads").asLong()).isEqualTo(4L);
                assertThat(tm.path("overdueLeads").asLong()).isEqualTo(2L);
                assertThat(tm.path("pendingLeads").asLong() + tm.path("overdueLeads").asLong())
                                .isEqualTo(tm.path("totalLeads").asLong());
                // Lead B (rescheduled follow-up), Lead D (no follow-up), Lead E (no scheduled
                // follow-up), Lead F (scheduled follow-up) -> 4 pending tasks
                assertThat(tm.path("pendingTask").asLong()).isEqualTo(4L);

                // Last 30 days contact status: Not Met = B, C (2); Once Met = A, D, F (3);
                // Twice+ = E (1)
                JsonNode cs = tm.path("last30DaysContactStatus");
                assertThat(cs.path("notMet").asLong()).isEqualTo(2L);
                assertThat(cs.path("onceMet").asLong()).isEqualTo(3L);
                assertThat(cs.path("twiceOrMoreMet").asLong()).isEqualTo(1L);
                assertThat(cs.path("notMet").asLong() + cs.path("onceMet").asLong()
                                + cs.path("twiceOrMoreMet").asLong())
                                .isEqualTo(tm.path("totalLeads").asLong());

                // 4+ Completed meetings: strictly Lead E = 1 (Lead F had sequence 5/6 but only
                // 1 conducted)
                assertThat(tm.path("prospectsWithFourPlusMeetings").asLong()).isEqualTo(1L);

                // Verify exact Drill-Down totalElements parity for every bucket
                assertThat(drilldownTotal(tlToken, ProspectBucket.ALL, null)).isEqualTo(6L);
                assertThat(drilldownTotal(tlToken, ProspectBucket.PENDING, null)).isEqualTo(4L);
                assertThat(drilldownTotal(tlToken, ProspectBucket.OVERDUE, null)).isEqualTo(2L);
                assertThat(drilldownTotal(tlToken, ProspectBucket.NOT_MET_30D, null)).isEqualTo(2L);
                assertThat(drilldownTotal(tlToken, ProspectBucket.ONCE_MET_30D, null)).isEqualTo(3L);
                assertThat(drilldownTotal(tlToken, ProspectBucket.TWICE_OR_MORE_MET_30D, null)).isEqualTo(1L);
                assertThat(drilldownTotal(tlToken, ProspectBucket.FOUR_PLUS_MEETINGS, null)).isEqualTo(1L);

                // Verify keyword search parity on both summary and drill-downs
                MeetingDashboardRequest kwReq = MeetingDashboardRequest.builder().keyword("UndatedFourPlus").build();
                JsonNode kwSummary = postJson(tlToken, "/v1/meetings/dashboard/summary", kwReq).path("data")
                                .path("teamMetrics");
                assertThat(kwSummary.path("totalLeads").asLong()).isEqualTo(1L);
                assertThat(drilldownTotal(tlToken, ProspectBucket.ALL, "UndatedFourPlus")).isEqualTo(1L);
        }

        @Test
        void meetingPeriods_immutableConversions_4MonthTrend_andConversionDrilldownParity() throws Exception {
                LocalDate today = DateTimeUtil.today(applicationClock);
                LocalDate weekStart = DateTimeUtil.startOfWeekMonday(today);
                LocalDate otherDayThisWeek = today.equals(weekStart) ? weekStart.plusDays(1) : weekStart;
                YearMonth ymThisMonth = YearMonth.from(today);
                YearMonth ymLastMonth = ymThisMonth.minusMonths(1);
                YearMonth ymThreeMonthsAgo = ymThisMonth.minusMonths(3);

                // Completed/Conducted meetings across modes & calendar periods
                Lead l1 = createLeadAssigned(sm1, "PeriodLead1", LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(l1, sm1, 1, MeetingMode.PHYSICAL, today, MeetingStatus.COMPLETED,
                                MeetingConductStatus.CONDUCTED);
                createMeeting(l1, sm1, 2, MeetingMode.ONLINE, otherDayThisWeek, MeetingStatus.COMPLETED,
                                MeetingConductStatus.CONDUCTED);
                createMeeting(l1, sm1, 3, MeetingMode.PHONE, ymLastMonth.atDay(10), MeetingStatus.COMPLETED,
                                MeetingConductStatus.CONDUCTED);
                createMeeting(l1, sm1, 4, MeetingMode.ONLINE, ymThreeMonthsAgo.atDay(15), MeetingStatus.COMPLETED,
                                MeetingConductStatus.CONDUCTED);
                // Non-eligible status/conduct rows on today must be excluded from completed
                // metrics
                createMeeting(l1, sm1, 5, MeetingMode.PHYSICAL, today, MeetingStatus.SCHEDULED,
                                MeetingConductStatus.NOT_CONDUCTED);
                createMeeting(l1, sm1, 6, MeetingMode.ONLINE, today, MeetingStatus.CANCELLED,
                                MeetingConductStatus.NOT_CONDUCTED);

                // Conversion immutability & attribution check via LeadServiceImpl
                LeadResponse convLeadResp = leadService.createLead(
                                CreateLeadRequest.builder()
                                                .clientName("Immutable Conversion Client")
                                                .mobileNumber("9876543210")
                                                .leadSource(LeadSource.MANUAL)
                                                .build(),
                                smTl1.getEmployeeCode());
                Lead convLead = leadRepository.findById(convLeadResp.getLeadId()).orElseThrow();
                convLead.setAssignedSalesPerson(sm1);
                leadRepository.saveAndFlush(convLead);

                // First transition -> CONVERTED via changeStatus captures IST timestamp & sm1
                leadService.changeStatus(UpdateLeadStatusRequest.builder()
                                .leadId(convLead.getId())
                                .leadStatus(LeadStatus.CONVERTED)
                                .leadStage(LeadStage.INVESTMENT_CONFIRMED)
                                .remarks("SM closed client")
                                .build(),
                                sm1.getEmployeeCode());
                entityManager.flush();

                Lead afterFirst = leadRepository.findById(convLead.getId()).orElseThrow();
                LocalDateTime originalConvertedAt = afterFirst.getConvertedAt();
                assertThat(originalConvertedAt).isNotNull();
                assertThat(afterFirst.getConvertedSalesPerson().getId()).isEqualTo(sm1.getId());

                // Subsequent reassignment + repeated convertLead call MUST NOT overwrite
                // convertedAt or convertedSalesPerson
                afterFirst.setAssignedSalesPerson(sm2);
                leadRepository.saveAndFlush(afterFirst);
                leadService.convertLead(ConvertLeadRequest.builder()
                                .leadId(convLead.getId())
                                .panNumber("ABCDE1234F")
                                .investmentAmount(new BigDecimal("100000.00"))
                                .productType("SIP")
                                .conversionDate(today)
                                .remarks("Later CRM/convert save")
                                .build(),
                                sm2.getEmployeeCode());
                entityManager.flush();

                Lead afterSecond = leadRepository.findById(convLead.getId()).orElseThrow();
                assertThat(afterSecond.getConvertedAt()).isEqualTo(originalConvertedAt);
                assertThat(afterSecond.getConvertedSalesPerson().getId()).isEqualTo(sm1.getId());

                // Historical verified conversion in lastMonth attributed to sm2
                Lead histConv = createLeadAssigned(sm2, "LastMonthConvClient", LeadStatus.CONVERTED,
                                DuplicateLeadStatus.ORIGINAL,
                                ymLastMonth.atDay(12), null, false);
                histConv.setConvertedAt(ymLastMonth.atDay(12).atTime(14, 0));
                histConv.setConvertedSalesPerson(sm2);
                leadRepository.saveAndFlush(histConv);

                // Legacy converted lead with null convertedAt -> must NOT be fabricated/counted
                Lead legacyNullConv = createLeadAssigned(sm2, "LegacyNullConv", LeadStatus.CONVERTED,
                                DuplicateLeadStatus.ORIGINAL,
                                ymLastMonth.atDay(5), null, false);
                legacyNullConv.setConvertedAt(null);
                legacyNullConv.setConvertedSalesPerson(null);
                leadRepository.saveAndFlush(legacyNullConv);

                flushAndClear();

                String tlToken = bearerToken(smTl1);
                JsonNode summary = postJson(tlToken, "/v1/meetings/dashboard/summary", new MeetingDashboardRequest());
                JsonNode tm = summary.path("data").path("teamMetrics");
                JsonNode meetings = tm.path("meetings");

                assertThat(meetings.path("today").asLong()).isEqualTo(1L);
                assertThat(meetings.path("thisWeek").asLong()).isEqualTo(2L);
                long expectedThisMonthMeetings = (ymThisMonth.equals(YearMonth.from(otherDayThisWeek)) ? 2L : 1L);
                assertThat(meetings.path("thisMonth").asLong()).isEqualTo(expectedThisMonthMeetings);
                assertThat(meetings.path("lastMonth").asLong()).isEqualTo(1L);

                JsonNode mTrend = meetings.path("monthlyTrend");
                assertThat(mTrend.size()).isEqualTo(4);
                assertThat(mTrend.get(0).path("month").asText()).isEqualTo(ymThreeMonthsAgo.toString());
                assertThat(mTrend.get(0).path("count").asLong()).isEqualTo(1L);
                assertThat(mTrend.get(1).path("count").asLong()).isEqualTo(0L); // zero-filled empty month!
                assertThat(mTrend.get(2).path("month").asText()).isEqualTo(ymLastMonth.toString());
                assertThat(mTrend.get(2).path("count").asLong()).isEqualTo(1L);
                assertThat(mTrend.get(3).path("month").asText()).isEqualTo(ymThisMonth.toString());
                assertThat(mTrend.get(3).path("count").asLong()).isEqualTo(expectedThisMonthMeetings);

                JsonNode conversions = tm.path("conversions");
                assertThat(conversions.path("thisWeek").asLong()).isEqualTo(1L);
                assertThat(conversions.path("thisMonth").asLong()).isEqualTo(1L);
                assertThat(conversions.path("lastMonth").asLong()).isEqualTo(1L);
                assertThat(conversions.path("monthlyTrend").size()).isEqualTo(4);
                assertThat(conversions.path("monthlyTrend").get(2).path("count").asLong()).isEqualTo(1L);
                assertThat(conversions.path("monthlyTrend").get(3).path("count").asLong()).isEqualTo(1L);

                // Conversion drill-down totalElements parity with thisMonth and lastMonth
                ConversionDashboardDrilldownRequest thisMonthConvReq = ConversionDashboardDrilldownRequest.builder()
                                .fromDate(ymThisMonth.atDay(1))
                                .toDate(ymThisMonth.atEndOfMonth())
                                .build();
                JsonNode thisMonthConvPage = postJson(tlToken, "/v1/meetings/dashboard/conversions?page=0&size=20",
                                thisMonthConvReq);
                assertThat(thisMonthConvPage.path("data").path("totalElements").asLong()).isEqualTo(1L);

                // Meeting drill-down totalElements parity with today completed count
                MeetingDashboardRequest todayCompletedReq = MeetingDashboardRequest.builder()
                                .smOnly(true)
                                .fromDate(today)
                                .toDate(today)
                                .meetingStatus(MeetingStatus.COMPLETED)
                                .meetingConducted(List.of(MeetingConductStatus.CONDUCTED))
                                .meetingModes(List.of(MeetingMode.PHYSICAL, MeetingMode.ONLINE, MeetingMode.PHONE))
                                .build();
                JsonNode todayMeetingsPage = postJson(tlToken, "/v1/meetings/dashboard/meetings?page=0&size=20",
                                todayCompletedReq);
                assertThat(todayMeetingsPage.path("data").path("totalElements").asLong())
                                .isEqualTo(meetings.path("today").asLong());

                // Unsorted /prospects returns deterministic sort metadata instead of UNSORTED
                JsonNode unsortedProspectPage = postJson(
                                tlToken, "/v1/meetings/dashboard/prospects?page=0&size=20",
                                new ProspectDashboardDrilldownRequest());
                assertThat(unsortedProspectPage.path("data").path("sort").asText())
                                .isEqualTo("lastUpdatedDate: ASC,id: DESC");
        }

        @Test
        void transferredConvertedLead_preservesHistoricalConversionAndAttribution_andRejectsIncompleteFields()
                        throws Exception {
                LocalDate today = DateTimeUtil.today(applicationClock);
                YearMonth ymThisMonth = YearMonth.from(today);

                // 1. Convert lead under sm1
                Lead transferredConv = createLeadAssigned(sm1, "TransferredConvertedClient",
                                LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                leadService.changeStatus(UpdateLeadStatusRequest.builder()
                                .leadId(transferredConv.getId())
                                .leadStatus(LeadStatus.CONVERTED)
                                .leadStage(LeadStage.INVESTMENT_CONFIRMED)
                                .remarks("Converted under sm1")
                                .build(),
                                sm1.getEmployeeCode());
                entityManager.flush();

                Lead locked = leadRepository.findById(transferredConv.getId()).orElseThrow();
                LocalDateTime originalConvertedAt = locked.getConvertedAt();
                assertThat(originalConvertedAt).isNotNull();
                assertThat(locked.getConvertedSalesPerson().getId()).isEqualTo(sm1.getId());

                // Simulate post-conversion transfer to sm2 (current leadStatus becomes
                // TRANSFERRED, assigned to sm2)
                locked.setAssignedSalesPerson(sm2);
                locked.setLeadStatus(LeadStatus.TRANSFERRED);
                locked.setDuplicateLeadStatus(DuplicateLeadStatus.TRANSFERRED);
                leadRepository.saveAndFlush(locked);

                // 2. Non-converted leads with incomplete/corrupted fields must NEVER become
                // conversions
                Lead incompleteNullDate = createLeadAssigned(sm1, "IncompleteNullConvertedAt",
                                LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                incompleteNullDate.setConvertedAt(null);
                incompleteNullDate.setConvertedSalesPerson(sm1);
                leadRepository.saveAndFlush(incompleteNullDate);

                Lead incompleteNullSp = createLeadAssigned(sm1, "IncompleteNullConvertedSp", LeadStatus.ASSIGNED,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                incompleteNullSp.setConvertedAt(today.atTime(10, 0));
                incompleteNullSp.setConvertedSalesPerson(null);
                leadRepository.saveAndFlush(incompleteNullSp);

                Lead deletedConv = createLeadAssigned(sm1, "DeletedConv", LeadStatus.CONVERTED,
                                DuplicateLeadStatus.ORIGINAL, today, null, true);
                deletedConv.setConvertedAt(today.atTime(11, 0));
                deletedConv.setConvertedSalesPerson(sm1);
                leadRepository.saveAndFlush(deletedConv);

                // 3. Employee with null lastName works in both summary keyword and /meetings
                // keyword search
                sm1.setLastName(null);
                userRepository.saveAndFlush(sm1);
                createMeeting(incompleteNullDate, sm1, 1, MeetingMode.PHYSICAL, today,
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);

                flushAndClear();

                String tlToken = bearerToken(smTl1);

                // Summary credits sm1 (1 conversion), sm2 gets 0 conversion credit, and
                // transferredConv does NOT leak into active leads
                JsonNode summary = postJson(tlToken, "/v1/meetings/dashboard/summary", new MeetingDashboardRequest());
                JsonNode tm = summary.path("data").path("teamMetrics");
                assertThat(tm.path("conversions").path("thisMonth").asLong()).isEqualTo(1L);
                assertThat(tm.path("totalLeads").asLong()).isEqualTo(2L); // incompleteNullDate + incompleteNullSp ONLY
                                                                          // (not transferredConv)

                // Member performance proves historical conversion stays attributed to sm1, not
                // sm2
                JsonNode members = postJson(tlToken, "/v1/meetings/dashboard/member-performance",
                                new MeetingDashboardRequest())
                                .path("data");
                for (JsonNode m : members) {
                        long empId = m.path("employeeId").asLong();
                        if (empId == sm1.getId()) {
                                assertThat(m.path("conversionsThisMonth").asLong()).isEqualTo(1L);
                        } else if (empId == sm2.getId()) {
                                assertThat(m.path("conversionsThisMonth").asLong()).isZero();
                                assertThat(m.path("totalLeads").asLong()).isZero();
                        }
                }

                // Conversion drill-down finds TransferredConvertedClient with
                // convertedSalesPersonId = sm1
                ConversionDashboardDrilldownRequest convReq = ConversionDashboardDrilldownRequest.builder()
                                .fromDate(ymThisMonth.atDay(1))
                                .toDate(ymThisMonth.atEndOfMonth())
                                .build();
                JsonNode convPage = postJson(tlToken, "/v1/meetings/dashboard/conversions?page=0&size=20", convReq);
                assertThat(convPage.path("data").path("totalElements").asLong()).isEqualTo(1L);
                JsonNode item = convPage.path("data").path("content").get(0);
                assertThat(item.path("clientName").asText()).isEqualTo("TransferredConvertedClient");
                assertThat(item.path("convertedSalesPersonId").asLong()).isEqualTo(sm1.getId());
                assertThat(item.path("assignedSalesPersonId").asLong()).isEqualTo(sm2.getId());

                // /meetings keyword filter matches sm1 even though lastName is null
                MeetingDashboardRequest nullLastNameKw = MeetingDashboardRequest.builder()
                                .smOnly(true)
                                .keyword(sm1.getFirstName())
                                .build();
                JsonNode kwMeetings = postJson(tlToken, "/v1/meetings/dashboard/meetings?page=0&size=20",
                                nullLastNameKw);
                assertThat(kwMeetings.path("data").path("totalElements").asLong()).isEqualTo(1L);
        }

        @Test
        void pendingTask_deduplicatesLeadAndFollowUp_andEnforcesExclusionsAndHierarchyScope() throws Exception {
                LocalDate today = DateTimeUtil.today(applicationClock);

                // --- SM1 (under SM_TL1) ---
                // 1. Pending actionable lead without any scheduled follow-up -> +1
                createLeadAssigned(sm1, "PendNoFollowUp", LeadStatus.ASSIGNED, DuplicateLeadStatus.ORIGINAL, today,
                                null, false);

                // 1b. Pending lead with an active INTRO meeting (not FOLLOW_UP) -> +1
                Lead pendIntro = createLeadAssigned(sm1, "PendIntroOnly", LeadStatus.MEETING_SCHEDULED,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(pendIntro, sm1, 1, MeetingMode.PHYSICAL, today.plusDays(1),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);

                // 2. Pending lead with 1 active scheduled FOLLOW_UP -> counted ONCE (+1, not 2)
                Lead pendOneFollowUp = createLeadAssigned(sm1, "PendOneFollowUp", LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(pendOneFollowUp, sm1, 1, MeetingMode.PHYSICAL, today.minusDays(2),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                createMeeting(pendOneFollowUp, sm1, 2, MeetingMode.ONLINE, today.plusDays(2),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);

                // 3. Pending lead with 2 active scheduled/rescheduled FOLLOW_UPs -> task-level
                // counts 2 (no extra lead count)
                Lead pendTwoFollowUps = createLeadAssigned(sm1, "PendTwoFollowUps", LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(pendTwoFollowUps, sm1, 1, MeetingMode.PHYSICAL, today.minusDays(3),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                createMeeting(pendTwoFollowUps, sm1, 2, MeetingMode.PHONE, today.plusDays(1),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);
                createMeeting(pendTwoFollowUps, sm1, 3, MeetingMode.ONLINE, today.plusDays(4),
                                MeetingStatus.RESCHEDULED, MeetingConductStatus.NOT_CONDUCTED);

                // 4. Overdue lead without follow-up (16 days old) -> excluded (0)
                createLeadAssigned(sm1, "OverdueNoFollowUp", LeadStatus.ASSIGNED, DuplicateLeadStatus.ORIGINAL,
                                today.minusDays(16), today.minusDays(16).atTime(9, 0), false);

                // Total SM1: pendingTask = 1 + 1 + 1 + 2 = 5, pendingLeads = 4

                // --- SM2 (under SM_TL1) ---
                // 5. Pending lead whose FOLLOW_UP meeting is COMPLETED -> completed meeting
                // excluded; pending lead counts once (+1)
                Lead pendCompletedFollowUp = createLeadAssigned(sm2, "PendCompletedFollowUp",
                                LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(pendCompletedFollowUp, sm2, 1, MeetingMode.PHYSICAL, today.minusDays(3),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                createMeeting(pendCompletedFollowUp, sm2, 2, MeetingMode.PHONE, today.minusDays(1),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);

                // 6. Removed and deleted leads with active scheduled FOLLOW_UP -> both lead and
                // meeting excluded (0)
                Lead removedWithFollowUp = createLeadAssigned(sm2, "RemovedWithFollowUp", LeadStatus.REMOVED,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(removedWithFollowUp, sm2, 2, MeetingMode.ONLINE, today.plusDays(1),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);
                Lead deletedWithFollowUp = createLeadAssigned(sm2, "DeletedWithFollowUp", LeadStatus.ASSIGNED,
                                DuplicateLeadStatus.ORIGINAL, today, null, true);
                createMeeting(deletedWithFollowUp, sm2, 2, MeetingMode.ONLINE, today.plusDays(1),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);

                // 7. Pending lead whose scheduled FOLLOW_UP meeting is deleted -> deleted
                // meeting excluded; lead counts once (+1)
                Lead pendDeletedFollowUp = createLeadAssigned(sm2, "PendDeletedFollowUp", LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(pendDeletedFollowUp, sm2, 1, MeetingMode.PHYSICAL, today.minusDays(2),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                Meeting deletedFollowUp = createMeeting(pendDeletedFollowUp, sm2, 2, MeetingMode.ONLINE,
                                today.plusDays(3),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);
                deletedFollowUp.setDeleted(true);
                meetingRepository.save(deletedFollowUp);

                // 8. Ineligible prospect statuses with active scheduled FOLLOW_UP -> excluded
                // (0)
                Lead convertedWithFollowUp = createLeadAssigned(sm2, "ConvertedFollowUp", LeadStatus.CONVERTED,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(convertedWithFollowUp, sm2, 2, MeetingMode.PHYSICAL, today.plusDays(1),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);
                Lead notInterestedWithFollowUp = createLeadAssigned(sm2, "NotIntFollowUp", LeadStatus.NOT_INTERESTED,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(notInterestedWithFollowUp, sm2, 2, MeetingMode.PHYSICAL, today.plusDays(1),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);
                Lead dupWithFollowUp = createLeadAssigned(sm2, "DupFollowUp", LeadStatus.ASSIGNED,
                                DuplicateLeadStatus.DUPLICATE, today, null, false);
                createMeeting(dupWithFollowUp, sm2, 2, MeetingMode.PHYSICAL, today.plusDays(1),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);

                // 9. Overdue parent lead (20 days old, no verified meeting) with active
                // scheduled FOLLOW_UP -> excluded (0)
                Lead overdueParentWithFollowUp = createLeadAssigned(sm2, "OverdueWithFollowUp",
                                LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today.minusDays(20), today.minusDays(20).atTime(9, 0),
                                false);
                createMeeting(overdueParentWithFollowUp, sm2, 1, MeetingMode.PHYSICAL, today.minusDays(19),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                createMeeting(overdueParentWithFollowUp, sm2, 2, MeetingMode.ONLINE, today.plusDays(2),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);

                // Total SM2: pendingTask = 1 + 1 = 2, pendingLeads = 2

                // --- Caller SM_TL1 own records -> excluded from teamMetrics, exposed in
                // ownDashboardMetrics (2) ---
                createLeadAssigned(smTl1, "TlOwnNoFollowUp", LeadStatus.ASSIGNED, DuplicateLeadStatus.ORIGINAL, today,
                                null, false);
                Lead tlOwnFollowUp = createLeadAssigned(smTl1, "TlOwnWithFollowUp", LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(tlOwnFollowUp, smTl1, 2, MeetingMode.PHONE, today.plusDays(2),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);

                // --- Other TL's SM (otherSm) -> isolated from SM1 and SM_TL1, included in
                // SM_HEAD (3) ---
                createLeadAssigned(otherSm, "OtherSmNoFollowUp1", LeadStatus.ASSIGNED, DuplicateLeadStatus.ORIGINAL,
                                today, null, false);
                createLeadAssigned(otherSm, "OtherSmNoFollowUp2", LeadStatus.ASSIGNED, DuplicateLeadStatus.ORIGINAL,
                                today, null, false);
                Lead otherSmFollowUp = createLeadAssigned(otherSm, "OtherSmWithFollowUp", LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today, null, false);
                createMeeting(otherSmFollowUp, otherSm, 2, MeetingMode.ONLINE, today.plusDays(1),
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);

                flushAndClear();

                // 10. SM caller sees strictly own scope (5) and gets 403 on team-performance
                String sm1Token = bearerToken(sm1);
                JsonNode sm1Summary = postJson(sm1Token, "/v1/meetings/dashboard/summary",
                                new MeetingDashboardRequest());
                assertThat(sm1Summary.path("data").path("teamMetrics").path("pendingTask").asLong()).isEqualTo(5L);
                assertThat(sm1Summary.path("data").path("ownDashboardMetrics").path("pendingTask").asLong())
                                .isEqualTo(5L);
                assertThat(sm1Summary.path("data").path("teamMetrics").path("pendingLeads").asLong()).isEqualTo(4L);
                mockMvc.perform(post("/v1/meetings/dashboard/team-performance")
                                .header("Authorization", sm1Token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                                .andExpect(status().isForbidden());

                // 11. SM_TL caller sees authorized direct SMs only (SM1=5 + SM2=2 -> 7),
                // ownDashboardMetrics = 2
                String tlToken = bearerToken(smTl1);
                JsonNode tlSummary = postJson(tlToken, "/v1/meetings/dashboard/summary", new MeetingDashboardRequest());
                assertThat(tlSummary.path("data").path("teamMetrics").path("pendingTask").asLong()).isEqualTo(7L);
                assertThat(tlSummary.path("data").path("teamMetrics").path("pendingLeads").asLong()).isEqualTo(6L);
                assertThat(tlSummary.path("data").path("ownDashboardMetrics").path("pendingTask").asLong())
                                .isEqualTo(2L);

                JsonNode tlMembers = postJson(tlToken, "/v1/meetings/dashboard/member-performance",
                                new MeetingDashboardRequest()).path("data");
                assertThat(tlMembers).hasSize(2);
                for (JsonNode m : tlMembers) {
                        if (m.path("employeeId").asLong() == sm1.getId()) {
                                assertThat(m.path("pendingTask").asLong()).isEqualTo(5L);
                                assertThat(m.path("pendingLeads").asLong()).isEqualTo(4L);
                        } else {
                                assertThat(m.path("employeeId").asLong()).isEqualTo(sm2.getId());
                                assertThat(m.path("pendingTask").asLong()).isEqualTo(2L);
                                assertThat(m.path("pendingLeads").asLong()).isEqualTo(2L);
                        }
                }

                JsonNode tlTeams = postJson(tlToken, "/v1/meetings/dashboard/team-performance",
                                new MeetingDashboardRequest()).path("data");
                assertThat(tlTeams).hasSize(1);
                assertThat(tlTeams.get(0).path("pendingTask").asLong()).isEqualTo(7L);

                // 12. SM_HEAD caller sees authorized descendants (SM_TL1 team=7 + otherTL
                // team=3 -> 10), own=0
                String headToken = bearerToken(smHead);
                JsonNode headSummary = postJson(headToken, "/v1/meetings/dashboard/summary",
                                new MeetingDashboardRequest());
                assertThat(headSummary.path("data").path("teamMetrics").path("pendingTask").asLong()).isEqualTo(10L);
                assertThat(headSummary.path("data").path("ownDashboardMetrics").path("pendingTask").asLong()).isZero();

                JsonNode headTeams = postJson(headToken, "/v1/meetings/dashboard/team-performance",
                                new MeetingDashboardRequest()).path("data");
                assertThat(headTeams).hasSize(2);
                for (JsonNode t : headTeams) {
                        if (t.path("smTlId").asLong() == smTl1.getId()) {
                                assertThat(t.path("pendingTask").asLong()).isEqualTo(7L);
                        } else {
                                assertThat(t.path("smTlId").asLong()).isEqualTo(otherTl.getId());
                                assertThat(t.path("pendingTask").asLong()).isEqualTo(3L);
                        }
                }

                // 13. Cross-hierarchy filter attempts fail with 403
                MeetingDashboardRequest crossSmReq = MeetingDashboardRequest.builder().smEmployeeId(otherSm.getId())
                                .build();
                mockMvc.perform(post("/v1/meetings/dashboard/summary")
                                .header("Authorization", tlToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(crossSmReq)))
                                .andExpect(status().isForbidden());

                // 14. Existing drill-downs remain intact & match backward-compatible
                // pendingLeads (6)
                assertThat(drilldownTotal(tlToken, ProspectBucket.PENDING, null)).isEqualTo(6L);
                assertThat(drilldownTotal(tlToken, ProspectBucket.OVERDUE, null)).isEqualTo(2L);
                assertThat(drilldownTotal(tlToken, ProspectBucket.ALL, null)).isEqualTo(8L);
        }

        @Test
        @DisplayName("SM-TL Dashboard Enhancements: Today's Task, Future 7 Days, Cumulative 1st-10th, Weekly Trends & Drilldown Parity")
        void test07_smTlEnhancements_allSevenFeatures_andDrilldownParity() throws Exception {
                LocalDate today = DateTimeUtil.today(applicationClock);
                LocalDate prevWeekMon = SalesDashboardDateUtil.previousWeekMonday(today);
                LocalDate prevWeekSun = SalesDashboardDateUtil.previousWeekSunday(today);

                String tlToken = bearerToken(smTl1);
                String sm1Token = bearerToken(sm1);

                // Lead A (sm1): no active meeting, next_plan_date = today -> due today (1) & pending (1), 5 completed meetings -> cum 1..5
                Lead leadA = createLeadWithPlanAndRemarks(
                                sm1, "Enh Prospect A", LeadStatus.WORK_IN_PROGRESS,
                                today.minusDays(2), today.atTime(9, 30), "Follow up on KYC");
                for (int i = 1; i <= 5; i++) {
                        Meeting m = createMeeting(leadA, sm1, i, MeetingMode.PHYSICAL, prevWeekMon.minusDays(5 + i),
                                        MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                        createVerification(m, VerificationStatus.VERIFIED, today.minusDays(2).atTime(12, 0));
                }

                // Lead B (sm1): no active meeting, assignment_date = today (fallback due date),
                // 2 completed meetings in prevWeek
                // One conducted by sm1 and one conducted by sm2 -> guarantees team weekly
                // unique-prospect dedup across SMs!
                Lead leadB = createLeadWithPlanAndRemarks(
                                sm1, "Enh Prospect B", LeadStatus.ASSIGNED,
                                today, null, "Initial call remark");
                Meeting bPrev1 = createMeeting(leadB, sm1, 1, MeetingMode.PHONE, prevWeekMon.plusDays(1),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                bPrev1.setMeetingRemarks("Prev week first touch");
                bPrev1.setNextMeetingDate(today.plusDays(2));
                meetingRepository.save(bPrev1);
                createVerification(bPrev1, VerificationStatus.VERIFIED, today.atTime(9, 0));

                Meeting bPrev2 = createMeeting(leadB, sm2, 2, MeetingMode.ONLINE, prevWeekSun,
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                bPrev2.setMeetingRemarks("Prev week second touch");
                bPrev2.setNextMeetingDate(today.plusDays(4));
                meetingRepository.save(bPrev2);
                createVerification(bPrev2, VerificationStatus.VERIFIED, today.atTime(10, 0));

                // Lead C (sm1): 1 scheduled FOLLOW_UP due TODAY + 1 rescheduled FOLLOW_UP due
                // today+3 + 1 completed in prevWeek
                // todaysTask = 1 (only today's scheduled meeting, NOT lead task and NOT future
                // meeting), pendingTask = 2 (both active followups)
                Lead leadC = createLeadWithPlanAndRemarks(
                                sm1, "Enh Prospect C", LeadStatus.MEETING_SCHEDULED,
                                today.minusDays(5), today.atTime(14, 0), "Active task remarks");
                Meeting cCompletedPrev = createMeeting(leadC, sm1, 1, MeetingMode.PHYSICAL, prevWeekMon.plusDays(2),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                createVerification(cCompletedPrev, VerificationStatus.VERIFIED, today.minusDays(1).atTime(16, 0));

                Meeting cDueToday = createMeeting(leadC, sm1, 2, MeetingMode.ONLINE, today,
                                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED);
                cDueToday.setMeetingTitle("KYC Review Call");
                cDueToday.setMeetingRemarks("Scheduled for today");
                meetingRepository.save(cDueToday);

                Meeting cDueFuture = createMeeting(leadC, sm1, 3, MeetingMode.PHONE, today.plusDays(3),
                                MeetingStatus.RESCHEDULED, MeetingConductStatus.NOT_CONDUCTED);
                cDueFuture.setMeetingTitle("Portfolio Signoff");
                meetingRepository.save(cDueFuture);

                // Lead D (sm2): no active meeting, next_plan_date = today+2 (NOT due today),
                // NOT_CONDUCTED in prevWeek -> still counts in future7DaysTask!
                Lead leadD = createLeadAssigned(
                                sm2, "Enh Prospect D", LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today.minusDays(1), today.minusDays(1).atTime(10, 0),
                                false);
                leadD.setNextPlanDate(today.plusDays(2).atTime(11, 0));
                leadRepository.save(leadD);
                createMeeting(leadD, sm2, 1, MeetingMode.PHYSICAL, prevWeekMon.plusDays(3),
                                MeetingStatus.NOT_CONDUCTED, MeetingConductStatus.NOT_CONDUCTED);

                // Lead E (sm2): overdue (20 days old) even with meeting scheduled today ->
                // excluded from pendingTask, todaysTask, overdue=1, future7DaysTask=1
                Lead leadE = createLeadAssigned(
                                sm2, "Enh Prospect E Overdue", LeadStatus.MEETING_SCHEDULED,
                                DuplicateLeadStatus.ORIGINAL, today.minusDays(20), today.minusDays(20).atTime(10, 0),
                                false);
                createMeeting(leadE, sm2, 1, MeetingMode.PHONE, today, MeetingStatus.SCHEDULED,
                                MeetingConductStatus.NOT_CONDUCTED);

                // Lead F (sm2): 11 completed meetings (>10 -> belongs in all 10 cumulative
                // bars!), all earlier than prevWeek -> future7DaysTask=1
                Lead leadF = createLeadAssigned(
                                sm2, "Enh Prospect F Eleven", LeadStatus.WORK_IN_PROGRESS,
                                DuplicateLeadStatus.ORIGINAL, today.minusDays(3), today.minusDays(3).atTime(9, 0),
                                false);
                for (int i = 1; i <= 11; i++) {
                        Meeting m = createMeeting(leadF, sm2, i, MeetingMode.PHYSICAL, prevWeekMon.minusDays(15 + i),
                                        MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);
                        createVerification(m, VerificationStatus.VERIFIED, today.minusDays(1).atTime(11, 0));
                }

                // Cross-hierarchy outsider under otherTl -> must NEVER leak into smTl1 metrics
                // or drilldowns
                Lead otherLead = createLeadAssigned(
                                otherSm, "Other Hierarchy Lead", LeadStatus.ASSIGNED,
                                DuplicateLeadStatus.ORIGINAL, today, today.atTime(9, 0), false);
                createMeeting(otherLead, otherSm, 1, MeetingMode.PHYSICAL, prevWeekMon.plusDays(1),
                                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED);

                // Add conversions starting Nov 1, 2026 (including transferred lead retaining
                // SM-1 attribution)
                LocalDate nov1 = SalesDashboardCriteria.WEEKLY_TREND_START_DATE; // 2026-11-01 Sunday
                Lead convWeek1 = createLeadAssigned(
                                sm1, "Converted Nov1 Lead", LeadStatus.CONVERTED,
                                DuplicateLeadStatus.ORIGINAL, nov1, nov1.atTime(10, 0), false);
                convWeek1.setConvertedAt(nov1.atTime(14, 0));
                convWeek1.setConvertedSalesPerson(sm1);
                convWeek1.setMeetingRemarks("Closed in Week 1");
                leadRepository.save(convWeek1);

                Lead convTransferredWeek2 = createLeadAssigned(
                                sm2, "Converted Transferred Lead", LeadStatus.TRANSFERRED,
                                DuplicateLeadStatus.ORIGINAL, nov1.plusDays(2), nov1.plusDays(2).atTime(9, 0), false);
                convTransferredWeek2.setConvertedAt(nov1.plusDays(3).atTime(16, 15)); // 2026-11-04 (Mon 2026-11-02
                                                                                      // week)
                convTransferredWeek2.setConvertedSalesPerson(sm1);
                leadRepository.save(convTransferredWeek2);

                flushAndClear();

                // Eligible prospects under smTl1 = {A, B, C, D, E, F} = 6
                // pendingLeads = {A, B, C, D, F} = 5; overdueLeads = {E} = 1
                // pendingTask = A(1) + B(1) + C(2 followups) + D(1) + F(1) = 6
                // todaysTask = A(1 plan=today) + B(1 assign=today) + C(1 meeting today) = 3
                // future7DaysTask = {A, D, E, F} = 4 (B and C met in prevWeek)
                // Cumulative {A:5, B:2, C:1, D:0, E:0, F:11} -> [4, 3, 2, 2, 2, 1, 1, 1, 1, 1]
                JsonNode summary = postJson(tlToken, "/v1/meetings/dashboard/summary", new MeetingDashboardRequest());
                JsonNode team = summary.path("data").path("teamMetrics");
                assertThat(team.path("totalMembers").asInt()).isEqualTo(2);
                assertThat(team.path("totalLeads").asLong()).isEqualTo(6L);
                assertThat(team.path("pendingLeads").asLong()).isEqualTo(5L);
                assertThat(team.path("overdueLeads").asLong()).isEqualTo(1L);
                assertThat(team.path("pendingTask").asLong()).isEqualTo(6L);
                assertThat(team.path("todaysTask").asLong()).isEqualTo(3L);
                assertThat(team.path("future7DaysTask").asLong()).isEqualTo(4L);

                // Cumulative 1st..10th points
                JsonNode cumPoints = team.path("cumulativeProspectMeetings");
                assertThat(cumPoints).hasSize(10);
                long[] expectedCum = { 4L, 3L, 2L, 2L, 2L, 1L, 1L, 1L, 1L, 1L };
                for (int i = 0; i < 10; i++) {
                        assertThat(cumPoints.get(i).path("threshold").asInt()).isEqualTo(i + 1);
                        assertThat(cumPoints.get(i).path("count").asLong()).isEqualTo(expectedCum[i]);
                }

                // Member & Team performance carry todaysTask & future7DaysTask
                JsonNode members = postJson(tlToken, "/v1/meetings/dashboard/member-performance",
                                new MeetingDashboardRequest()).path("data");
                assertThat(members).hasSize(2);
                for (JsonNode m : members) {
                        if (m.path("employeeId").asLong() == sm1.getId()) {
                                assertThat(m.path("todaysTask").asLong()).isEqualTo(3L);
                                assertThat(m.path("future7DaysTask").asLong()).isEqualTo(1L); // only A
                        } else {
                                assertThat(m.path("employeeId").asLong()).isEqualTo(sm2.getId());
                                assertThat(m.path("todaysTask").asLong()).isZero();
                                assertThat(m.path("future7DaysTask").asLong()).isEqualTo(3L); // D, E, F
                        }
                }

                // /pending-tasks?taskScope=TODAY exact 1:1 parity with todaysTask (3)
                PendingTaskDrilldownRequest todayReq = PendingTaskDrilldownRequest.builder()
                                .taskScope(TaskScope.TODAY)
                                .build();
                JsonNode todayTasksPage = postJson(tlToken, "/v1/meetings/dashboard/pending-tasks?page=0&size=20",
                                todayReq).path("data");
                assertThat(todayTasksPage.path("totalElements").asLong()).isEqualTo(3L);

                // Filter taskType=LEAD_TASK under TODAY -> {A, B} = 2; FOLLOW_UP_MEETING ->
                // {cDueToday} = 1
                assertThat(postJson(tlToken, "/v1/meetings/dashboard/pending-tasks?page=0&size=20",
                                PendingTaskDrilldownRequest.builder().taskScope(TaskScope.TODAY)
                                                .taskType(TaskType.LEAD_TASK).build())
                                .path("data").path("totalElements").asLong()).isEqualTo(2L);
                JsonNode todayMtgTask = postJson(tlToken, "/v1/meetings/dashboard/pending-tasks?page=0&size=20",
                                PendingTaskDrilldownRequest.builder().taskScope(TaskScope.TODAY)
                                                .taskType(TaskType.FOLLOW_UP_MEETING).build())
                                .path("data");
                assertThat(todayMtgTask.path("totalElements").asLong()).isEqualTo(1L);
                assertThat(todayMtgTask.path("content").get(0).path("meetingTitle").asText())
                                .isEqualTo("KYC Review Call");

                // /pending-tasks?taskScope=PENDING exact 1:1 parity with pendingTask (6)
                JsonNode pendingTasksPage = postJson(tlToken, "/v1/meetings/dashboard/pending-tasks?page=0&size=20",
                                PendingTaskDrilldownRequest.builder().taskScope(TaskScope.PENDING).build())
                                .path("data");
                assertThat(pendingTasksPage.path("totalElements").asLong()).isEqualTo(6L);

                // /prospects FUTURE_7_DAYS parity (4) and enriched prospect details
                assertThat(drilldownTotal(tlToken, ProspectBucket.FUTURE_7_DAYS, null)).isEqualTo(4L);
                JsonNode cProspectPage = postJson(tlToken, "/v1/meetings/dashboard/prospects?page=0&size=20",
                                ProspectDashboardDrilldownRequest.builder()
                                                .bucket(ProspectBucket.TODAYS_TASK)
                                                .keyword("Enh Prospect C")
                                                .build())
                                .path("data");
                assertThat(cProspectPage.path("totalElements").asLong()).isEqualTo(1L);
                JsonNode cRow = cProspectPage.path("content").get(0);
                assertThat(cRow.path("activeMeetingId").asLong()).isEqualTo(cDueToday.getId());
                assertThat(cRow.path("activeMeetingTitle").asText()).isEqualTo("KYC Review Call");
                assertThat(cRow.path("activeMeetingNumber").asInt()).isEqualTo(2);
                assertThat(cRow.path("lastMeetingDate").asText()).isEqualTo(cCompletedPrev.getMeetingDate().toString());
                assertThat(cRow.path("lastRemarks").asText()).isEqualTo("Scheduled for today");

                // /prospects MIN_COMPLETED_MEETINGS parity with cumulativeProspectMeetings[k-1]
                for (int threshold : List.of(1, 2, 5, 6, 10)) {
                        long minCount = postJson(tlToken, "/v1/meetings/dashboard/prospects?page=0&size=20",
                                        ProspectDashboardDrilldownRequest.builder()
                                                        .bucket(ProspectBucket.MIN_COMPLETED_MEETINGS)
                                                        .minCompletedMeetings(threshold)
                                                        .build())
                                        .path("data").path("totalElements").asLong();
                        assertThat(minCount).isEqualTo(expectedCum[threshold - 1]);
                }

                // Invalid threshold 11 -> 400 Bad Request
                mockMvc.perform(post("/v1/meetings/dashboard/prospects?page=0&size=20")
                                .header("Authorization", tlToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(ProspectDashboardDrilldownRequest.builder()
                                                .bucket(ProspectBucket.MIN_COMPLETED_MEETINGS)
                                                .minCompletedMeetings(11)
                                                .build())))
                                .andExpect(status().isBadRequest());

                // Weekly Conducted Prospect Trend & /weekly-meetings/prospects parity (unique
                // prospect dedup across sm1 & sm2 for Lead B!)
                JsonNode weeklyProspectPage = postJson(tlToken,
                                "/v1/meetings/dashboard/weekly-meetings/prospects?page=0&size=20",
                                WeeklyMeetingProspectDrilldownRequest.builder()
                                                .weekStart(prevWeekMon)
                                                .build())
                                .path("data");
                assertThat(weeklyProspectPage.path("totalElements").asLong()).isEqualTo(2L); // Lead B (once!) + Lead C
                                                                                             // (once!)
                boolean foundLeadB = false;
                for (JsonNode item : weeklyProspectPage.path("content")) {
                        if (item.path("leadId").asLong() == leadB.getId()) {
                                foundLeadB = true;
                                assertThat(item.path("weekMeetingsCount").asLong()).isEqualTo(2L);
                                assertThat(item.path("meetingId").asLong()).isEqualTo(bPrev2.getId());
                                assertThat(item.path("lastRemarks").asText()).isEqualTo("Prev week second touch");
                        }
                }
                assertThat(foundLeadB).isTrue();

                if (!today.isBefore(nov1)) {
                        JsonNode weeklyConvTrend = team.path("weeklyConversionTrend");
                        assertThat(weeklyConvTrend).isNotEmpty();
                        assertThat(weeklyConvTrend.get(0).path("weekStart").asText()).isEqualTo("2026-11-01");
                        assertThat(weeklyConvTrend.get(0).path("weekEnd").asText()).isEqualTo("2026-11-01");
                        assertThat(weeklyConvTrend.get(0).path("count").asLong()).isEqualTo(1L);
                        assertThat(weeklyConvTrend.get(1).path("weekStart").asText()).isEqualTo("2026-11-02");
                        assertThat(weeklyConvTrend.get(1).path("count").asLong()).isEqualTo(1L);

                        JsonNode weeklyConductedTrend = team.path("weeklyConductedProspectTrend");
                        long trendPrevWeekCount = -1L;
                        for (JsonNode wk : weeklyConductedTrend) {
                                if (prevWeekMon.toString().equals(wk.path("weekStart").asText())) {
                                        trendPrevWeekCount = wk.path("count").asLong();
                                }
                        }
                        assertThat(trendPrevWeekCount).isEqualTo(2L);
                }

                // Repository direct weekly check from 2026-11-01 regardless of host clock
                List<WeeklyCountProjection> repoConvs = meetingRepository.aggregateWeeklyConversions(
                                java.util.Set.of(sm1.getId(), sm2.getId()), nov1, LocalDate.of(2026, 11, 15), null);
                assertThat(repoConvs).extracting(WeeklyCountProjection::weekStart, WeeklyCountProjection::count)
                                .containsExactly(
                                                org.assertj.core.groups.Tuple.tuple(LocalDate.of(2026, 11, 1), 1L),
                                                org.assertj.core.groups.Tuple.tuple(LocalDate.of(2026, 11, 2), 1L));

                // Enriched /conversions response has lastRemarks & completedMeetingsCount
                JsonNode convPage = postJson(tlToken, "/v1/meetings/dashboard/conversions?page=0&size=20",
                                ConversionDashboardDrilldownRequest.builder()
                                                .fromDate(nov1)
                                                .toDate(nov1)
                                                .build())
                                .path("data");
                assertThat(convPage.path("totalElements").asLong()).isEqualTo(1L);
                assertThat(convPage.path("content").get(0).path("lastRemarks").asText()).isEqualTo("Closed in Week 1");

                // Cross-hierarchy 403 rejection on new drill-down endpoints and SM-only scoping
                // on sm1
                mockMvc.perform(post("/v1/meetings/dashboard/pending-tasks")
                                .header("Authorization", tlToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(PendingTaskDrilldownRequest.builder()
                                                .smEmployeeId(otherSm.getId())
                                                .build())))
                                .andExpect(status().isForbidden());

                mockMvc.perform(post("/v1/meetings/dashboard/weekly-meetings/prospects")
                                .header("Authorization", tlToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(WeeklyMeetingProspectDrilldownRequest.builder()
                                                .smEmployeeId(otherSm.getId())
                                                .build())))
                                .andExpect(status().isForbidden());

                // SM sees only own todaysTask (A=1, B=1, C=1 -> 3) and own future7DaysTask
                // (A=1)
                JsonNode sm1Summary = postJson(sm1Token, "/v1/meetings/dashboard/summary",
                                new MeetingDashboardRequest())
                                .path("data").path("teamMetrics");
                assertThat(sm1Summary.path("todaysTask").asLong()).isEqualTo(3L);
                assertThat(sm1Summary.path("future7DaysTask").asLong()).isEqualTo(1L);
        }

        private Lead createLeadWithPlanAndRemarks(
                        User salesPerson,
                        String clientName,
                        LeadStatus status,
                        LocalDate assignmentDate,
                        LocalDateTime nextPlanDate,
                        String remarks) {
                Lead lead = createLeadAssigned(
                                salesPerson,
                                clientName,
                                status,
                                DuplicateLeadStatus.ORIGINAL,
                                assignmentDate,
                                assignmentDate != null ? assignmentDate.atTime(10, 0) : null,
                                false);
                lead.setNextPlanDate(nextPlanDate);
                lead.setRemarks(remarks);
                return leadRepository.save(lead);
        }

        private long drilldownTotal(String token, ProspectBucket bucket, String keyword) throws Exception {
                ProspectDashboardDrilldownRequest req = ProspectDashboardDrilldownRequest.builder()
                                .bucket(bucket)
                                .keyword(keyword)
                                .build();
                JsonNode res = postJson(token, "/v1/meetings/dashboard/prospects?page=0&size=20", req);
                return res.path("data").path("totalElements").asLong();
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

        private String bearerToken(User user) {
                CustomUserDetails details = (CustomUserDetails) customUserDetailsService
                                .loadUserByUsername(user.getEmployeeCode());
                return "Bearer " + jwtTokenProvider.generateAccessToken(details, UUID.randomUUID().toString());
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

        private User createUser(String prefix, Role role, User manager, boolean enabled, boolean locked) {
                seq++;
                String uniq = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
                String empCode = prefix + "_" + uniq;
                return userRepository.save(User.builder()
                                .employeeCode(empCode)
                                .email(empCode.toLowerCase() + "@blueant.test")
                                .password(passwordEncoder.encode("Test@12345"))
                                .firstName(prefix)
                                .lastName("Tester" + seq)
                                .mobileNumber("9" + String.format("%09d",
                                                Math.abs((empCode + seq).hashCode() % 1000000000L)))
                                .status(Status.ACTIVE)
                                .accountEnabled(enabled)
                                .accountLocked(locked)
                                .role(role)
                                .reportingManager(manager)
                                .designation(defaultDesig)
                                .department(salesDept)
                                .team(defaultTeam)
                                .gender(Gender.MALE)
                                .deleted(false)
                                .build());
        }

        private Lead createLeadAssigned(
                        User salesPerson,
                        String clientName,
                        LeadStatus status,
                        DuplicateLeadStatus dupStatus,
                        LocalDate assignmentDate,
                        LocalDateTime assignedAt,
                        boolean deleted) {
                seq++;
                String code = "TLTEST_" + seq + "_" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
                return leadRepository.save(Lead.builder()
                                .leadCode(code)
                                .uniqueLeadId(UUID.randomUUID().toString())
                                .clientName(clientName)
                                .mobileNumber("8" + String.format("%09d",
                                                Math.abs((code + seq).hashCode() % 1000000000L)))
                                .email(code.toLowerCase() + "@client.test")
                                .leadSource(LeadSource.MANUAL)
                                .leadType(LeadType.MUTUAL_FUND)
                                .priority(LeadPriority.MEDIUM)
                                .leadStatus(status)
                                .leadStage(LeadStage.LEAD_ASSIGNED)
                                .duplicateLeadStatus(dupStatus != null ? dupStatus : DuplicateLeadStatus.ORIGINAL)
                                .assignedSalesPerson(salesPerson)
                                .assignmentDate(assignmentDate)
                                .assignedAt(assignedAt)
                                .deleted(deleted)
                                .build());
        }

        private Meeting createMeeting(
                        Lead lead,
                        User employee,
                        int sequence,
                        MeetingMode mode,
                        LocalDate date,
                        MeetingStatus status,
                        MeetingConductStatus conductStatus) {
                seq++;
                String mCode = "MTG_" + seq + "_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
                return meetingRepository.save(Meeting.builder()
                                .meetingCode(mCode)
                                .meetingNumber(sequence)
                                .meetingType(sequence == 1 ? MeetingType.INTRO : MeetingType.FOLLOW_UP)
                                .lead(lead)
                                .assignedEmployee(employee)
                                .meetingMode(mode)
                                .meetingDate(date)
                                .meetingTime(LocalTime.of(10, 0))
                                .meetingStatus(status)
                                .meetingConducted(conductStatus)
                                .status(Status.ACTIVE)
                                .deleted(false)
                                .build());
        }

        private MeetingVerification createVerification(
                        Meeting meeting,
                        VerificationStatus vStatus,
                        LocalDateTime verifiedAt) {
                return meetingVerificationRepository.save(MeetingVerification.builder()
                                .meeting(meeting)
                                .verificationStatus(vStatus)
                                .verifiedBy("PC_TEST")
                                .verifiedAt(verifiedAt)
                                .status(Status.ACTIVE)
                                .deleted(false)
                                .build());
        }

        private void flushAndClear() {
                entityManager.flush();
                entityManager.clear();
        }
}
