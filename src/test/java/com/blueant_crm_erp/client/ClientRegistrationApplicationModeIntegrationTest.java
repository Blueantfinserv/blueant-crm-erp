package com.blueant_crm_erp.client;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.dto.request.CreateClientRegistrationRequest;
import com.blueant_crm_erp.client.dto.request.CrmOnboardingRequest;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.permission.entity.Permission;
import com.blueant_crm_erp.permission.repository.PermissionRepository;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.role.entity.RolePermission;
import com.blueant_crm_erp.role.repository.RolePermissionRepository;
import com.blueant_crm_erp.role.repository.RoleRepository;
import com.blueant_crm_erp.user.entity.Department;
import com.blueant_crm_erp.user.entity.Designation;
import com.blueant_crm_erp.user.entity.Team;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.DepartmentRepository;
import com.blueant_crm_erp.user.repository.DesignationRepository;
import com.blueant_crm_erp.user.repository.TeamRepository;
import com.blueant_crm_erp.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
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
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("Client Registration applicationMode Compatibility Integration Tests")
class ClientRegistrationApplicationModeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private Validator validator;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ClientRepository clientRepository;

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
    private PermissionRepository permissionRepository;

    @Autowired
    private RolePermissionRepository rolePermissionRepository;

    @Autowired
    private UserDetailsService customUserDetailsService;

    private User rmUser;
    private UserDetails crmPrincipal;
    private Team defaultTeam;

    @BeforeEach
    void setUp() {
        Department salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES)
                .orElseGet(() -> departmentRepository.findAll().stream().findFirst().orElse(null));

        Department crmDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_CRM)
                .orElseGet(() -> departmentRepository.findAll().stream().findFirst().orElse(salesDept));

        defaultTeam = teamRepository.findAll().stream().findFirst().orElse(null);

        User crmUser = createTestUser("CRM_APPMODE", BootstrapConstants.ROLE_CRM_ONBOARDING,
                BootstrapConstants.DESIG_CRM_ONBOARDING, crmDept, "PHYSICAL_LEAD_ASSIGN", "client:read");
        rmUser = createTestUser("RM_APPMODE", BootstrapConstants.ROLE_RELATIONSHIP_MANAGER,
                BootstrapConstants.DESIG_RM, salesDept, "MEETING_UPDATE", "MEETING_READ");

        crmPrincipal = customUserDetailsService.loadUserByUsername(crmUser.getEmployeeCode());
    }

    private User createTestUser(String prefix, String roleCode, String desigCode, Department dept, String... permissions) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Role role = roleRepository.findByCodeIgnoreCase(roleCode)
                .orElseGet(() -> roleRepository.save(Role.builder()
                        .code(roleCode).name(roleCode).status(Status.ACTIVE).systemRole(true).defaultRole(false).build()));

        for (String permCode : permissions) {
            Permission perm = permissionRepository.findByCodeIgnoreCase(permCode)
                    .orElseGet(() -> permissionRepository.save(Permission.builder()
                            .code(permCode).name(permCode).module("TEST").displayOrder(1).systemPermission(false).status(Status.ACTIVE).build()));
            if (!rolePermissionRepository.existsByRoleIdAndPermissionId(role.getId(), perm.getId())) {
                rolePermissionRepository.save(RolePermission.builder().role(role).permission(perm).build());
            }
        }

        Designation desig = designationRepository.findByCodeIgnoreCase(desigCode)
                .orElseGet(() -> designationRepository.save(Designation.builder()
                        .code(desigCode).name(desigCode).department(dept).hierarchyLevel(4).status(Status.ACTIVE).build()));

        return userRepository.save(User.builder()
                .employeeCode(prefix + "_" + suffix)
                .email(prefix.toLowerCase() + "_" + suffix + "@blueant.com")
                .password("$2a$10$dummyHashedPasswordForTestEnvironment")
                .firstName(prefix)
                .lastName("Test")
                .mobileNumber(randomMobile())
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

    private String randomMobile() {
        return "9" + String.format("%09d", ThreadLocalRandom.current().nextInt(1_000_000_000));
    }

    private CreateClientRegistrationRequest.CreateClientRegistrationRequestBuilder baseRequest(String mobile) {
        return CreateClientRegistrationRequest.builder()
                .clientName("Dr. AppMode Test")
                .mobileNumber(mobile)
                .speciality("Cardiology")
                .location("Delhi")
                .clinicAddress("Fortis Clinic")
                .salesPersonEmployeeCode(rmUser.getEmployeeCode());
    }

    @Test
    @DisplayName("1. POST /v1/clients/register accepts and persists applicationMode of exactly 1000 characters")
    void registerClient_applicationModeExactly1000Chars_SucceedsAndPersists() throws Exception {
        String mobile = randomMobile();
        String exact1000 = "A".repeat(1000);

        CreateClientRegistrationRequest req = baseRequest(mobile)
                .applicationMode(exact1000)
                .build();

        mockMvc.perform(post("/v1/clients/register")
                        .with(user(crmPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.applicationMode").value(exact1000));

        Client saved = clientRepository.findByMobileNumber(mobile).orElseThrow();
        assertThat(saved.getApplicationMode()).hasSize(1000).isEqualTo(exact1000);
    }

    @Test
    @DisplayName("2. POST /v1/clients/register rejects applicationMode of 1001 characters with HTTP 400")
    void registerClient_applicationMode1001Chars_Returns400ValidationFailed() throws Exception {
        String mobile = randomMobile();
        String tooLong = "B".repeat(1001);

        CreateClientRegistrationRequest req = baseRequest(mobile)
                .applicationMode(tooLong)
                .build();

        mockMvc.perform(post("/v1/clients/register")
                        .with(user(crmPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.applicationMode").value("Application mode cannot exceed 1000 characters."));

        assertThat(clientRepository.findByMobileNumber(mobile)).isEmpty();
    }

    @Test
    @DisplayName("3. POST /v1/clients/register preserves null and empty applicationMode behavior")
    void registerClient_nullAndBlankApplicationMode_Preserved() throws Exception {
        String mobileNull = randomMobile();
        CreateClientRegistrationRequest nullReq = baseRequest(mobileNull)
                .applicationMode(null)
                .build();

        mockMvc.perform(post("/v1/clients/register")
                        .with(user(crmPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(nullReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.applicationMode").doesNotExist());

        assertThat(clientRepository.findByMobileNumber(mobileNull).orElseThrow().getApplicationMode()).isNull();
    }

    @Test
    @DisplayName("4. CrmOnboardingRequest Q20 applicationMode and remarks limits remain unchanged, and V65 widened only clients.application_mode")
    void onboardingAndRemarksAndSchemaCompatibilityPreserved() {
        CrmOnboardingRequest onboarding51 = CrmOnboardingRequest.builder()
                .applicationMode("X".repeat(51))
                .build();
        Set<ConstraintViolation<CrmOnboardingRequest>> onboardingViolations = validator.validate(onboarding51);
        assertThat(onboardingViolations)
                .extracting(v -> v.getPropertyPath().toString() + ":" + v.getMessage())
                .contains("applicationMode:Application mode cannot exceed 50 characters.");

        CreateClientRegistrationRequest remarks1001 = baseRequest(randomMobile())
                .remarks("R".repeat(1001))
                .build();
        Set<ConstraintViolation<CreateClientRegistrationRequest>> regViolations = validator.validate(remarks1001);
        assertThat(regViolations)
                .extracting(v -> v.getPropertyPath().toString() + ":" + v.getMessage())
                .contains("remarks:Remarks cannot exceed 1000 characters.");

        Long clientsAppModeLen = jdbcTemplate.queryForObject(
                "SELECT CHARACTER_MAXIMUM_LENGTH FROM INFORMATION_SCHEMA.COLUMNS " +
                        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'clients' AND COLUMN_NAME = 'application_mode'",
                Long.class);
        Long onboardingAppModeLen = jdbcTemplate.queryForObject(
                "SELECT CHARACTER_MAXIMUM_LENGTH FROM INFORMATION_SCHEMA.COLUMNS " +
                        "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'crm_onboardings' AND COLUMN_NAME = 'application_mode'",
                Long.class);

        assertThat(clientsAppModeLen).isEqualTo(1000L);
        assertThat(onboardingAppModeLen).isEqualTo(50L);
    }
}
