package com.blueant_crm_erp.client;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.dto.request.ClientMeetingVerificationSearchRequest;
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
import com.blueant_crm_erp.lead.enums.*;
import com.blueant_crm_erp.lead.repository.LeadRepository;
import com.blueant_crm_erp.meeting.dto.request.MeetingSearchRequest;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.*;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.repository.MeetingVerificationRepository;
import com.blueant_crm_erp.permission.entity.Permission;
import com.blueant_crm_erp.permission.repository.PermissionRepository;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.role.entity.RolePermission;
import com.blueant_crm_erp.role.repository.RolePermissionRepository;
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
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManagerFactory;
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
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
public class MeetingQueryPerformanceHardeningIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private DataSource dataSource;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserDetailsService customUserDetailsService;

    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private RolePermissionRepository rolePermissionRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DesignationRepository designationRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private PermissionRepository permissionRepository;

    @Autowired private LeadRepository leadRepository;
    @Autowired private MeetingRepository meetingRepository;
    @Autowired private MeetingVerificationRepository meetingVerificationRepository;

    @Autowired private ClientRepository clientRepository;
    @Autowired private ClientMeetingRepository clientMeetingRepository;
    @Autowired private ClientMeetingVerificationRepository clientMeetingVerificationRepository;
    @Autowired private ClientMeetingVerificationBusinessItemRepository businessItemRepository;

    private User pcUser;
    private User adminUser;
    private User rmUser;
    private User scUser;
    private List<User> distinctRmUsers;
    private Team defaultTeam;
    private Department salesDept;
    private Department crmDept;
    private String batchTag;

    @BeforeEach
    void verifyDatabaseIsolationGuard() throws Exception {
        String currentDb = jdbcTemplate.queryForObject("SELECT DATABASE()", String.class);
        String catalog;
        String jdbcUrl;
        try (Connection conn = dataSource.getConnection()) {
            catalog = conn.getCatalog();
            jdbcUrl = conn.getMetaData().getURL();
        }
        if (!"blueant_crm_test".equalsIgnoreCase(currentDb) || !"blueant_crm_test".equalsIgnoreCase(catalog)) {
            throw new IllegalStateException("FATAL SAFETY VIOLATION: Tests MUST run strictly against 'blueant_crm_test'! Found=" + currentDb);
        }
        if (jdbcUrl.toLowerCase().contains("blueant_crm") && !jdbcUrl.toLowerCase().contains("blueant_crm_test")) {
            throw new IllegalStateException("FATAL SAFETY VIOLATION: Target JDBC URL points to non-test schema: " + jdbcUrl);
        }
    }

    @BeforeEach
    void setUp() {
        batchTag = "P1Q_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();

        salesDept = departmentRepository.findByCodeIgnoreCaseAndDeletedFalse(BootstrapConstants.DEPT_SALES)
                .orElseGet(() -> departmentRepository.save(Department.builder().name("Sales").code(BootstrapConstants.DEPT_SALES).status(Status.ACTIVE).build()));

        crmDept = departmentRepository.findByCodeIgnoreCaseAndDeletedFalse(BootstrapConstants.DEPT_CRM)
                .orElseGet(() -> departmentRepository.save(Department.builder().name("CRM").code(BootstrapConstants.DEPT_CRM).status(Status.ACTIVE).build()));

        defaultTeam = teamRepository.findAll().stream().findFirst()
                .orElseGet(() -> teamRepository.save(Team.builder()
                        .teamCode("TEAM_PERF_1")
                        .teamName("Perf Team 1")
                        .department(salesDept)
                        .status(Status.ACTIVE)
                        .build()));

        pcUser = createTestUser("PC_PERF", BootstrapConstants.ROLE_PC_COORDINATOR, BootstrapConstants.DESIG_PC, crmDept, 4, "MEETING_VERIFY", "MEETING_READ");
        adminUser = createTestUser("ADM_PERF", BootstrapConstants.ROLE_ADMIN, BootstrapConstants.DESIG_BH, crmDept, 1, "MEETING_VERIFY", "MEETING_READ", "MEETING_UPDATE");
        rmUser = createTestUser("RM_PERF", BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, BootstrapConstants.DESIG_RM, salesDept, 4, "MEETING_UPDATE", "MEETING_READ");
        scUser = createTestUser("SC_PERF", BootstrapConstants.ROLE_SALES_COORDINATOR, BootstrapConstants.DESIG_SC, salesDept, 4, "MEETING_UPDATE", "MEETING_READ");

        distinctRmUsers = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            distinctRmUsers.add(createTestUser("EMP" + i, i % 2 == 0 ? BootstrapConstants.ROLE_RELATIONSHIP_MANAGER : BootstrapConstants.ROLE_SALES_COORDINATOR,
                    i % 2 == 0 ? BootstrapConstants.DESIG_RM : BootstrapConstants.DESIG_SC, salesDept, 4, "MEETING_UPDATE", "MEETING_READ"));
        }

        seedProspectMeetings();
        seedClientMeetings();
    }

    private void seedProspectMeetings() {
        for (int i = 0; i < 8; i++) {
            User owner = distinctRmUsers.get(i % distinctRmUsers.size());
            Lead lead = leadRepository.save(Lead.builder()
                    .leadCode("LD-" + batchTag + "-" + i)
                    .uniqueLeadId(UUID.randomUUID().toString())
                    .clientName(batchTag + " Lead " + i)
                    .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                    .location("Delhi")
                    .leadSource(LeadSource.FIELD_VISIT)
                    .leadType(LeadType.MUTUAL_FUND)
                    .priority(LeadPriority.MEDIUM)
                    .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                    .leadStatus(LeadStatus.WORK_IN_PROGRESS)
                    .leadStage(LeadStage.FOLLOW_UP)
                    .assignedSalesPerson(owner)
                    .build());

            boolean isNotConducted = (i % 3 == 0);
            MeetingStatus mStatus = isNotConducted ? MeetingStatus.NOT_CONDUCTED : MeetingStatus.COMPLETED;
            MeetingConductStatus conduct = isNotConducted ? MeetingConductStatus.NOT_CONDUCTED : MeetingConductStatus.CONDUCTED;
            VerificationStatus vStatus = (i % 2 == 0) ? VerificationStatus.VERIFIED : VerificationStatus.PENDING;

            Meeting meeting = meetingRepository.save(Meeting.builder()
                    .meetingCode("MTG-" + batchTag + "-" + i)
                    .meetingNumber(1)
                    .meetingType(MeetingType.INTRO)
                    .meetingTitle("Intro Meeting")
                    .lead(lead)
                    .assignedEmployee(owner)
                    .meetingMode(MeetingMode.PHYSICAL)
                    .meetingDate(LocalDate.now().minusDays(i))
                    .meetingTime(isNotConducted ? null : LocalTime.of(10, 0))
                    .meetingStatus(mStatus)
                    .meetingConducted(conduct)
                    .status(Status.ACTIVE)
                    .aloneWith("SELF")
                    .meetingRemarks("Prospect remarks " + i)
                    .nextMeetingDate(LocalDate.now().plusDays(7 + i))
                    .build());

            MeetingVerification mv = meetingVerificationRepository.save(MeetingVerification.builder()
                    .meeting(meeting)
                    .verificationStatus(vStatus)
                    .verifiedBy(vStatus == VerificationStatus.VERIFIED ? pcUser.getEmployeeCode() : null)
                    .verifiedAt(vStatus == VerificationStatus.VERIFIED ? LocalDateTime.now() : null)
                    .aloneWith("SELF")
                    .meetingCode(meeting.getMeetingCode())
                    .meetingNumber(meeting.getMeetingNumber())
                    .meetingType(meeting.getMeetingType())
                    .meetingTitle(meeting.getMeetingTitle())
                    .leadId(lead.getId())
                    .leadCode(lead.getLeadCode())
                    .clientName(lead.getClientName())
                    .mobileNumber(lead.getMobileNumber())
                    .assignedEmployeeId(owner.getId())
                    .employeeCode(owner.getEmployeeCode())
                    .employeeName(owner.getFullName())
                    .meetingDate(meeting.getMeetingDate())
                    .meetingStatus(mStatus)
                    .status(Status.ACTIVE)
                    .meetingConducted(conduct)
                    .build());
            meeting.setVerification(mv);
        }

        // Also seed 2 SCHEDULED meetings with NO verification row (testing inverse @OneToOne null case)
        for (int i = 8; i < 10; i++) {
            User owner = rmUser;
            Lead lead = leadRepository.save(Lead.builder()
                    .leadCode("LD-" + batchTag + "-" + i)
                    .uniqueLeadId(UUID.randomUUID().toString())
                    .clientName(batchTag + " SchedLead " + i)
                    .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                    .location("Mumbai")
                    .leadSource(LeadSource.FIELD_VISIT)
                    .leadType(LeadType.MUTUAL_FUND)
                    .priority(LeadPriority.MEDIUM)
                    .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                    .leadStatus(LeadStatus.MEETING_SCHEDULED)
                    .leadStage(LeadStage.INTRO_MEETING_SCHEDULED)
                    .assignedSalesPerson(owner)
                    .build());

            meetingRepository.save(Meeting.builder()
                    .meetingCode("MTG-" + batchTag + "-" + i)
                    .meetingNumber(1)
                    .meetingType(MeetingType.INTRO)
                    .meetingTitle("Intro Meeting")
                    .lead(lead)
                    .assignedEmployee(owner)
                    .meetingMode(MeetingMode.PHYSICAL)
                    .meetingDate(LocalDate.now().plusDays(i))
                    .meetingTime(LocalTime.of(11, 30))
                    .meetingStatus(MeetingStatus.SCHEDULED)
                    .meetingConducted(MeetingConductStatus.NOT_CONDUCTED)
                    .status(Status.ACTIVE)
                    .build());
        }
    }

    private void seedClientMeetings() {
        for (int i = 0; i < 8; i++) {
            User owner = distinctRmUsers.get(i % distinctRmUsers.size());
            Client client = clientRepository.save(Client.builder()
                    .clientCode("CL-" + batchTag + "-" + i)
                    .clientName(batchTag + " Client " + i)
                    .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                    .location("Delhi")
                    .clinicAddress("Clinic " + i)
                    .clientStatus(ClientStatus.ACTIVE)
                    .salesPerson(owner)
                    .build());

            boolean isNotConducted = (i % 4 == 0);
            boolean isVerified = (i % 2 == 0);
            boolean hasBusinessItems = isVerified && !isNotConducted && (i % 4 == 2);

            ClientMeeting cm = clientMeetingRepository.save(ClientMeeting.builder()
                    .meetingCode("CLM-" + batchTag + "-" + i)
                    .meetingNumber(1)
                    .client(client)
                    .assignedEmployee(owner)
                    .meetingMode(MeetingMode.PHYSICAL)
                    .meetingDate(LocalDate.now().minusDays(i))
                    .meetingTime(isNotConducted ? null : LocalTime.of(10, 0))
                    .meetingStatus(isNotConducted ? MeetingStatus.NOT_CONDUCTED : MeetingStatus.COMPLETED)
                    .meetingConducted(isNotConducted ? MeetingConductStatus.NOT_CONDUCTED : MeetingConductStatus.CONDUCTED)
                    .businessGenerated(hasBusinessItems ? "YES" : "NO")
                    .remarks("Client meeting remarks " + i)
                    .nextPlanDate(LocalDate.now().plusDays(10 + i))
                    .verifiedByPc(isVerified)
                    .build());

            if (i == 0) {
                // Attempt 1 REJECTED (historical isCurrent=false), Attempt 2 VERIFIED (isCurrent=true)
                clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                        .clientMeeting(cm)
                        .attemptNumber(1)
                        .isCurrent(false)
                        .verificationStatus(VerificationStatus.REJECTED)
                        .rejectionReason("Attempt 1 rejected")
                        .verifiedBy(pcUser.getEmployeeCode())
                        .verifiedAt(LocalDateTime.now().minusDays(1))
                        .build());
                clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                        .clientMeeting(cm)
                        .attemptNumber(2)
                        .isCurrent(true)
                        .verificationStatus(VerificationStatus.VERIFIED)
                        .remarks("Attempt 2 verified")
                        .verifiedBy(pcUser.getEmployeeCode())
                        .verifiedAt(LocalDateTime.now())
                        .nextFollowupDate(cm.getNextPlanDate())
                        .build());
            } else {
                ClientMeetingVerification verif = clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                        .clientMeeting(cm)
                        .attemptNumber(1)
                        .isCurrent(true)
                        .verificationStatus(isVerified ? VerificationStatus.VERIFIED : VerificationStatus.PENDING)
                        .businessGenerated(isVerified ? (hasBusinessItems ? "YES" : "NO") : null)
                        .remarks(isVerified ? "Verified remarks " + i : null)
                        .verifiedBy(isVerified ? pcUser.getEmployeeCode() : null)
                        .verifiedAt(isVerified ? LocalDateTime.now() : null)
                        .nextFollowupDate(cm.getNextPlanDate())
                        .build());

                if (hasBusinessItems) {
                    businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                            .verification(verif)
                            .businessType("SIP STP Start")
                            .amount(new BigDecimal("15000.00"))
                            .build());
                    businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                            .verification(verif)
                            .businessType("KYC")
                            .amount(null)
                            .build());
                }
            }
        }

        // Legacy fallback row (NO child rows in client_meeting_verification_business_items, owned by scUser for RBAC check)
        Client scClient = clientRepository.save(Client.builder()
                .clientCode("CL-" + batchTag + "-8")
                .clientName(batchTag + " Client 8 LegacySC")
                .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                .location("Pune")
                .clinicAddress("Clinic 8")
                .clientStatus(ClientStatus.ACTIVE)
                .salesPerson(scUser)
                .build());
        ClientMeeting scCm = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("CLM-" + batchTag + "-8")
                .meetingNumber(1)
                .client(scClient)
                .assignedEmployee(scUser)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(LocalDate.now().minusDays(1))
                .meetingTime(LocalTime.of(14, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .businessGenerated("YES")
                .businessTypes("SIP STP Start")
                .remarks("Legacy SC meeting")
                .nextPlanDate(LocalDate.now().plusDays(15))
                .verifiedByPc(true)
                .build());
        clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(scCm)
                .attemptNumber(1)
                .isCurrent(true)
                .verificationStatus(VerificationStatus.VERIFIED)
                .businessGenerated("YES")
                .businessTypes("SIP STP Start")
                .investmentType("SIP STP Start")
                .investmentAmount(new BigDecimal("25000.00"))
                .remarks("Legacy verified")
                .verifiedBy(pcUser.getEmployeeCode())
                .verifiedAt(LocalDateTime.now())
                .nextFollowupDate(scCm.getNextPlanDate())
                .build());
    }

    private User createTestUser(String prefix, String roleCode, String desigCode, Department dept, int hierarchyLevel, String... permissions) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        Role role = roleRepository.findByCodeIgnoreCase(roleCode)
                .orElseGet(() -> roleRepository.save(Role.builder()
                        .code(roleCode).name(roleCode).status(Status.ACTIVE).systemRole(true).defaultRole(false).build()));

        for (String permCode : permissions) {
            Permission perm = permissionRepository.findByCodeIgnoreCase(permCode)
                    .orElseGet(() -> permissionRepository.save(Permission.builder()
                            .code(permCode).name(permCode).module("TEST").displayOrder(1).status(Status.ACTIVE).build()));
            if (!rolePermissionRepository.existsByRoleIdAndPermissionId(role.getId(), perm.getId())) {
                rolePermissionRepository.save(RolePermission.builder().role(role).permission(perm).build());
            }
        }

        Designation desig = designationRepository.findByCodeIgnoreCase(desigCode)
                .orElseGet(() -> designationRepository.save(Designation.builder()
                        .code(desigCode).name(desigCode).department(dept).hierarchyLevel(hierarchyLevel).status(Status.ACTIVE).build()));

        return userRepository.save(User.builder()
                .employeeCode(prefix + "_" + suffix)
                .email(prefix.toLowerCase() + "_" + suffix + "@blueant.com")
                .password("$2a$10$dummyHashedPasswordForTestEnvironment")
                .firstName(prefix)
                .lastName("Tester")
                .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                .status(Status.ACTIVE)
                .accountEnabled(true)
                .role(role)
                .designation(desig)
                .department(dept)
                .team(defaultTeam)
                .gender(Gender.MALE)
                .deleted(false)
                .build());
    }

    private Statistics resetAndGetStats() {
        SessionFactory sf = entityManagerFactory.unwrap(SessionFactory.class);
        Statistics stats = sf.getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();
        return stats;
    }

    @Test
    @DisplayName("Measure & Verify SQL counts across Prospect & Client Meeting queues and searches")
    void measureAndVerifyAllEndpoints() throws Exception {
        UserDetails pcPrincipal = customUserDetailsService.loadUserByUsername(pcUser.getEmployeeCode());
        UserDetails adminPrincipal = customUserDetailsService.loadUserByUsername(adminUser.getEmployeeCode());
        UserDetails rmPrincipal = customUserDetailsService.loadUserByUsername(rmUser.getEmployeeCode());
        UserDetails scPrincipal = customUserDetailsService.loadUserByUsername(scUser.getEmployeeCode());

        // 1. Client Pending Verification Queue (GET /v1/client-meetings/verification/pending)
        Statistics stats1 = resetAndGetStats();
        MvcResult pendingRes = mockMvc.perform(get("/v1/client-meetings/verification/pending")
                        .param("page", "0")
                        .param("size", "10")
                        .with(user(pcPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray())
                .andReturn();
        long qPending = stats1.getPrepareStatementCount();
        long cPending = stats1.getCollectionFetchCount();
        long ePending = stats1.getEntityFetchCount();

        // 2. Client Verified Verification Queue (GET /v1/client-meetings/verification/verified)
        Statistics stats2 = resetAndGetStats();
        MvcResult verifiedRes = mockMvc.perform(get("/v1/client-meetings/verification/verified")
                        .param("page", "0")
                        .param("size", "10")
                        .with(user(pcPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray())
                .andReturn();
        long qVerified = stats2.getPrepareStatementCount();
        long cVerified = stats2.getCollectionFetchCount();
        long eVerified = stats2.getEntityFetchCount();

        // 3. Client Verification Search (POST /v1/client-meetings/verification/search) - all statuses (0 items + multiple items + legacy fallback)
        ClientMeetingVerificationSearchRequest clientSearchReq = ClientMeetingVerificationSearchRequest.builder()
                .keyword(batchTag)
                .build();
        Statistics stats3 = resetAndGetStats();
        MvcResult clientSearchRes = mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "0")
                        .param("size", "10")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(clientSearchReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(9))
                .andReturn();
        long qClientSearch = stats3.getPrepareStatementCount();
        long cClientSearch = stats3.getCollectionFetchCount();
        long eClientSearch = stats3.getEntityFetchCount();

        // Verify attempt history, zero vs multiple business items, and legacy fallback payload correctness
        JsonNode searchContent = objectMapper.readTree(clientSearchRes.getResponse().getContentAsString()).path("data").path("content");
        assertThat(searchContent.size()).isEqualTo(9);

        JsonNode attempt2Row = findByMeetingCode(searchContent, "CLM-" + batchTag + "-0");
        assertThat(attempt2Row.path("attemptNumber").asInt()).isEqualTo(2);
        assertThat(attempt2Row.path("isCurrent").asBoolean()).isTrue();
        assertThat(attempt2Row.path("verificationStatus").asText()).isEqualTo("VERIFIED");
        assertThat(attempt2Row.path("businessItems").size()).isZero();

        JsonNode multiItemRow = findByMeetingCode(searchContent, "CLM-" + batchTag + "-2");
        assertThat(multiItemRow.path("businessItems").size()).isEqualTo(2);

        JsonNode zeroItemNoBizRow = findByMeetingCode(searchContent, "CLM-" + batchTag + "-4");
        assertThat(zeroItemNoBizRow.path("verificationStatus").asText()).isEqualTo("VERIFIED");
        assertThat(zeroItemNoBizRow.path("businessItems").size()).isZero();

        JsonNode legacyFallbackRow = findByMeetingCode(searchContent, "CLM-" + batchTag + "-8");
        assertThat(legacyFallbackRow.path("businessItems").size()).isEqualTo(1);
        assertThat(legacyFallbackRow.path("businessItems").get(0).path("businessType").asText()).isEqualTo("SIP STP Start");
        assertThat(legacyFallbackRow.path("businessItems").get(0).path("amount").decimalValue())
                .isEqualByComparingTo(new BigDecimal("25000.00"));

        // 3b. Client Search with small page size (size=2) to exercise COUNT query safety
        Statistics stats3b = resetAndGetStats();
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "0")
                        .param("size", "2")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(clientSearchReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(9))
                .andExpect(jsonPath("$.data.totalPages").value(5))
                .andExpect(jsonPath("$.data.content.length()").value(2));
        long qClientSearchP2 = stats3b.getPrepareStatementCount();
        long cClientSearchP2 = stats3b.getCollectionFetchCount();
        assertThat(cClientSearchP2).isZero();

        // 4. Prospect Meeting Paginated Search (POST /v1/meetings/search)
        MeetingSearchRequest prospectSearchReq = MeetingSearchRequest.builder()
                .keyword(batchTag)
                .verificationStatus(VerificationStatus.VERIFIED)
                .build();
        Statistics stats4 = resetAndGetStats();
        mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "0")
                        .param("size", "10")
                        .with(user(adminPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(prospectSearchReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(4));
        long qProspectSearch = stats4.getPrepareStatementCount();
        long cProspectSearch = stats4.getCollectionFetchCount();
        long eProspectSearch = stats4.getEntityFetchCount();

        // 4b. Prospect Search with small page size (size=2) to exercise COUNT query safety
        Statistics stats4b = resetAndGetStats();
        mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "0")
                        .param("size", "2")
                        .with(user(adminPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(prospectSearchReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(4))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.content.length()").value(2));
        long qProspectSearchP2 = stats4b.getPrepareStatementCount();
        long eProspectSearchP2 = stats4b.getEntityFetchCount();
        assertThat(qProspectSearchP2).isLessThanOrEqualTo(2L);
        assertThat(eProspectSearchP2).isZero();

        // 5. Prospect Meeting Queue List (GET /v1/meetings?verificationStatus=PENDING and unsubmitted SCHEDULED)
        Statistics stats5 = resetAndGetStats();
        mockMvc.perform(get("/v1/meetings")
                        .param("search", batchTag)
                        .param("verificationStatus", "PENDING")
                        .with(user(pcPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));
        long qProspectQueue = stats5.getPrepareStatementCount();
        long eProspectQueue = stats5.getEntityFetchCount();

        // 6. Prospect Scheduled List (verification == null on inverse @OneToOne)
        Statistics stats6 = resetAndGetStats();
        mockMvc.perform(get("/v1/meetings")
                        .param("search", batchTag)
                        .with(user(rmPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
        long qProspectSched = stats6.getPrepareStatementCount();
        long eProspectSched = stats6.getEntityFetchCount();

        // 7. RBAC: SC caller sees ONLY SC's client meeting; RM caller sees ONLY RM's prospect meetings
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(scPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(clientSearchReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].meetingCode").value("CLM-" + batchTag + "-8"));

        UserDetails emp0Principal = customUserDetailsService.loadUserByUsername(distinctRmUsers.get(0).getEmployeeCode());
        MeetingSearchRequest emp0VerifiedSearch = MeetingSearchRequest.builder()
                .keyword(batchTag)
                .verificationStatus(VerificationStatus.VERIFIED)
                .build();
        mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "0")
                        .param("size", "10")
                        .with(user(emp0Principal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(emp0VerifiedSearch)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // 8. Hard assertions preventing N+1 regressions
        assertThat(cPending).isZero();
        assertThat(cVerified).isZero();
        assertThat(cClientSearch).isZero();
        assertThat(qProspectSearch).isLessThanOrEqualTo(2L);
        assertThat(cProspectSearch).isZero();
        assertThat(eProspectSearch).isZero();
        assertThat(qProspectQueue).isEqualTo(1L);
        assertThat(eProspectQueue).isZero();
        assertThat(qProspectSched).isEqualTo(1L);
        assertThat(eProspectSched).isZero();

        System.out.println("================================================================================");
        System.out.println("[QUERY STATS REPORT]");
        System.out.println("  Client /pending        : stmts=" + qPending + ", collFetch=" + cPending + ", entityFetch=" + ePending + ", rows=" + objectMapper.readTree(pendingRes.getResponse().getContentAsString()).path("data").path("content").size());
        System.out.println("  Client /verified       : stmts=" + qVerified + ", collFetch=" + cVerified + ", entityFetch=" + eVerified + ", rows=" + objectMapper.readTree(verifiedRes.getResponse().getContentAsString()).path("data").path("content").size());
        System.out.println("  Client /search (9 rows): stmts=" + qClientSearch + ", collFetch=" + cClientSearch + ", entityFetch=" + eClientSearch);
        System.out.println("  Client /search (p2)    : stmts=" + qClientSearchP2 + ", collFetch=" + cClientSearchP2);
        System.out.println("  Prospect /search (4)   : stmts=" + qProspectSearch + ", collFetch=" + cProspectSearch + ", entityFetch=" + eProspectSearch);
        System.out.println("  Prospect /search (p2)  : stmts=" + qProspectSearchP2 + ", entityFetch=" + eProspectSearchP2);
        System.out.println("  Prospect GET PENDING(4): stmts=" + qProspectQueue + ", entityFetch=" + eProspectQueue);
        System.out.println("  Prospect GET SCHED (2) : stmts=" + qProspectSched + ", entityFetch=" + eProspectSched);
        System.out.println("================================================================================");
    }

    private JsonNode findByMeetingCode(JsonNode array, String meetingCode) {
        for (JsonNode node : array) {
            if (meetingCode.equals(node.path("meetingCode").asText())) {
                return node;
            }
        }
        throw new AssertionError("Missing meetingCode in response: " + meetingCode);
    }
}
