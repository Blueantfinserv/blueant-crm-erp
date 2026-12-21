package com.blueant_crm_erp.user.validator;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.role.repository.RoleRepository;
import com.blueant_crm_erp.user.entity.Designation;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.DepartmentRepository;
import com.blueant_crm_erp.user.repository.DesignationRepository;
import com.blueant_crm_erp.user.repository.TeamRepository;
import com.blueant_crm_erp.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserValidator Sales Hierarchy Reporting Relationship Unit Tests")
class UserValidatorTest {

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private DesignationRepository designationRepository;
    @Mock private TeamRepository teamRepository;

    private UserValidator userValidator;

    private Role smRole;
    private Role smTlRole;
    private Role smHeadRole;
    private Role rmTlRole;
    private Role rmRole;
    private Role scRole;
    private Role pcRole;
    private Role crmRole;
    private Role adminRole;
    private Role bhRole;

    private Designation level1Desig;
    private Designation level3Desig;
    private Designation level4Desig;

    @BeforeEach
    void setUp() {
        userValidator = new UserValidator(
                userRepository,
                roleRepository,
                departmentRepository,
                designationRepository,
                teamRepository
        );

        smRole = role(BootstrapConstants.ROLE_SALES_MANAGER, Status.ACTIVE, false);
        smTlRole = role(BootstrapConstants.ROLE_SM_TL, Status.ACTIVE, false);
        smHeadRole = role(BootstrapConstants.ROLE_SM_HEAD, Status.ACTIVE, false);
        rmTlRole = role(BootstrapConstants.ROLE_RM_TL, Status.ACTIVE, false);
        rmRole = role(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, Status.ACTIVE, false);
        scRole = role(BootstrapConstants.ROLE_SALES_COORDINATOR, Status.ACTIVE, false);
        pcRole = role(BootstrapConstants.ROLE_PC_COORDINATOR, Status.ACTIVE, false);
        crmRole = role(BootstrapConstants.ROLE_CRM_ONBOARDING, Status.ACTIVE, false);
        adminRole = role(BootstrapConstants.ROLE_ADMIN, Status.ACTIVE, false);
        bhRole = role(BootstrapConstants.ROLE_BUSINESS_HEAD, Status.ACTIVE, false);

        level1Desig = Designation.builder().code("L1").name("Level 1").hierarchyLevel(1).build();
        level3Desig = Designation.builder().code("L3").name("Level 3").hierarchyLevel(3).build();
        level4Desig = Designation.builder().code("L4").name("Level 4").hierarchyLevel(4).build();
    }

    @Test
    @DisplayName("Valid Sales Management mappings succeed (SM->SM_TL, SM_TL->SM_HEAD, SM_HEAD->BUSINESS_HEAD)")
    void validSalesManagementHierarchy_succeeds() {
        User smTl = activeUser(smTlRole, level3Desig);
        User smHead = activeUser(smHeadRole, level1Desig);
        User bh = activeUser(bhRole, level1Desig);

        assertThatCode(() -> userValidator.validateReportingRelationship(smRole, smTl, level4Desig))
                .doesNotThrowAnyException();
        assertThatCode(() -> userValidator.validateReportingRelationship(smTlRole, smHead, level3Desig))
                .doesNotThrowAnyException();
        assertThatCode(() -> userValidator.validateReportingRelationship(smHeadRole, bh, level1Desig))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            BootstrapConstants.ROLE_RELATIONSHIP_MANAGER,
            BootstrapConstants.ROLE_SALES_COORDINATOR,
            BootstrapConstants.ROLE_PC_COORDINATOR,
            BootstrapConstants.ROLE_CRM_ONBOARDING,
            BootstrapConstants.ROLE_ADMIN,
            BootstrapConstants.ROLE_SM_TL,
            BootstrapConstants.ROLE_SM_HEAD,
            BootstrapConstants.ROLE_BUSINESS_HEAD,
            BootstrapConstants.ROLE_EMPLOYEE
    })
    @DisplayName("Non-SALES_MANAGER roles are strictly rejected from reporting directly to SM_TL")
    void nonSalesManagerSubordinate_underSmTl_rejected(String subordinateRoleCode) {
        Role subordinateRole = role(subordinateRoleCode, Status.ACTIVE, false);
        User smTlManager = activeUser(smTlRole, level3Desig);

        assertThatThrownBy(() ->
                userValidator.validateReportingRelationship(subordinateRole, smTlManager, level4Desig))
                .isInstanceOf(BadRequestException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            BootstrapConstants.ROLE_SALES_MANAGER,
            BootstrapConstants.ROLE_RELATIONSHIP_MANAGER,
            BootstrapConstants.ROLE_SALES_COORDINATOR,
            BootstrapConstants.ROLE_PC_COORDINATOR,
            BootstrapConstants.ROLE_CRM_ONBOARDING,
            BootstrapConstants.ROLE_ADMIN,
            BootstrapConstants.ROLE_SM_HEAD,
            BootstrapConstants.ROLE_EMPLOYEE
    })
    @DisplayName("Non-SM_TL roles are strictly rejected from reporting directly to SM_HEAD")
    void nonSmTlSubordinate_underSmHead_rejected(String subordinateRoleCode) {
        Role subordinateRole = role(subordinateRoleCode, Status.ACTIVE, false);
        User smHeadManager = activeUser(smHeadRole, level1Desig);

        assertThatThrownBy(() ->
                userValidator.validateReportingRelationship(subordinateRole, smHeadManager, level4Desig))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Ineligible managers (inactive, disabled, locked, deleted, inactive/deleted role) are rejected for Sales assignments")
    void ineligibleManagers_forSalesHierarchy_rejected() {
        User inactiveTl = User.builder().role(smTlRole).designation(level3Desig)
                .status(Status.INACTIVE).accountEnabled(true).accountLocked(false).deleted(false).build();
        User disabledTl = User.builder().role(smTlRole).designation(level3Desig)
                .status(Status.ACTIVE).accountEnabled(false).accountLocked(false).deleted(false).build();
        User lockedTl = User.builder().role(smTlRole).designation(level3Desig)
                .status(Status.ACTIVE).accountEnabled(true).accountLocked(true).deleted(false).build();
        User deletedTl = User.builder().role(smTlRole).designation(level3Desig)
                .status(Status.ACTIVE).accountEnabled(true).accountLocked(false).deleted(true).build();
        User inactiveRoleTl = User.builder()
                .role(role(BootstrapConstants.ROLE_SM_TL, Status.INACTIVE, false))
                .designation(level3Desig)
                .status(Status.ACTIVE).accountEnabled(true).accountLocked(false).deleted(false).build();
        User deletedRoleTl = User.builder()
                .role(role(BootstrapConstants.ROLE_SM_TL, Status.ACTIVE, true))
                .designation(level3Desig)
                .status(Status.ACTIVE).accountEnabled(true).accountLocked(false).deleted(false).build();

        for (User ineligible : new User[]{inactiveTl, disabledTl, lockedTl, deletedTl, inactiveRoleTl, deletedRoleTl}) {
            assertThatThrownBy(() ->
                    userValidator.validateReportingRelationship(smRole, ineligible, level4Desig))
                    .isInstanceOf(BadRequestException.class);
        }

        User disabledHead = User.builder().role(smHeadRole).designation(level1Desig)
                .status(Status.ACTIVE).accountEnabled(false).accountLocked(false).deleted(false).build();
        assertThatThrownBy(() ->
                userValidator.validateReportingRelationship(smTlRole, disabledHead, level3Desig))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Legitimate non-Sales reporting relationships preserve designation hierarchy checks")
    void nonSalesReportingRelationships_preserved() {
        User rmManager = activeUser(rmRole, level3Desig);
        User bhManager = activeUser(bhRole, level1Desig);
        User adminManager = activeUser(adminRole, level1Desig);

        assertThatCode(() -> userValidator.validateReportingRelationship(scRole, rmManager, level4Desig))
                .doesNotThrowAnyException();
        assertThatCode(() -> userValidator.validateReportingRelationship(rmRole, bhManager, level3Desig))
                .doesNotThrowAnyException();
        assertThatCode(() -> userValidator.validateReportingRelationship(crmRole, adminManager, level4Desig))
                .doesNotThrowAnyException();
        assertThatCode(() -> userValidator.validateReportingRelationship(pcRole, bhManager, level3Desig))
                .doesNotThrowAnyException();

        // Designation hierarchy rule still rejects equal/lower manager designation for non-Sales roles
        assertThatThrownBy(() -> userValidator.validateReportingRelationship(rmRole, rmManager, level1Desig))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("Valid RM + SC -> RM_TL mappings succeed and non-RM/SC subordinates under RM_TL are rejected")
    void rmTlHierarchyValidation_enforcesRmAndScOnly() {
        User rmTlManager = activeUser(rmTlRole, level3Desig);
        User bhManager = activeUser(bhRole, level1Desig);
        User inactiveRmTl = User.builder()
                .role(rmTlRole)
                .designation(level3Desig)
                .status(Status.INACTIVE)
                .accountEnabled(true)
                .accountLocked(false)
                .deleted(false)
                .build();

        assertThatCode(() -> userValidator.validateReportingRelationship(rmRole, rmTlManager, level4Desig))
                .doesNotThrowAnyException();
        assertThatCode(() -> userValidator.validateReportingRelationship(scRole, rmTlManager, level4Desig))
                .doesNotThrowAnyException();
        assertThatCode(() -> userValidator.validateReportingRelationship(rmTlRole, bhManager, level3Desig))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> userValidator.validateReportingRelationship(rmRole, inactiveRmTl, level4Desig))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> userValidator.validateReportingRelationship(smRole, rmTlManager, level4Desig))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> userValidator.validateReportingRelationship(smTlRole, rmTlManager, level3Desig))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> userValidator.validateReportingRelationship(pcRole, rmTlManager, level4Desig))
                .isInstanceOf(BadRequestException.class);
    }

    private Role role(String code, Status status, boolean deleted) {
        return Role.builder()
                .code(code)
                .name(code)
                .status(status)
                .deleted(deleted)
                .build();
    }

    private User activeUser(Role role, Designation designation) {
        return User.builder()
                .role(role)
                .designation(designation)
                .status(Status.ACTIVE)
                .accountEnabled(true)
                .accountLocked(false)
                .deleted(false)
                .build();
    }
}
