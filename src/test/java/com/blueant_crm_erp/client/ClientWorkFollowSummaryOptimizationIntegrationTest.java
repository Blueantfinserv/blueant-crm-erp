package com.blueant_crm_erp.client;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.dto.response.ClientWorkFollowResponse;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.repository.ClientMeetingRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingVerificationRepository;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.common.dto.response.PageResponse;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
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
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class ClientWorkFollowSummaryOptimizationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Environment environment;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
    private ClientRepository clientRepository;

    @Autowired
    private ClientMeetingRepository clientMeetingRepository;

    @Autowired
    private ClientMeetingVerificationRepository clientMeetingVerificationRepository;

    @Autowired
    private UserDetailsService customUserDetailsService;

    private User rmUser;
    private User rmUser2;
    private User adminUser;
    private Team defaultTeam;

    @BeforeEach
    void setUp() throws Exception {
        // ====================================================================
        // FAIL-FAST ISOLATION GUARD
        // Strictly verify that tests run against isolated schema 'blueant_crm_test'
        // ====================================================================
        String currentDb = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String catalog;
        String jdbcUrl;
        try (Connection conn = dataSource.getConnection()) {
            catalog = conn.getCatalog();
            jdbcUrl = conn.getMetaData().getURL();
        }

        System.out.println("================================================================================");
        System.out.println("[FAIL-FAST ISOLATION GUARD] ClientWorkFollowSummaryOptimizationIntegrationTest");
        System.out.println("  Active Profiles : " + Arrays.toString(environment.getActiveProfiles()));
        System.out.println("  JDBC URL        : " + jdbcUrl);
        System.out.println("  Catalog         : " + catalog);
        System.out.println("  DATABASE()      : " + currentDb);
        System.out.println("================================================================================");

        if (!"blueant_crm_test".equalsIgnoreCase(currentDb) || !"blueant_crm_test".equalsIgnoreCase(catalog)) {
            throw new IllegalStateException("FATAL SAFETY VIOLATION: Integration tests MUST run strictly against 'blueant_crm_test'! Found currentDb=" + currentDb + ", catalog=" + catalog);
        }
        if (jdbcUrl.toLowerCase().contains("blueant_crm") && !jdbcUrl.toLowerCase().contains("blueant_crm_test")) {
            throw new IllegalStateException("FATAL SAFETY VIOLATION: Target JDBC URL points to non-test schema: " + jdbcUrl);
        }

        Department salesDept = departmentRepository.findByCodeIgnoreCaseAndDeletedFalse(BootstrapConstants.DEPT_SALES)
                .orElseGet(() -> departmentRepository.save(Department.builder().name("Sales").code(BootstrapConstants.DEPT_SALES).status(Status.ACTIVE).build()));

        defaultTeam = teamRepository.findAll().stream().findFirst()
                .orElseGet(() -> teamRepository.save(Team.builder()
                        .teamCode("TEAM_WF_OPT")
                        .teamName("Work Follow Team")
                        .department(salesDept)
                        .status(Status.ACTIVE)
                        .build()));

        Designation rmDesig = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_RM)
                .orElseGet(() -> designationRepository.save(Designation.builder().name("Relationship Manager").code(BootstrapConstants.DESIG_RM).department(salesDept).hierarchyLevel(4).status(Status.ACTIVE).build()));

        Designation adminDesig = designationRepository.findByCodeIgnoreCase("DESIG_ADMIN")
                .orElseGet(() -> designationRepository.save(Designation.builder().name("System Administrator").code("DESIG_ADMIN").department(salesDept).hierarchyLevel(1).status(Status.ACTIVE).build()));

        Role rmRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER)
                .orElseGet(() -> roleRepository.save(Role.builder().name("Relationship Manager").code(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER).build()));

        Role adminRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_ADMIN)
                .orElseGet(() -> roleRepository.save(Role.builder().name("Administrator").code(BootstrapConstants.ROLE_ADMIN).build()));

        String rmCode = "EMP_WF_RM_" + UUID.randomUUID().toString().substring(0, 6);
        rmUser = userRepository.save(User.builder()
                .employeeCode(rmCode)
                .firstName("RM")
                .lastName("SummaryTester")
                .email(rmCode.toLowerCase() + "@blueant.test")
                .password("$2a$10$abcdefghijklmnopqrstuvwxyzABCDE")
                .mobileNumber("98" + System.nanoTime() % 100000000)
                .gender(Gender.MALE)
                .status(Status.ACTIVE)
                .department(salesDept)
                .designation(rmDesig)
                .role(rmRole)
                .team(defaultTeam)
                .deleted(false)
                .build());

        String rm2Code = "EMP_WF_RM2_" + UUID.randomUUID().toString().substring(0, 6);
        rmUser2 = userRepository.save(User.builder()
                .employeeCode(rm2Code)
                .firstName("RM2")
                .lastName("OtherTester")
                .email(rm2Code.toLowerCase() + "@blueant.test")
                .password("$2a$10$abcdefghijklmnopqrstuvwxyzABCDE")
                .mobileNumber("97" + System.nanoTime() % 100000000)
                .gender(Gender.FEMALE)
                .status(Status.ACTIVE)
                .department(salesDept)
                .designation(rmDesig)
                .role(rmRole)
                .team(defaultTeam)
                .deleted(false)
                .build());

        String adminCode = "EMP_WF_ADM_" + UUID.randomUUID().toString().substring(0, 6);
        adminUser = userRepository.save(User.builder()
                .employeeCode(adminCode)
                .firstName("Admin")
                .lastName("SummaryTester")
                .email(adminCode.toLowerCase() + "@blueant.test")
                .password("$2a$10$abcdefghijklmnopqrstuvwxyzABCDE")
                .mobileNumber("96" + System.nanoTime() % 100000000)
                .gender(Gender.MALE)
                .status(Status.ACTIVE)
                .department(salesDept)
                .designation(adminDesig)
                .role(adminRole)
                .team(defaultTeam)
                .deleted(false)
                .build());
    }

    private Client createTestClient(User assignedSalesPerson, String suffix) {
        String code = "CL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        return clientRepository.save(Client.builder()
                .clientCode(code)
                .clientName("Client " + suffix)
                .mobileNumber("9" + (System.nanoTime() % 900000000 + 100000000))
                .email(code.toLowerCase() + "@client.test")
                .clientStatus(ClientStatus.ACTIVE)
                .salesPerson(assignedSalesPerson)
                .assignmentDate(LocalDate.now())
                .deleted(false)
                .build());
    }

    private ClientMeeting createMeeting(Client client, int sequence, MeetingStatus status, MeetingConductStatus conductStatus, LocalDate date, String remarks, LocalDate nextPlanDate, boolean deleted) {
        String code = "MT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        return clientMeetingRepository.save(ClientMeeting.builder()
                .client(client)
                .meetingCode(code)
                .meetingNumber(sequence)
                .assignedEmployee(client.getSalesPerson())
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(date)
                .meetingTime(LocalTime.of(10, 30))
                .meetingLocation("Client Clinic")
                .meetingStatus(status)
                .meetingConducted(conductStatus)
                .remarks(remarks)
                .nextPlanDate(nextPlanDate)
                .verifiedByPc(false)
                .deleted(deleted)
                .build());
    }

    private ClientMeetingVerification createVerification(ClientMeeting meeting, int attempt, boolean isCurrent, VerificationStatus status, LocalDate followupDate, boolean deleted) {
        return clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(meeting)
                .attemptNumber(attempt)
                .isCurrent(isCurrent)
                .verificationStatus(status)
                .nextFollowupDate(followupDate)
                .deleted(deleted)
                .build());
    }

    @Test
    @DisplayName("Scenario 1: Client with Zero Meetings -> all summary fields null, totalMeetings = 0, hasPendingPcVerification = false")
    void test1_ZeroMeetingHistory() throws Exception {
        Client client = createTestClient(rmUser, "ZERO");

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode items = json.path("data").path("content");
        assertThat(items.size()).isEqualTo(1);

        JsonNode row = items.get(0);
        assertThat(row.path("clientCode").asText()).isEqualTo(client.getClientCode());
        assertThat(row.path("totalMeetings").asInt()).isEqualTo(0);
        assertThat(row.path("activeMeetingCode").isNull()).isTrue();
        assertThat(row.path("lastMeetingDate").isNull()).isTrue();
        assertThat(row.path("latestMeetingRemarks").isNull()).isTrue();
        assertThat(row.path("nextPlanDate").isNull()).isTrue();
        assertThat(row.path("hasPendingPcVerification").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("Scenario 2: Scheduled Meeting Only -> active fields populated, summary dates null, totalMeetings = 1")
    void test2_ScheduledMeetingOnly() throws Exception {
        Client client = createTestClient(rmUser, "SCHED");
        LocalDate schedDate = LocalDate.now().plusDays(3);
        ClientMeeting meeting = createMeeting(client, 1, MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED, schedDate, null, null, false);

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode items = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("content");
        assertThat(items.size()).isEqualTo(1);
        JsonNode row = items.get(0);

        assertThat(row.path("totalMeetings").asInt()).isEqualTo(1);
        assertThat(row.path("activeMeetingCode").asText()).isEqualTo(meeting.getMeetingCode());
        assertThat(row.path("activeMeetingStatus").asText()).isEqualTo("SCHEDULED");
        assertThat(row.path("activeMeetingDate").asText()).isEqualTo(schedDate.toString());
        assertThat(row.path("lastMeetingDate").isNull()).isTrue();
        assertThat(row.path("latestMeetingRemarks").isNull()).isTrue();
        assertThat(row.path("nextPlanDate").isNull()).isTrue();
        assertThat(row.path("hasPendingPcVerification").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("Scenario 3: Completed Meeting Pending PC Verification -> summary dates populated, hasPendingPcVerification = true")
    void test3_CompletedMeetingPendingVerification() throws Exception {
        Client client = createTestClient(rmUser, "PEND");
        LocalDate meetingDate = LocalDate.now().minusDays(1);
        LocalDate nextPlan = LocalDate.now().plusDays(10);
        String remarks = "Doctor showed high interest in portfolio services";

        ClientMeeting meeting = createMeeting(client, 1, MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, meetingDate, remarks, nextPlan, false);
        createVerification(meeting, 1, true, VerificationStatus.PENDING, nextPlan, false);

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode row = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("content").get(0);
        assertThat(row.path("totalMeetings").asInt()).isEqualTo(1);
        assertThat(row.path("activeMeetingCode").isNull()).isTrue();
        assertThat(row.path("lastMeetingDate").asText()).isEqualTo(meetingDate.toString());
        assertThat(row.path("latestMeetingRemarks").asText()).isEqualTo(remarks);
        assertThat(row.path("nextPlanDate").asText()).isEqualTo(nextPlan.toString());
        assertThat(row.path("hasPendingPcVerification").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("Scenario 4: Completed Meeting Verified by PC -> hasPendingPcVerification = false")
    void test4_CompletedMeetingVerified() throws Exception {
        Client client = createTestClient(rmUser, "VERIF");
        LocalDate meetingDate = LocalDate.now().minusDays(5);
        LocalDate nextPlan = LocalDate.now().plusDays(7);
        String remarks = "Meeting verified by PC team";

        ClientMeeting meeting = createMeeting(client, 1, MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, meetingDate, remarks, nextPlan, false);
        meeting.setVerifiedByPc(true);
        clientMeetingRepository.save(meeting);
        createVerification(meeting, 1, true, VerificationStatus.VERIFIED, nextPlan, false);

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode row = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("content").get(0);
        assertThat(row.path("totalMeetings").asInt()).isEqualTo(1);
        assertThat(row.path("lastMeetingDate").asText()).isEqualTo(meetingDate.toString());
        assertThat(row.path("latestMeetingRemarks").asText()).isEqualTo(remarks);
        assertThat(row.path("nextPlanDate").asText()).isEqualTo(nextPlan.toString());
        assertThat(row.path("hasPendingPcVerification").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("Scenario 5: Completed Meeting Rejected by PC -> hasPendingPcVerification = false")
    void test5_CompletedMeetingRejected() throws Exception {
        Client client = createTestClient(rmUser, "REJ");
        LocalDate meetingDate = LocalDate.now().minusDays(3);
        LocalDate nextPlan = LocalDate.now().plusDays(5);
        String remarks = "Needs resubmission with location proof";

        ClientMeeting meeting = createMeeting(client, 1, MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, meetingDate, remarks, nextPlan, false);
        createVerification(meeting, 1, true, VerificationStatus.REJECTED, nextPlan, false);

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode row = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("content").get(0);
        assertThat(row.path("totalMeetings").asInt()).isEqualTo(1);
        assertThat(row.path("lastMeetingDate").asText()).isEqualTo(meetingDate.toString());
        assertThat(row.path("latestMeetingRemarks").asText()).isEqualTo(remarks);
        assertThat(row.path("nextPlanDate").asText()).isEqualTo(nextPlan.toString());
        assertThat(row.path("hasPendingPcVerification").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("Scenario 6: Resubmitted Meeting (Attempt 2 Pending) -> returns latest remarks and hasPendingPcVerification = true")
    void test6_ResubmittedMeeting() throws Exception {
        Client client = createTestClient(rmUser, "RESUB");
        LocalDate meetingDate = LocalDate.now().minusDays(2);
        LocalDate originalPlan = LocalDate.now().plusDays(5);
        LocalDate resubmittedPlan = LocalDate.now().plusDays(15);
        String originalRemarks = "Initial attempt remarks";
        String resubmittedRemarks = "Resubmitted with accurate meeting notes";

        ClientMeeting meeting = createMeeting(client, 1, MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, meetingDate, originalRemarks, originalPlan, false);

        // Attempt 1: Rejected (isCurrent = false)
        createVerification(meeting, 1, false, VerificationStatus.REJECTED, originalPlan, false);

        // Update meeting row with resubmitted values (as done by service during resubmission)
        meeting.setRemarks(resubmittedRemarks);
        meeting.setNextPlanDate(resubmittedPlan);
        clientMeetingRepository.save(meeting);

        // Attempt 2: Resubmitted (isCurrent = true, PENDING)
        createVerification(meeting, 2, true, VerificationStatus.PENDING, resubmittedPlan, false);

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode row = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("content").get(0);
        assertThat(row.path("totalMeetings").asInt()).isEqualTo(1);
        assertThat(row.path("lastMeetingDate").asText()).isEqualTo(meetingDate.toString());
        assertThat(row.path("latestMeetingRemarks").asText()).isEqualTo(resubmittedRemarks);
        assertThat(row.path("nextPlanDate").asText()).isEqualTo(resubmittedPlan.toString());
        assertThat(row.path("hasPendingPcVerification").asBoolean()).isTrue();
    }

    @Test
    @DisplayName("Scenario 7: Completed Meeting + Subsequent Scheduled Meeting -> both active and last meeting populated")
    void test7_CompletedMeetingAndSubsequentScheduledMeeting() throws Exception {
        Client client = createTestClient(rmUser, "COMPL_SCHED");
        LocalDate pastDate = LocalDate.now().minusDays(10);
        LocalDate schedDate = LocalDate.now().plusDays(4);
        LocalDate nextPlan = LocalDate.now().plusDays(4);

        // Meeting 1: Completed & Verified
        ClientMeeting m1 = createMeeting(client, 1, MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, pastDate, "Meeting 1 completed", nextPlan, false);
        m1.setVerifiedByPc(true);
        clientMeetingRepository.save(m1);
        createVerification(m1, 1, true, VerificationStatus.VERIFIED, nextPlan, false);

        // Meeting 2: Scheduled follow-up
        ClientMeeting m2 = createMeeting(client, 2, MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED, schedDate, null, null, false);

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode row = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("content").get(0);
        assertThat(row.path("totalMeetings").asInt()).isEqualTo(2);
        assertThat(row.path("activeMeetingCode").asText()).isEqualTo(m2.getMeetingCode());
        assertThat(row.path("activeMeetingStatus").asText()).isEqualTo("SCHEDULED");
        assertThat(row.path("activeMeetingDate").asText()).isEqualTo(schedDate.toString());
        assertThat(row.path("lastMeetingDate").asText()).isEqualTo(pastDate.toString());
        assertThat(row.path("latestMeetingRemarks").asText()).isEqualTo("Meeting 1 completed");
        assertThat(row.path("nextPlanDate").asText()).isEqualTo(nextPlan.toString());
        assertThat(row.path("hasPendingPcVerification").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("Scenario 8: Not Conducted Meeting -> populated as latest submitted meeting")
    void test8_NotConductedMeeting() throws Exception {
        Client client = createTestClient(rmUser, "NOT_COND");
        LocalDate meetingDate = LocalDate.now().minusDays(1);
        LocalDate nextPlan = LocalDate.now().plusDays(3);
        String remarks = "Client was out of station for surgery";

        createMeeting(client, 1, MeetingStatus.NOT_CONDUCTED, MeetingConductStatus.NOT_CONDUCTED, meetingDate, remarks, nextPlan, false);

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode row = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("content").get(0);
        assertThat(row.path("totalMeetings").asInt()).isEqualTo(1);
        assertThat(row.path("activeMeetingCode").isNull()).isTrue();
        assertThat(row.path("lastMeetingDate").asText()).isEqualTo(meetingDate.toString());
        assertThat(row.path("latestMeetingRemarks").asText()).isEqualTo(remarks);
        assertThat(row.path("nextPlanDate").asText()).isEqualTo(nextPlan.toString());
        assertThat(row.path("hasPendingPcVerification").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("Scenario 9: Null Remarks and Null NextPlanDate -> returns null without fallback")
    void test9_NullRemarksAndNullNextPlanDate() throws Exception {
        Client client = createTestClient(rmUser, "NULL_VALS");
        LocalDate meetingDate = LocalDate.now().minusDays(4);

        createMeeting(client, 1, MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, meetingDate, null, null, false);

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode row = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("content").get(0);
        assertThat(row.path("totalMeetings").asInt()).isEqualTo(1);
        assertThat(row.path("lastMeetingDate").asText()).isEqualTo(meetingDate.toString());
        assertThat(row.path("latestMeetingRemarks").isNull()).isTrue();
        assertThat(row.path("nextPlanDate").isNull()).isTrue();
    }

    @Test
    @DisplayName("Scenario 10: Soft-Deleted Meetings Excluded -> soft-deleted records do not affect active, latest, or count")
    void test10_SoftDeletedMeetingsExcluded() throws Exception {
        Client client = createTestClient(rmUser, "SOFT_DEL");
        LocalDate pastDate = LocalDate.now().minusDays(7);
        LocalDate activeDate = LocalDate.now().minusDays(2);
        LocalDate deletedSchedDate = LocalDate.now().plusDays(5);

        // Meeting 1: Soft-deleted completed
        createMeeting(client, 1, MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, pastDate, "Deleted old meeting", null, true);

        // Meeting 2: Active completed meeting
        createMeeting(client, 2, MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, activeDate, "Valid active meeting", LocalDate.now().plusDays(10), false);

        // Meeting 3: Soft-deleted scheduled meeting
        createMeeting(client, 3, MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED, deletedSchedDate, null, null, true);

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode row = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("content").get(0);
        // Only Meeting 2 is non-deleted
        assertThat(row.path("totalMeetings").asInt()).isEqualTo(1);
        assertThat(row.path("activeMeetingCode").isNull()).isTrue(); // soft-deleted scheduled meeting is excluded
        assertThat(row.path("lastMeetingDate").asText()).isEqualTo(activeDate.toString());
        assertThat(row.path("latestMeetingRemarks").asText()).isEqualTo("Valid active meeting");
    }

    @Test
    @DisplayName("Scenario 11: Sequence-Descending Determinism -> higher sequence strictly takes precedence")
    void test11_SequenceDescendingDeterminism() throws Exception {
        Client client = createTestClient(rmUser, "SEQ_DET");
        LocalDate date1 = LocalDate.now().minusDays(20);
        LocalDate date2 = LocalDate.now().minusDays(5);

        createMeeting(client, 1, MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, date1, "Sequence 1 Remarks", LocalDate.now().minusDays(10), false);
        createMeeting(client, 2, MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, date2, "Sequence 2 Remarks", LocalDate.now().plusDays(20), false);

        MvcResult result = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", client.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode row = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("content").get(0);
        assertThat(row.path("totalMeetings").asInt()).isEqualTo(2);
        assertThat(row.path("lastMeetingDate").asText()).isEqualTo(date2.toString());
        assertThat(row.path("latestMeetingRemarks").asText()).isEqualTo("Sequence 2 Remarks");
        assertThat(row.path("nextPlanDate").asText()).isEqualTo(LocalDate.now().plusDays(20).toString());
    }

    @Test
    @DisplayName("Scenario 12: RM/SC Isolation and Pagination -> RM only sees assigned clients, Admin sees all")
    void test12_RmScIsolationAndPagination() throws Exception {
        Client clientRm1 = createTestClient(rmUser, "RM1_ISOL");
        Client clientRm2 = createTestClient(rmUser2, "RM2_ISOL");

        // 1. Request as rmUser: must see clientRm1
        MvcResult rmResult = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", clientRm1.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode rmItems = objectMapper.readTree(rmResult.getResponse().getContentAsString()).path("data").path("content");
        assertThat(rmItems.size()).isEqualTo(1);
        assertThat(rmItems.get(0).path("clientCode").asText()).isEqualTo(clientRm1.getClientCode());

        // 2. Request as rmUser searching clientRm2: must NOT see clientRm2 (zero items)
        MvcResult rm2Check = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", clientRm2.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode rm2Items = objectMapper.readTree(rm2Check.getResponse().getContentAsString()).path("data").path("content");
        assertThat(rm2Items.size()).isEqualTo(0);

        // 3. Request as adminUser: can see clientRm1 and clientRm2
        MvcResult adminResult1 = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", clientRm1.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(adminUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(adminResult1.getResponse().getContentAsString()).path("data").path("content").size()).isEqualTo(1);

        MvcResult adminResult2 = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("search", clientRm2.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(adminUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(adminResult2.getResponse().getContentAsString()).path("data").path("content").size()).isEqualTo(1);

        // 4. Request as adminUser with salesPersonCode filter
        MvcResult adminFilterResult = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("salesPersonCode", rmUser.getEmployeeCode())
                        .param("search", clientRm1.getClientCode())
                        .with(user(customUserDetailsService.loadUserByUsername(adminUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(objectMapper.readTree(adminFilterResult.getResponse().getContentAsString()).path("data").path("content").size()).isEqualTo(1);

        // 5. Pagination check: size=1
        MvcResult pageResult = mockMvc.perform(get("/v1/clients/work-follow")
                        .param("size", "1")
                        .with(user(customUserDetailsService.loadUserByUsername(rmUser.getEmail()))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode pageData = objectMapper.readTree(pageResult.getResponse().getContentAsString()).path("data");
        assertThat(pageData.path("content").size()).isEqualTo(1);
        assertThat(pageData.path("totalElements").asInt()).isGreaterThanOrEqualTo(1);
    }
}
