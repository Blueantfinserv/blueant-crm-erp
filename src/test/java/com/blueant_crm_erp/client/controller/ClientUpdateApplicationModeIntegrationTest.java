package com.blueant_crm_erp.client.controller;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.dto.request.CrmOnboardingRequest;
import com.blueant_crm_erp.client.dto.request.UpdateClientRequest;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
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
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("PUT /v1/clients/{id} applicationMode 1000-Character Integration Tests")
class ClientUpdateApplicationModeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private Validator validator;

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
    private UserDetailsService customUserDetailsService;

    private User rmUser;
    private User crmUser;
    private UserDetails crmPrincipal;
    private Team defaultTeam;

    @BeforeEach
    void setUp() {
        Department salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES)
                .orElseGet(() -> departmentRepository.findAll().stream().findFirst().orElse(null));
        Department crmDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_CRM)
                .orElseGet(() -> departmentRepository.findAll().stream().findFirst().orElse(salesDept));
        defaultTeam = teamRepository.findAll().stream().findFirst().orElse(null);

        crmUser = createTestUser("CRM_UPD_AM", BootstrapConstants.ROLE_CRM_ONBOARDING, BootstrapConstants.DESIG_CRM_ONBOARDING, crmDept);
        rmUser = createTestUser("RM_UPD_AM", BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, BootstrapConstants.DESIG_RM, salesDept);
        crmPrincipal = customUserDetailsService.loadUserByUsername(crmUser.getEmployeeCode());
    }

    private User createTestUser(String prefix, String roleCode, String desigCode, Department dept) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Role role = roleRepository.findByCodeIgnoreCase(roleCode)
                .orElseGet(() -> roleRepository.save(Role.builder()
                        .code(roleCode).name(roleCode).status(Status.ACTIVE).systemRole(true).defaultRole(false).build()));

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

    private Client createTestClient(String initialApplicationMode) {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        return clientRepository.save(Client.builder()
                .clientCode("BA-CL-UPD-" + suffix)
                .clientStatus(ClientStatus.ACTIVE)
                .clientName("Dr. Update AppMode Client")
                .mobileNumber(randomMobile())
                .speciality("Cardiology")
                .location("Delhi")
                .clinicAddress("Apollo Hospital")
                .applicationMode(initialApplicationMode)
                .city("Delhi")
                .salesPerson(rmUser)
                .createdBySalesPerson(rmUser)
                .assignedBy(crmUser)
                .assignedAt(LocalDateTime.now())
                .assignmentDate(LocalDate.now())
                .clientSince(LocalDate.now())
                .build());
    }

    @Test
    @DisplayName("1. PUT /v1/clients/{id} accepts and persists applicationMode of exactly 1000 characters")
    void updateClient_applicationModeExactly1000Chars_AcceptedAndPersisted() throws Exception {
        Client client = createTestClient("ONLINE");
        String exact1000 = "M".repeat(1000);

        UpdateClientRequest request = UpdateClientRequest.builder()
                .applicationMode(exact1000)
                .build();

        mockMvc.perform(put("/v1/clients/" + client.getId())
                        .with(user(crmPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationMode").value(exact1000));

        Client reloaded = clientRepository.findById(client.getId()).orElseThrow();
        assertThat(reloaded.getApplicationMode()).hasSize(1000).isEqualTo(exact1000);
    }

    @Test
    @DisplayName("2. PUT /v1/clients/{id} rejects applicationMode of 1001 characters with HTTP 400 and leaves existing value unchanged")
    void updateClient_applicationMode1001Chars_RejectedWith400_AndExistingPreserved() throws Exception {
        String existingMode = "INITIAL_MODE_VALUE";
        Client client = createTestClient(existingMode);

        UpdateClientRequest request = UpdateClientRequest.builder()
                .applicationMode("N".repeat(1001))
                .city("Mumbai")
                .build();

        mockMvc.perform(put("/v1/clients/" + client.getId())
                        .with(user(crmPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation Failed"))
                .andExpect(jsonPath("$.errors.applicationMode").value("Application mode cannot exceed 1000 characters."));

        Client reloaded = clientRepository.findById(client.getId()).orElseThrow();
        assertThat(reloaded.getApplicationMode()).isEqualTo(existingMode);
        assertThat(reloaded.getCity()).isEqualTo("Delhi");
    }

    @Test
    @DisplayName("3. PUT /v1/clients/{id} preserves existing applicationMode on null and blank input")
    void updateClient_nullAndBlankApplicationMode_PreservesExistingValue() throws Exception {
        String existingMode = "PHYSICAL_AND_DIGITAL_VERIFIED";
        Client client = createTestClient(existingMode);

        // Null applicationMode while updating another field
        UpdateClientRequest nullReq = UpdateClientRequest.builder()
                .applicationMode(null)
                .city("Pune")
                .build();

        mockMvc.perform(put("/v1/clients/" + client.getId())
                        .with(user(crmPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(nullReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationMode").value(existingMode))
                .andExpect(jsonPath("$.city").value("Pune"));

        // Blank applicationMode -> sanitized to null -> MapStruct IGNORE preserves existing DB value
        UpdateClientRequest blankReq = UpdateClientRequest.builder()
                .applicationMode("   ")
                .occupation("Consultant Cardiologist")
                .build();

        mockMvc.perform(put("/v1/clients/" + client.getId())
                        .with(user(crmPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blankReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationMode").value(existingMode))
                .andExpect(jsonPath("$.occupation").value("Consultant Cardiologist"));

        Client reloaded = clientRepository.findById(client.getId()).orElseThrow();
        assertThat(reloaded.getApplicationMode()).isEqualTo(existingMode);
        assertThat(reloaded.getCity()).isEqualTo("Pune");
        assertThat(reloaded.getOccupation()).isEqualTo("Consultant Cardiologist");
    }

    @Test
    @DisplayName("4. Other client fields continue updating alongside long applicationMode, and unrelated limits remain unchanged")
    void updateClient_otherFieldsUpdateNormally_AndUnrelatedLimitsUnchanged() throws Exception {
        Client client = createTestClient(null);
        String validMode120 = "Mode-" + "X".repeat(115);

        UpdateClientRequest request = UpdateClientRequest.builder()
                .applicationMode(validMode120)
                .city("Bengaluru")
                .state("Karnataka")
                .pinCode("560001")
                .occupation("Senior Physician")
                .build();

        mockMvc.perform(put("/v1/clients/" + client.getId())
                        .with(user(crmPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationMode").value(validMode120))
                .andExpect(jsonPath("$.city").value("Bengaluru"))
                .andExpect(jsonPath("$.state").value("Karnataka"))
                .andExpect(jsonPath("$.pinCode").value("560001"))
                .andExpect(jsonPath("$.occupation").value("Senior Physician"));

        Client reloaded = clientRepository.findById(client.getId()).orElseThrow();
        assertThat(reloaded.getApplicationMode()).isEqualTo(validMode120);
        assertThat(reloaded.getCity()).isEqualTo("Bengaluru");

        // Verify CrmOnboardingRequest.applicationMode still capped at 50 characters
        Set<ConstraintViolation<CrmOnboardingRequest>> onboardingViolations = validator.validate(
                CrmOnboardingRequest.builder().applicationMode("Z".repeat(51)).build());
        assertThat(onboardingViolations)
                .extracting(v -> v.getPropertyPath().toString() + ":" + v.getMessage())
                .contains("applicationMode:Application mode cannot exceed 50 characters.");

        // Verify UpdateClientRequest.remarks still capped at 1000 characters
        Set<ConstraintViolation<UpdateClientRequest>> remarksViolations = validator.validate(
                UpdateClientRequest.builder().remarks("R".repeat(1001)).build());
        assertThat(remarksViolations)
                .extracting(v -> v.getPropertyPath().toString() + ":" + v.getMessage())
                .contains("remarks:Remarks must not exceed 1000 characters");
    }
}
