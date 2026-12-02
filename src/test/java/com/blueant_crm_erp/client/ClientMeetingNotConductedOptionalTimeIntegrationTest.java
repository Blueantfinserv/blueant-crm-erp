package com.blueant_crm_erp.client;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.dto.request.ClientMeetingUpdateRequest;
import com.blueant_crm_erp.client.dto.request.ClientMeetingVerificationRequest;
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
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public class ClientMeetingNotConductedOptionalTimeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private RolePermissionRepository rolePermissionRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private DesignationRepository designationRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private PermissionRepository permissionRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private ClientMeetingRepository clientMeetingRepository;

    @Autowired
    private ClientMeetingVerificationRepository clientMeetingVerificationRepository;

    @Autowired
    private UserDetailsService customUserDetailsService;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User rmUser;
    private User scUser;
    private User pcUser;
    private Team defaultTeam;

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
        Department salesDept = departmentRepository.findByCodeIgnoreCaseAndDeletedFalse(BootstrapConstants.DEPT_SALES)
                .orElseGet(() -> departmentRepository.save(Department.builder().name("Sales").code(BootstrapConstants.DEPT_SALES).status(Status.ACTIVE).build()));

        Department crmDept = departmentRepository.findByCodeIgnoreCaseAndDeletedFalse(BootstrapConstants.DEPT_CRM)
                .orElseGet(() -> departmentRepository.save(Department.builder().name("CRM").code(BootstrapConstants.DEPT_CRM).status(Status.ACTIVE).build()));

        defaultTeam = teamRepository.findAll().stream().findFirst()
                .orElseGet(() -> teamRepository.save(Team.builder()
                        .teamCode("TEAM_OPT_TIME")
                        .teamName("Optional Time Test Team")
                        .department(salesDept)
                        .status(Status.ACTIVE)
                        .build()));

        rmUser = createTestUser("RM_OPTT", BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, BootstrapConstants.DESIG_RM, salesDept, 4, "MEETING_UPDATE", "MEETING_READ");
        scUser = createTestUser("SC_OPTT", BootstrapConstants.ROLE_SALES_COORDINATOR, BootstrapConstants.DESIG_SC, salesDept, 4, "MEETING_UPDATE", "MEETING_READ");
        pcUser = createTestUser("PC_OPTT", BootstrapConstants.ROLE_PC_COORDINATOR, BootstrapConstants.DESIG_PC, crmDept, 3, "MEETING_VERIFY", "MEETING_READ");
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
                .lastName("Test")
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

    private Client createTestClient(User salesPerson) {
        String clientCode = "BA-CL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        return clientRepository.save(Client.builder()
                .clientCode(clientCode)
                .clientName("Test Client " + clientCode)
                .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                .location("Delhi")
                .clinicAddress("Test Clinic")
                .clientStatus(ClientStatus.ACTIVE)
                .salesPerson(salesPerson)
                .build());
    }

    @Test
    @DisplayName("RM NOT_CONDUCTED update & PC verification succeed without Meeting Time and do not fabricate time")
    void testRmNotConductedUpdateAndPcVerifyWithoutMeetingTime() throws Exception {
        Client client = createTestClient(rmUser);
        UserDetails rmPrincipal = customUserDetailsService.loadUserByUsername(rmUser.getEmployeeCode());
        UserDetails pcPrincipal = customUserDetailsService.loadUserByUsername(pcUser.getEmployeeCode());

        ClientMeetingUpdateRequest updateReq = ClientMeetingUpdateRequest.builder()
                .meetingConducted(MeetingConductStatus.NOT_CONDUCTED)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(LocalDate.now())
                .meetingTime(null)
                .remarks("RM visited clinic, doctor unavailable")
                .nextPlanDate(LocalDate.now().plusDays(7))
                .latitude(new BigDecimal("28.6139"))
                .longitude(new BigDecimal("77.2090"))
                .accuracy(10.0)
                .build();

        String updateBody = mockMvc.perform(post("/v1/clients/" + client.getClientCode() + "/meetings/update")
                        .with(user(rmPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.meetingStatus").value("NOT_CONDUCTED"))
                .andExpect(jsonPath("$.data.meetingTime").doesNotExist())
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andReturn().getResponse().getContentAsString();

        String meetingCode = objectMapper.readTree(updateBody).path("data").path("meetingCode").asText();
        ClientMeeting savedMeeting = clientMeetingRepository.findByMeetingCode(meetingCode).orElseThrow();
        assertThat(savedMeeting.getMeetingTime()).isNull();

        ClientMeetingVerificationRequest verifyReq = ClientMeetingVerificationRequest.builder()
                .meetingDate(LocalDate.now())
                .meetingTime(null)
                .remarks("PC verified RM not-conducted visit without meeting time")
                .build();

        mockMvc.perform(post("/v1/client-meetings/verification/" + meetingCode + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.meetingTime").doesNotExist());

        ClientMeeting verifiedMeeting = clientMeetingRepository.findByMeetingCode(meetingCode).orElseThrow();
        assertThat(verifiedMeeting.getVerifiedByPc()).isTrue();
        assertThat(verifiedMeeting.getMeetingStatus()).isEqualTo(MeetingStatus.NOT_CONDUCTED);
        assertThat(verifiedMeeting.getMeetingTime()).isNull();

        ClientMeetingVerification currentVerif = clientMeetingVerificationRepository
                .findByClientMeetingIdAndIsCurrentTrue(verifiedMeeting.getId())
                .orElseThrow();
        assertThat(currentVerif.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(currentVerif.getMeetingTime()).isNull();
    }

    @Test
    @DisplayName("SC NOT_CONDUCTED update & PC verification succeed without Meeting Time")
    void testScNotConductedUpdateAndPcVerifyWithoutMeetingTime() throws Exception {
        Client client = createTestClient(scUser);
        UserDetails scPrincipal = customUserDetailsService.loadUserByUsername(scUser.getEmployeeCode());
        UserDetails pcPrincipal = customUserDetailsService.loadUserByUsername(pcUser.getEmployeeCode());

        ClientMeetingUpdateRequest updateReq = ClientMeetingUpdateRequest.builder()
                .meetingConducted(MeetingConductStatus.NOT_CONDUCTED)
                .meetingDate(LocalDate.now())
                .meetingTime(null)
                .remarks("SC called client, rescheduled by client")
                .nextPlanDate(LocalDate.now().plusDays(10))
                .build();

        String updateBody = mockMvc.perform(post("/v1/clients/" + client.getClientCode() + "/meetings/update")
                        .with(user(scPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.meetingStatus").value("NOT_CONDUCTED"))
                .andExpect(jsonPath("$.data.meetingTime").doesNotExist())
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andReturn().getResponse().getContentAsString();

        String meetingCode = objectMapper.readTree(updateBody).path("data").path("meetingCode").asText();
        ClientMeeting savedMeeting = clientMeetingRepository.findByMeetingCode(meetingCode).orElseThrow();
        assertThat(savedMeeting.getMeetingTime()).isNull();

        ClientMeetingVerificationRequest verifyReq = ClientMeetingVerificationRequest.builder()
                .meetingDate(LocalDate.now())
                .meetingTime(null)
                .remarks("PC verified SC not-conducted visit without meeting time")
                .build();

        mockMvc.perform(post("/v1/client-meetings/verification/" + meetingCode + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.meetingTime").doesNotExist());
    }

    @Test
    @DisplayName("NOT_CONDUCTED without Meeting Date is still rejected (400 Bad Request)")
    void testNotConductedWithoutMeetingDateRejected() throws Exception {
        Client client = createTestClient(scUser);
        UserDetails scPrincipal = customUserDetailsService.loadUserByUsername(scUser.getEmployeeCode());

        ClientMeetingUpdateRequest missingDateReq = ClientMeetingUpdateRequest.builder()
                .meetingConducted(MeetingConductStatus.NOT_CONDUCTED)
                .meetingDate(null)
                .meetingTime(null)
                .remarks("Attempt without date")
                .nextPlanDate(LocalDate.now().plusDays(5))
                .build();

        mockMvc.perform(post("/v1/clients/" + client.getClientCode() + "/meetings/update")
                        .with(user(scPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingDateReq)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("COMPLETED meeting PC verification still requires Meeting Time; with Meeting Time succeeds")
    void testCompletedVerificationStillRequiresMeetingTime() throws Exception {
        Client client = createTestClient(rmUser);
        UserDetails rmPrincipal = customUserDetailsService.loadUserByUsername(rmUser.getEmployeeCode());
        UserDetails pcPrincipal = customUserDetailsService.loadUserByUsername(pcUser.getEmployeeCode());

        ClientMeetingUpdateRequest conductedReq = ClientMeetingUpdateRequest.builder()
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(LocalDate.now())
                .meetingTime(null)
                .aloneWith("SELF")
                .businessGenerated("NO")
                .remarks("Conducted meeting")
                .nextPlanDate(LocalDate.now().plusDays(14))
                .latitude(new BigDecimal("28.6139"))
                .longitude(new BigDecimal("77.2090"))
                .accuracy(10.0)
                .build();

        String body = mockMvc.perform(post("/v1/clients/" + client.getClientCode() + "/meetings/update")
                        .with(user(rmPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(conductedReq)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String meetingCode = objectMapper.readTree(body).path("data").path("meetingCode").asText();

        ClientMeetingVerificationRequest missingTimeVerify = ClientMeetingVerificationRequest.builder()
                .newMeetingDate(LocalDate.now())
                .meetingTime(null)
                .blueantAppUsed("YES")
                .aloneWith("SELF")
                .remarks("Should fail without time for conducted meeting")
                .build();

        mockMvc.perform(post("/v1/client-meetings/verification/" + meetingCode + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(missingTimeVerify)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Meeting time is required for verification."));

        ClientMeetingVerificationRequest validVerify = ClientMeetingVerificationRequest.builder()
                .newMeetingDate(LocalDate.now())
                .meetingTime(LocalTime.of(14, 30))
                .blueantAppUsed("YES")
                .aloneWith("SELF")
                .remarks("Verified with meeting time")
                .build();

        mockMvc.perform(post("/v1/client-meetings/verification/" + meetingCode + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validVerify)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"));
    }
}
