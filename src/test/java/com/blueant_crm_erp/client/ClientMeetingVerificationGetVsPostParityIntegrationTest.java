package com.blueant_crm_erp.client;

import com.blueant_crm_erp.auth.jwt.JwtTokenProvider;
import com.blueant_crm_erp.auth.security.CustomUserDetails;
import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.dto.request.ClientMeetingVerificationSearchRequest;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.repository.ClientMeetingRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingVerificationRepository;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
public class ClientMeetingVerificationGetVsPostParityIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private UserDetailsService customUserDetailsService;
    @Autowired private JwtTokenProvider jwtTokenProvider;
    @Autowired private TransactionTemplate transactionTemplate;

    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private RolePermissionRepository rolePermissionRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DesignationRepository designationRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private ClientMeetingRepository clientMeetingRepository;
    @Autowired private ClientMeetingVerificationRepository clientMeetingVerificationRepository;

    private String tag;
    private Department salesDept;
    private Department crmDept;
    private Team defaultTeam;

    private User pcUser;
    private User adminUser;
    private User superAdminUser;
    private User adminWithSmDesigUser;
    private User pcWithSmDesigUser;
    private User pureSmUser;
    private User rmUser;
    private User scUser;

    private final List<Long> createdVerifIds = new ArrayList<>();
    private final List<Long> createdMeetingIds = new ArrayList<>();
    private final List<Long> createdClientIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        tag = "PARITY_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        salesDept = departmentRepository.findByCodeIgnoreCaseAndDeletedFalse(BootstrapConstants.DEPT_SALES)
                .orElseGet(() -> departmentRepository.save(Department.builder().name("Sales").code(BootstrapConstants.DEPT_SALES).status(Status.ACTIVE).build()));
        crmDept = departmentRepository.findByCodeIgnoreCaseAndDeletedFalse(BootstrapConstants.DEPT_CRM)
                .orElseGet(() -> departmentRepository.save(Department.builder().name("CRM").code(BootstrapConstants.DEPT_CRM).status(Status.ACTIVE).build()));
        defaultTeam = teamRepository.findAll().stream().findFirst().orElseThrow();

        pcUser = createTestUser("PC", BootstrapConstants.ROLE_PC_COORDINATOR, BootstrapConstants.DESIG_PC, crmDept, "MEETING_VERIFY", "MEETING_READ");
        adminUser = createTestUser("ADM", BootstrapConstants.ROLE_ADMIN, "DESIG_ADMIN", crmDept, "MEETING_VERIFY", "MEETING_READ");
        superAdminUser = createTestUser("SADM", BootstrapConstants.ROLE_SUPER_ADMIN, BootstrapConstants.DESIG_BH, crmDept, "MEETING_VERIFY", "MEETING_READ");
        adminWithSmDesigUser = createTestUser("ADM_SM", BootstrapConstants.ROLE_ADMIN, BootstrapConstants.DESIG_SM, salesDept, "MEETING_VERIFY", "MEETING_READ");
        pcWithSmDesigUser = createTestUser("PC_SM", BootstrapConstants.ROLE_PC_COORDINATOR, BootstrapConstants.DESIG_SM, salesDept, "MEETING_VERIFY", "MEETING_READ");
        pureSmUser = createTestUser("SM", BootstrapConstants.ROLE_SALES_MANAGER, BootstrapConstants.DESIG_SM, salesDept, "MEETING_READ");
        rmUser = createTestUser("RM", BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, "RM", salesDept, "MEETING_UPDATE", "MEETING_READ");
        scUser = createTestUser("SC", BootstrapConstants.ROLE_SALES_COORDINATOR, BootstrapConstants.DESIG_SC, salesDept, "MEETING_UPDATE", "MEETING_READ");
    }

    @AfterEach
    void cleanUp() {
        for (int i = createdVerifIds.size() - 1; i >= 0; i--) {
            clientMeetingVerificationRepository.deleteById(createdVerifIds.get(i));
        }
        for (int i = createdMeetingIds.size() - 1; i >= 0; i--) {
            clientMeetingRepository.deleteById(createdMeetingIds.get(i));
        }
        for (int i = createdClientIds.size() - 1; i >= 0; i--) {
            clientRepository.deleteById(createdClientIds.get(i));
        }
        for (int i = createdUserIds.size() - 1; i >= 0; i--) {
            userRepository.deleteById(createdUserIds.get(i));
        }
    }

    private User createTestUser(String prefix, String roleCode, String desigCode, Department dept, String... permissions) {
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
                        .code(desigCode).name(desigCode).department(dept).hierarchyLevel(4).status(Status.ACTIVE).build()));

        String code = prefix + "_" + tag;
        User saved = userRepository.save(User.builder()
                .employeeCode(code)
                .email(code.toLowerCase() + "@blueant.test")
                .password("$2a$10$dummyHashedPasswordForTestEnvironment")
                .firstName(prefix)
                .lastName("Parity")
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
        createdUserIds.add(saved.getId());
        return saved;
    }

    private Client createClient(User salesPerson, String suffix) {
        Client saved = clientRepository.save(Client.builder()
                .clientCode("CL-" + tag + "-" + suffix)
                .clientName("Client " + tag + " " + suffix)
                .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                .location("Mumbai")
                .clinicAddress("BKC")
                .clientStatus(ClientStatus.ACTIVE)
                .salesPerson(salesPerson)
                .build());
        createdClientIds.add(saved.getId());
        return saved;
    }

    private ClientMeeting createMeeting(Client client, User employee, String suffix, boolean verifiedByPc) {
        ClientMeeting saved = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("CLM-" + tag + "-" + suffix)
                .meetingNumber(1)
                .client(client)
                .assignedEmployee(employee)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(LocalDate.of(2026, 11, 20))
                .meetingTime(LocalTime.of(10, 30))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .aloneWith("SELF")
                .businessGenerated("NO")
                .remarks("Meeting remarks " + suffix)
                .nextPlanDate(LocalDate.of(2026, 12, 20))
                .verifiedByPc(verifiedByPc)
                .build());
        createdMeetingIds.add(saved.getId());
        return saved;
    }

    private ClientMeetingVerification createVerification(
            ClientMeeting meeting, int attempt, boolean isCurrent, VerificationStatus status, String verifiedBy) {
        ClientMeetingVerification saved = clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(meeting)
                .attemptNumber(attempt)
                .isCurrent(isCurrent)
                .verificationStatus(status)
                .verifiedBy(verifiedBy)
                .verifiedAt(status == VerificationStatus.PENDING ? null : LocalDateTime.of(2026, 11, 21, 14, 0))
                .rejectionReason(status == VerificationStatus.REJECTED ? "Insufficient notes" : null)
                .aloneWith("SELF")
                .businessGenerated("NO")
                .remarks("Verification remarks " + attempt)
                .build());
        createdVerifIds.add(saved.getId());
        return saved;
    }

    private String issueJwt(String employeeCode) {
        return transactionTemplate.execute(s -> {
            CustomUserDetails details = (CustomUserDetails) customUserDetailsService.loadUserByUsername(employeeCode);
            return jwtTokenProvider.generateAccessToken(details, UUID.randomUUID().toString());
        });
    }

    private Statistics resetStats() {
        SessionFactory sf = entityManagerFactory.unwrap(SessionFactory.class);
        Statistics stats = sf.getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();
        return stats;
    }

    @Test
    @DisplayName("1. GET /verified and POST /search return identical VERIFIED dataset for all elevated callers including Admin/PC with SM designation")
    void testGetVerifiedVsPostSearchParityAcrossElevatedCallers() throws Exception {
        Client cRm = createClient(rmUser, "1");
        ClientMeeting mRm = createMeeting(cRm, rmUser, "1", true);
        createVerification(mRm, 1, true, VerificationStatus.VERIFIED, pcUser.getEmployeeCode());

        Client cSc = createClient(scUser, "2");
        ClientMeeting mSc = createMeeting(cSc, scUser, "2", true);
        createVerification(mSc, 1, true, VerificationStatus.VERIFIED, pcUser.getEmployeeCode());

        List<User> elevatedCallers = List.of(pcUser, adminUser, superAdminUser, adminWithSmDesigUser, pcWithSmDesigUser);
        String body = objectMapper.writeValueAsString(ClientMeetingVerificationSearchRequest.builder()
                .verificationStatuses(List.of(VerificationStatus.VERIFIED))
                .build());

        for (User caller : elevatedCallers) {
            String jwt = issueJwt(caller.getEmployeeCode());

            MvcResult getRes = mockMvc.perform(get("/v1/client-meetings/verification/verified")
                            .param("page", "0")
                            .param("size", "100")
                            .param("sort", "id,desc")
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk())
                    .andReturn();

            MvcResult postRes = mockMvc.perform(post("/v1/client-meetings/verification/search")
                            .param("page", "0")
                            .param("size", "100")
                            .param("sort", "id,desc")
                            .header("Authorization", "Bearer " + jwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andReturn();

            JsonNode getData = objectMapper.readTree(getRes.getResponse().getContentAsString()).path("data");
            JsonNode postData = objectMapper.readTree(postRes.getResponse().getContentAsString()).path("data");

            assertThat(postData.path("totalElements").asLong())
                    .as("totalElements parity for caller %s", caller.getEmployeeCode())
                    .isEqualTo(getData.path("totalElements").asLong())
                    .isGreaterThanOrEqualTo(2L);
            assertThat(postData.path("totalPages").asInt())
                    .isEqualTo(getData.path("totalPages").asInt());

            List<Long> getIds = extractIds(getData.path("content"));
            List<Long> postIds = extractIds(postData.path("content"));
            assertThat(postIds)
                    .as("Ordered verification IDs must match GET /verified for caller %s", caller.getEmployeeCode())
                    .containsExactlyElementsOf(getIds);
        }
    }

    @Test
    @DisplayName("2. Multiple attempts & isCurrent=true vs false: only current VERIFIED attempts appear; historical VERIFIED or current REJECTED/PENDING are excluded")
    void testMultipleAttemptsCurrentVsHistoricalHandling() throws Exception {
        // M1: Attempt #1 REJECTED (isCurrent=false), Attempt #2 VERIFIED (isCurrent=true) -> MUST appear ONCE (Attempt #2)
        Client c1 = createClient(rmUser, "H1");
        ClientMeeting m1 = createMeeting(c1, rmUser, "H1", true);
        createVerification(m1, 1, false, VerificationStatus.REJECTED, pcUser.getEmployeeCode());
        ClientMeetingVerification m1Current = createVerification(m1, 2, true, VerificationStatus.VERIFIED, pcUser.getEmployeeCode());

        // M2: Attempt #1 VERIFIED (isCurrent=false), Attempt #2 PENDING (isCurrent=true) -> MUST NOT appear in VERIFIED queries
        Client c2 = createClient(rmUser, "H2");
        ClientMeeting m2 = createMeeting(c2, rmUser, "H2", false);
        ClientMeetingVerification m2HistoricalVerified = createVerification(m2, 1, false, VerificationStatus.VERIFIED, pcUser.getEmployeeCode());
        createVerification(m2, 2, true, VerificationStatus.PENDING, null);

        // M3: Attempt #1 REJECTED (isCurrent=true) -> MUST NOT appear
        Client c3 = createClient(scUser, "H3");
        ClientMeeting m3 = createMeeting(c3, scUser, "H3", false);
        createVerification(m3, 1, true, VerificationStatus.REJECTED, pcUser.getEmployeeCode());

        String jwt = issueJwt(adminWithSmDesigUser.getEmployeeCode());

        // Compare GET /verified and POST /search (full VERIFIED list + keyword-scoped M1..M3 check)
        MvcResult getRes = mockMvc.perform(get("/v1/client-meetings/verification/verified")
                        .param("page", "0").param("size", "100").param("sort", "id,desc")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();

        MvcResult postRes = mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "0").param("size", "100").param("sort", "id,desc")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificationStatuses\":[\"VERIFIED\"]}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode getContent = objectMapper.readTree(getRes.getResponse().getContentAsString()).path("data").path("content");
        JsonNode postContent = objectMapper.readTree(postRes.getResponse().getContentAsString()).path("data").path("content");

        assertThat(extractIds(postContent)).containsExactlyElementsOf(extractIds(getContent));
        assertThat(extractIds(postContent)).contains(m1Current.getId());
        assertThat(extractIds(postContent)).doesNotContain(m2HistoricalVerified.getId());

        // Keyword-scoped check isolates M1, M2, M3 -> exactly 1 row (M1 attempt #2)
        String scopedBody = objectMapper.writeValueAsString(ClientMeetingVerificationSearchRequest.builder()
                .keyword(tag)
                .verificationStatuses(List.of(VerificationStatus.VERIFIED))
                .build());
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "0").param("size", "100").param("sort", "id,desc")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scopedBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].meetingCode").value(m1.getMeetingCode()))
                .andExpect(jsonPath("$.data.content[0].attemptNumber").value(2))
                .andExpect(jsonPath("$.data.content[0].isCurrent").value(true))
                .andExpect(jsonPath("$.data.content[0].verificationStatus").value("VERIFIED"));
    }

    @Test
    @DisplayName("3. RBAC preserved: pure SM remains blocked on both endpoints; RM/SC remain owner-scoped; elevated Admin/PC with SM designation see all verified rows")
    void testRbacEnforcementPreserved() throws Exception {
        Client cRm = createClient(rmUser, "R1");
        ClientMeeting mRm = createMeeting(cRm, rmUser, "R1", true);
        createVerification(mRm, 1, true, VerificationStatus.VERIFIED, pcUser.getEmployeeCode());

        Client cSc = createClient(scUser, "R2");
        ClientMeeting mSc = createMeeting(cSc, scUser, "R2", true);
        createVerification(mSc, 1, true, VerificationStatus.VERIFIED, pcUser.getEmployeeCode());

        String verifBody = "{\"verificationStatuses\":[\"VERIFIED\"]}";

        // Pure SM: GET /verified -> 403; POST /search -> 200 empty
        String smJwt = issueJwt(pureSmUser.getEmployeeCode());
        mockMvc.perform(get("/v1/client-meetings/verification/verified")
                        .header("Authorization", "Bearer " + smJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "0").param("size", "100").param("sort", "id,desc")
                        .header("Authorization", "Bearer " + smJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(0))
                .andExpect(jsonPath("$.data.totalElements").value(0));

        // RM: GET /verified -> 403; POST /search -> strictly owner-scoped
        String rmJwt = issueJwt(rmUser.getEmployeeCode());
        mockMvc.perform(get("/v1/client-meetings/verification/verified")
                        .header("Authorization", "Bearer " + rmJwt))
                .andExpect(status().isForbidden());
        MvcResult rmSearch = mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "0").param("size", "100").param("sort", "id,desc")
                        .header("Authorization", "Bearer " + rmJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn();
        List<String> rmCodes = extractMeetingCodes(objectMapper.readTree(rmSearch.getResponse().getContentAsString()).path("data").path("content"));
        assertThat(rmCodes).containsExactly(mRm.getMeetingCode());

        // SC: GET /verified -> 403; POST /search -> strictly owner-scoped
        String scJwt = issueJwt(scUser.getEmployeeCode());
        mockMvc.perform(get("/v1/client-meetings/verification/verified")
                        .header("Authorization", "Bearer " + scJwt))
                .andExpect(status().isForbidden());
        MvcResult scSearch = mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "0").param("size", "100").param("sort", "id,desc")
                        .header("Authorization", "Bearer " + scJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(verifBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andReturn();
        List<String> scCodes = extractMeetingCodes(objectMapper.readTree(scSearch.getResponse().getContentAsString()).path("data").path("content"));
        assertThat(scCodes).containsExactly(mSc.getMeetingCode());
    }

    @Test
    @DisplayName("4. Pagination & COUNT query consistency across size=2 pages between GET /verified and POST /search")
    void testPaginationAndCountConsistency() throws Exception {
        for (int i = 1; i <= 5; i++) {
            Client c = createClient(rmUser, "P" + i);
            ClientMeeting m = createMeeting(c, rmUser, "P" + i, true);
            createVerification(m, 1, true, VerificationStatus.VERIFIED, pcUser.getEmployeeCode());
        }

        String jwt = issueJwt(pcWithSmDesigUser.getEmployeeCode());
        String body = "{\"verificationStatuses\":[\"VERIFIED\"]}";

        MvcResult getP0 = mockMvc.perform(get("/v1/client-meetings/verification/verified")
                        .param("page", "0").param("size", "2").param("sort", "id,desc")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();

        Statistics stats = resetStats();
        MvcResult postP0 = mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "0").param("size", "2").param("sort", "id,desc")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(stats.getCollectionFetchCount()).isZero();

        MvcResult getP1 = mockMvc.perform(get("/v1/client-meetings/verification/verified")
                        .param("page", "1").param("size", "2").param("sort", "id,desc")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();

        MvcResult postP1 = mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "1").param("size", "2").param("sort", "id,desc")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode g0 = objectMapper.readTree(getP0.getResponse().getContentAsString()).path("data");
        JsonNode p0 = objectMapper.readTree(postP0.getResponse().getContentAsString()).path("data");
        JsonNode g1 = objectMapper.readTree(getP1.getResponse().getContentAsString()).path("data");
        JsonNode p1 = objectMapper.readTree(postP1.getResponse().getContentAsString()).path("data");

        assertThat(p0.path("totalElements").asLong()).isEqualTo(g0.path("totalElements").asLong()).isGreaterThanOrEqualTo(5L);
        assertThat(p0.path("totalPages").asInt()).isEqualTo(g0.path("totalPages").asInt());
        assertThat(p0.path("pageNumber").asInt()).isZero();
        assertThat(p0.path("pageSize").asInt()).isEqualTo(2);
        assertThat(p0.path("hasNext").asBoolean()).isTrue();
        assertThat(p0.path("hasPrevious").asBoolean()).isFalse();

        List<Long> ids0 = extractIds(p0.path("content"));
        List<Long> ids1 = extractIds(p1.path("content"));
        assertThat(ids0).containsExactlyElementsOf(extractIds(g0.path("content")));
        assertThat(ids1).containsExactlyElementsOf(extractIds(g1.path("content")));

        Set<Long> combined = new HashSet<>(ids0);
        combined.addAll(ids1);
        assertThat(combined).hasSize(4);
    }

    private List<Long> extractIds(JsonNode contentNode) {
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : contentNode) {
            ids.add(item.path("id").asLong());
        }
        return ids;
    }

    private List<String> extractMeetingCodes(JsonNode contentNode) {
        List<String> codes = new ArrayList<>();
        for (JsonNode item : contentNode) {
            codes.add(item.path("meetingCode").asText());
        }
        return codes;
    }
}
