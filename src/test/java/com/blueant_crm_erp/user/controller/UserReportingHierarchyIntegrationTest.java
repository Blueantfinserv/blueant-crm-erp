package com.blueant_crm_erp.user.controller;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.role.repository.RoleRepository;
import com.blueant_crm_erp.user.dto.request.CreateUserRequest;
import com.blueant_crm_erp.user.dto.request.UpdateUserRequest;
import com.blueant_crm_erp.user.entity.Department;
import com.blueant_crm_erp.user.entity.Designation;
import com.blueant_crm_erp.user.entity.Team;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.DepartmentRepository;
import com.blueant_crm_erp.user.repository.DesignationRepository;
import com.blueant_crm_erp.user.repository.TeamRepository;
import com.blueant_crm_erp.user.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("User Reporting Hierarchy Write-Side Validation Integration Tests (createUser & updateUser)")
class UserReportingHierarchyIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RoleRepository roleRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DesignationRepository designationRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @PersistenceContext private EntityManager entityManager;

    private Department salesDept;
    private Team sharedTeam;
    private Designation desigLevel1;
    private Designation desigLevel3;
    private Designation desigLevel4;

    private Role smRole;
    private Role smTlRole;
    private Role smHeadRole;
    private Role rmRole;
    private Role scRole;
    private Role pcRole;
    private Role crmRole;
    private Role adminRole;
    private Role bhRole;

    private long seq = 0L;

    @BeforeEach
    void setUp() {
        salesDept = departmentRepository.findAll().stream()
                .filter(d -> Status.ACTIVE.equals(d.getStatus()) && !d.isDeleted())
                .findFirst()
                .orElseGet(() -> departmentRepository.save(Department.builder()
                        .code("SALES_" + UUID.randomUUID().toString().substring(0, 6))
                        .name("Sales Dept Test")
                        .status(Status.ACTIVE)
                        .deleted(false)
                        .build()));

        sharedTeam = teamRepository.findAll().stream()
                .filter(t -> Status.ACTIVE.equals(t.getStatus()) && !t.isDeleted())
                .findFirst()
                .orElseGet(() -> teamRepository.save(Team.builder()
                        .teamCode("TEAM_" + UUID.randomUUID().toString().substring(0, 6))
                        .teamName("Shared Sales Team Test")
                        .department(salesDept)
                        .status(Status.ACTIVE)
                        .deleted(false)
                        .build()));

        desigLevel1 = findOrCreateDesignation("H1_" + UUID.randomUUID().toString().substring(0, 4), "Level 1", 1);
        desigLevel3 = findOrCreateDesignation("H3_" + UUID.randomUUID().toString().substring(0, 4), "Level 3", 3);
        desigLevel4 = findOrCreateDesignation("H4_" + UUID.randomUUID().toString().substring(0, 4), "Level 4", 4);

        smRole = findOrCreateRole(BootstrapConstants.ROLE_SALES_MANAGER, "Sales Manager");
        smTlRole = findOrCreateRole(BootstrapConstants.ROLE_SM_TL, "Sales Manager Team Leader");
        smHeadRole = findOrCreateRole(BootstrapConstants.ROLE_SM_HEAD, "Sales Manager Head");
        rmRole = findOrCreateRole(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, "Relationship Manager");
        scRole = findOrCreateRole(BootstrapConstants.ROLE_SALES_COORDINATOR, "Sales Coordinator");
        pcRole = findOrCreateRole(BootstrapConstants.ROLE_PC_COORDINATOR, "PC Coordinator");
        crmRole = findOrCreateRole(BootstrapConstants.ROLE_CRM_ONBOARDING, "CRM Onboarding");
        adminRole = findOrCreateRole(BootstrapConstants.ROLE_ADMIN, "Admin");
        bhRole = findOrCreateRole(BootstrapConstants.ROLE_BUSINESS_HEAD, "Business Head");

        entityManager.flush();
    }

    @Test
    @WithMockUser(username = "SUPERADMIN_TEST", roles = {"SUPER_ADMIN"})
    @DisplayName("Valid hierarchy assignments succeed on both createUser and updateUser")
    void createAndUpdate_validHierarchyAssignments_succeed() throws Exception {
        User bh = saveUser("BH", bhRole, desigLevel1, null, Status.ACTIVE, true, false, false);
        User smHead = saveUser("SMH", smHeadRole, desigLevel1, bh, Status.ACTIVE, true, false, false);
        User smTl = saveUser("TL", smTlRole, desigLevel3, smHead, Status.ACTIVE, true, false, false);
        User rmManager = saveUser("RM_MGR", rmRole, desigLevel3, bh, Status.ACTIVE, true, false, false);
        flushAndClear();

        // 1. createUser: SALES_MANAGER -> SM_TL succeeds (HTTP 201)
        CreateUserRequest createSmReq = baseCreateRequest("CSM", smRole, desigLevel4, smTl.getId());
        MvcResult smCreated = mockMvc.perform(post("/v1/users/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createSmReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.reportingManagerId").value(smTl.getId()))
                .andReturn();
        long createdSmId = objectMapper.readTree(smCreated.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 2. createUser: SM_TL -> SM_HEAD succeeds (HTTP 201)
        CreateUserRequest createTlReq = baseCreateRequest("CTL", smTlRole, desigLevel3, smHead.getId());
        MvcResult tlCreated = mockMvc.perform(post("/v1/users/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createTlReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.reportingManagerId").value(smHead.getId()))
                .andReturn();
        long createdTlId = objectMapper.readTree(tlCreated.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // 3. updateUser: reassign SALES_MANAGER to the newly created SM_TL (HTTP 200)
        UpdateUserRequest updateSmReq = baseUpdateRequest(
                createSmReq.getEmail(), createSmReq.getMobileNumber(), smRole, desigLevel4, createdTlId);
        mockMvc.perform(put("/v1/users/{userId}", createdSmId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateSmReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.reportingManagerId").value(createdTlId));

        // 4. Legitimate non-Sales reporting relationships remain unaffected (SC -> RM via createUser & updateUser)
        CreateUserRequest createScReq = baseCreateRequest("CSC", scRole, desigLevel4, rmManager.getId());
        MvcResult scCreated = mockMvc.perform(post("/v1/users/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createScReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.reportingManagerId").value(rmManager.getId()))
                .andReturn();
        long createdScId = objectMapper.readTree(scCreated.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        UpdateUserRequest updateScReq = baseUpdateRequest(
                createScReq.getEmail(), createScReq.getMobileNumber(), scRole, desigLevel4, bh.getId());
        mockMvc.perform(put("/v1/users/{userId}", createdScId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateScReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportingManagerId").value(bh.getId()));

        User persistedSm = userRepository.findById(createdSmId).orElseThrow();
        assertThat(persistedSm.getReportingManager()).isNotNull();
        assertThat(persistedSm.getReportingManager().getId()).isEqualTo(createdTlId);
    }

    @Test
    @WithMockUser(username = "SUPERADMIN_TEST", roles = {"SUPER_ADMIN"})
    @DisplayName("Non-SALES_MANAGER roles are rejected under SM_TL on both createUser and updateUser")
    void createAndUpdate_nonSalesManagerUnderSmTl_rejected400() throws Exception {
        User smHead = saveUser("SMH_REJ", smHeadRole, desigLevel1, null, Status.ACTIVE, true, false, false);
        User smTl = saveUser("TL_REJ", smTlRole, desigLevel3, smHead, Status.ACTIVE, true, false, false);
        User bh = saveUser("BH_REJ", bhRole, desigLevel1, null, Status.ACTIVE, true, false, false);
        flushAndClear();

        List<Role> disallowedSubordinates = List.of(rmRole, scRole, pcRole, crmRole, adminRole, smTlRole);

        for (Role disallowedRole : disallowedSubordinates) {
            // createUser -> SM_TL must return 400 BAD_REQUEST
            CreateUserRequest createReq = baseCreateRequest("DIS_" + disallowedRole.getCode(),
                    disallowedRole, desigLevel4, smTl.getId());
            mockMvc.perform(post("/v1/users/create")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(createReq)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"));

            // Create cleanly under a legitimate non-Sales manager (or null manager for SM_TL),
            // then attempt updateUser -> SM_TL and verify HTTP 400 rejection
            User existingUser = saveUser("UPD_" + disallowedRole.getCode(), disallowedRole, desigLevel4,
                    disallowedRole.getCode().equals(BootstrapConstants.ROLE_SM_TL) ? smHead : bh,
                    Status.ACTIVE, true, false, false);
            flushAndClear();

            UpdateUserRequest updateToTl = baseUpdateRequest(
                    existingUser.getEmail(), existingUser.getMobileNumber(), disallowedRole, desigLevel4, smTl.getId());
            mockMvc.perform(put("/v1/users/{userId}", existingUser.getId())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(updateToTl)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"));
        }

        // Non-SM_TL (e.g. SALES_MANAGER or RM) reporting directly to SM_HEAD must also fail 400
        CreateUserRequest smUnderHeadReq = baseCreateRequest("SM_HEAD_DIR", smRole, desigLevel4, smHead.getId());
        mockMvc.perform(post("/v1/users/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(smUnderHeadReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"));

        CreateUserRequest rmUnderHeadReq = baseCreateRequest("RM_HEAD_DIR", rmRole, desigLevel4, smHead.getId());
        mockMvc.perform(post("/v1/users/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rmUnderHeadReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"));

        // Changing role of an existing SALES_MANAGER -> RELATIONSHIP_MANAGER while keeping SM_TL manager must fail 400
        User existingSm = saveUser("SM_ROLE_CHG", smRole, desigLevel4, smTl, Status.ACTIVE, true, false, false);
        flushAndClear();
        UpdateUserRequest changeRoleKeepTl = baseUpdateRequest(
                existingSm.getEmail(), existingSm.getMobileNumber(), rmRole, desigLevel4, null);
        mockMvc.perform(put("/v1/users/{userId}", existingSm.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(changeRoleKeepTl)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"));
    }

    @Test
    @WithMockUser(username = "SUPERADMIN_TEST", roles = {"SUPER_ADMIN"})
    @DisplayName("Inactive, disabled, locked, deleted manager or inactive/deleted manager role are rejected")
    void createAndUpdate_ineligibleSalesHierarchyManagers_rejected400() throws Exception {
        User validTl = saveUser("TL_VAL", smTlRole, desigLevel3, null, Status.ACTIVE, true, false, false);
        User inactiveTl = saveUser("TL_INACT", smTlRole, desigLevel3, null, Status.INACTIVE, true, false, false);
        User disabledTl = saveUser("TL_DIS", smTlRole, desigLevel3, null, Status.ACTIVE, false, false, false);
        User lockedTl = saveUser("TL_LOCK", smTlRole, desigLevel3, null, Status.ACTIVE, true, true, false);
        User deletedTl = saveUser("TL_DEL", smTlRole, desigLevel3, null, Status.ACTIVE, true, false, true);

        Role inactiveRole = roleRepository.save(Role.builder()
                .code("SM_TL_INACT_" + UUID.randomUUID().toString().substring(0, 4))
                .name("Inactive SM_TL Test Role")
                .status(Status.INACTIVE)
                .deleted(false)
                .build());
        User tlWithInactiveRole = saveUser("TL_R_INACT", inactiveRole, desigLevel3, null, Status.ACTIVE, true, false, false);

        User existingSm = saveUser("SM_TARGET", smRole, desigLevel4, validTl, Status.ACTIVE, true, false, false);
        flushAndClear();

        for (User badManager : List.of(inactiveTl, disabledTl, lockedTl, tlWithInactiveRole)) {
            CreateUserRequest createReq = baseCreateRequest("SM_BADMGR", smRole, desigLevel4, badManager.getId());
            mockMvc.perform(post("/v1/users/create")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(createReq)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"));

            UpdateUserRequest updateReq = baseUpdateRequest(
                    existingSm.getEmail(), existingSm.getMobileNumber(), smRole, desigLevel4, badManager.getId());
            mockMvc.perform(put("/v1/users/{userId}", existingSm.getId())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(updateReq)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("BAD_REQUEST"));
        }

        // Soft-deleted manager fails validateReportingManager with 404 NOT_FOUND
        CreateUserRequest deletedMgrReq = baseCreateRequest("SM_DELMGR", smRole, desigLevel4, deletedTl.getId());
        mockMvc.perform(post("/v1/users/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deletedMgrReq)))
                .andExpect(status().isNotFound());

        // Inactive/deleted SM_TL role on existing validTl also fails 400 when assigning new SM
        Role managedSmTlRole = roleRepository.findById(smTlRole.getId()).orElseThrow();
        managedSmTlRole.setStatus(Status.INACTIVE);
        roleRepository.saveAndFlush(managedSmTlRole);
        entityManager.clear();

        CreateUserRequest inactiveRoleReq = baseCreateRequest("SM_INR", smRole, desigLevel4, validTl.getId());
        mockMvc.perform(post("/v1/users/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(inactiveRoleReq)))
                .andExpect(status().isBadRequest());

        managedSmTlRole = roleRepository.findById(smTlRole.getId()).orElseThrow();
        managedSmTlRole.setStatus(Status.ACTIVE);
        managedSmTlRole.setDeleted(true);
        roleRepository.saveAndFlush(managedSmTlRole);
        entityManager.clear();

        CreateUserRequest deletedRoleReq = baseCreateRequest("SM_DELR", smRole, desigLevel4, validTl.getId());
        mockMvc.perform(post("/v1/users/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deletedRoleReq)))
                .andExpect(status().isBadRequest());

        managedSmTlRole = roleRepository.findById(smTlRole.getId()).orElseThrow();
        managedSmTlRole.setDeleted(false);
        roleRepository.saveAndFlush(managedSmTlRole);
    }

    private CreateUserRequest baseCreateRequest(String prefix, Role role, Designation desig, Long managerId) {
        seq++;
        String uniq = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String empCode = (prefix + "_" + seq + "_" + uniq);
        if (empCode.length() > 20) {
            empCode = empCode.substring(0, 20);
        }
        return CreateUserRequest.builder()
                .employeeCode(empCode)
                .firstName("Test" + seq)
                .lastName("User")
                .email(empCode.toLowerCase() + "@blueantcrm.test")
                .mobileNumber("9" + String.format("%09d", (100000000L + seq * 17L) % 1000000000L))
                .password("StrongPass@123")
                .departmentId(salesDept.getId())
                .designationId(desig.getId())
                .teamId(sharedTeam.getId())
                .roleId(role.getId())
                .reportingManagerId(managerId)
                .gender(Gender.MALE)
                .status(Status.ACTIVE)
                .build();
    }

    private UpdateUserRequest baseUpdateRequest(
            String email,
            String mobile,
            Role role,
            Designation desig,
            Long managerId) {
        return UpdateUserRequest.builder()
                .firstName("Updated")
                .lastName("Employee")
                .email(email)
                .mobileNumber(mobile)
                .departmentId(salesDept.getId())
                .designationId(desig.getId())
                .teamId(sharedTeam.getId())
                .roleId(role.getId())
                .reportingManagerId(managerId)
                .status(Status.ACTIVE)
                .build();
    }

    private Role findOrCreateRole(String code, String name) {
        return roleRepository.findByCodeIgnoreCase(code)
                .orElseGet(() -> roleRepository.save(Role.builder()
                        .code(code)
                        .name(name)
                        .status(Status.ACTIVE)
                        .systemRole(true)
                        .defaultRole(false)
                        .deleted(false)
                        .build()));
    }

    private Designation findOrCreateDesignation(String code, String name, int level) {
        return designationRepository.findByCodeIgnoreCaseAndDeletedFalse(code)
                .orElseGet(() -> designationRepository.save(Designation.builder()
                        .code(code)
                        .name(name)
                        .department(salesDept)
                        .hierarchyLevel(level)
                        .status(Status.ACTIVE)
                        .deleted(false)
                        .build()));
    }

    private User saveUser(
            String prefix,
            Role role,
            Designation desig,
            User manager,
            Status status,
            boolean enabled,
            boolean locked,
            boolean deleted) {
        seq++;
        String uniq = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String empCode = prefix + "_" + seq + "_" + uniq;
        if (empCode.length() > 30) {
            empCode = empCode.substring(0, 30);
        }
        return userRepository.save(User.builder()
                .employeeCode(empCode)
                .firstName(prefix)
                .lastName("User" + seq)
                .email(empCode.toLowerCase() + "@blueant.test")
                .mobileNumber("8" + String.format("%09d", (100000000L + seq * 31L) % 1000000000L))
                .password(passwordEncoder.encode("StrongPass@123"))
                .department(salesDept)
                .designation(desig)
                .team(sharedTeam)
                .role(role)
                .reportingManager(manager)
                .status(status)
                .accountEnabled(enabled)
                .accountLocked(locked)
                .deleted(deleted)
                .gender(Gender.MALE)
                .build());
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
