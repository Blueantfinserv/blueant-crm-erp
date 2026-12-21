package com.blueant_crm_erp.user.validator;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.exception.common.DuplicateResourceException;
import com.blueant_crm_erp.exception.common.ResourceNotFoundException;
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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * =============================================================================
 * User Validator
 * =============================================================================
 *
 * Business Validator for User Module.
 *
 * Responsibilities
 * -----------------------------------------------------------------------------
 * • Duplicate Validation
 * • Foreign Key Validation
 * • Reporting Manager Validation
 * • Business Rule Validation
 *
 * Project : BlueAnt CRM ERP Platform
 * Module  : User Management
 *
 * =============================================================================
 */
@Component
@RequiredArgsConstructor
public class UserValidator {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final DepartmentRepository departmentRepository;
    private final DesignationRepository designationRepository;
    private final TeamRepository teamRepository;

    // =========================================================================
    // User Validation
    // =========================================================================

    public User validateUser(Long userId) {
        return userRepository.findByIdAndDeletedFalse(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found."));
    }

    // =========================================================================
// Duplicate Validation
// =========================================================================

    public void validateEmployeeCode(String employeeCode) {

        if (userRepository.existsByEmployeeCodeIgnoreCaseAndDeletedFalse(employeeCode)) {
            throw new DuplicateResourceException(
                    "Employee code already exists."
            );
        }
    }

    public void validateEmail(String email) {

        if (userRepository.existsByEmailIgnoreCaseAndDeletedFalse(email)) {
            throw new DuplicateResourceException(
                    "Official email already exists."
            );
        }
    }

    public void validateMobile(String mobileNumber) {

        if (userRepository.existsByMobileNumberAndDeletedFalse(mobileNumber)) {
            throw new DuplicateResourceException(
                    "Official mobile already exists."
            );
        }
    }

    // =========================================================================
    // Role Validation
    // =========================================================================

    public void validateRole(Long roleId) {

        if (!roleRepository.existsById(roleId)) {
            throw new ResourceNotFoundException("Role not found.");
        }
    }

    // =========================================================================
    // Department Validation
    // =========================================================================

    public Department validateDepartment(Long departmentId) {

        return departmentRepository
                .findByIdAndDeletedFalse(departmentId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Department not found."
                        ));
    }

    // =========================================================================
    // Designation Validation
    // =========================================================================

    public Designation validateDesignation(Long designationId) {

        return designationRepository
                .findByIdAndDeletedFalse(designationId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Designation not found."
                        ));
    }

    // =========================================================================
    // Team Validation
    // =========================================================================

    public Team validateTeam(Long teamId) {

        return teamRepository
                .findByIdAndDeletedFalse(teamId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Team not found."
                        ));
    }

    // =========================================================================
    // Reporting Manager Validation
    // =========================================================================

    public User validateReportingManager(Long reportingManagerId) {

        if (reportingManagerId == null) {
            return null;
        }

        return userRepository
                .findByIdAndDeletedFalse(reportingManagerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Reporting manager not found."
                        ));
    }

    public void validateReportingManager(
            Long userId,
            Long reportingManagerId
    ) {

        if (reportingManagerId == null) {
            return;
        }

        if (userId.equals(reportingManagerId)) {
            throw new BadRequestException(
                    "User cannot report to himself."
            );
        }
    }

    /**
     * Validates role-aware reporting relationships for the Sales Management chain
     * (SALES_MANAGER -> SM_TL -> SM_HEAD) while preserving designation hierarchy checks
     * for all unrelated roles.
     */
    public void validateReportingRelationship(
            Role userRole,
            User manager,
            Designation userDesignation
    ) {
        if (manager == null) {
            return;
        }
        String userRoleCode = normalizeRoleCode(userRole != null ? userRole.getCode() : null);
        String managerRoleCode = normalizeRoleCode(manager.getRole() != null ? manager.getRole().getCode() : null);

        if (BootstrapConstants.ROLE_SALES_MANAGER.equals(userRoleCode)) {
            if (!isEligibleSalesHierarchyManager(manager)
                    || !BootstrapConstants.ROLE_SM_TL.equals(managerRoleCode)) {
                throw new BadRequestException(
                        "SALES_MANAGER must report strictly to an active SM_TL user."
                );
            }
            return;
        }

        if (BootstrapConstants.ROLE_SM_TL.equals(userRoleCode)) {
            if (!isEligibleSalesHierarchyManager(manager)
                    || !BootstrapConstants.ROLE_SM_HEAD.equals(managerRoleCode)) {
                throw new BadRequestException(
                        "SM_TL must report strictly to an active SM_HEAD user."
                );
            }
            return;
        }

        if (BootstrapConstants.ROLE_SM_HEAD.equals(userRoleCode)) {
            if (!isEligibleSalesHierarchyManager(manager)) {
                throw new BadRequestException("Reporting manager for SM_HEAD must be active and eligible.");
            }
            if (BootstrapConstants.ROLE_SALES_MANAGER.equals(managerRoleCode)
                    || BootstrapConstants.ROLE_SM_TL.equals(managerRoleCode)
                    || BootstrapConstants.ROLE_SM_HEAD.equals(managerRoleCode)) {
                throw new BadRequestException(
                        "SM_HEAD cannot report to SALES_MANAGER, SM_TL, or another SM_HEAD."
                );
            }
            Set<String> allowedExecutives = Set.of(
                    BootstrapConstants.ROLE_BUSINESS_HEAD,
                    BootstrapConstants.ROLE_ADMIN,
                    BootstrapConstants.ROLE_SUPER_ADMIN
            );
            if (allowedExecutives.contains(managerRoleCode)) {
                return;
            }
        }

        // RM + SC direct reporting to active RM_TL
        if ((BootstrapConstants.ROLE_RELATIONSHIP_MANAGER.equals(userRoleCode)
                || BootstrapConstants.ROLE_SALES_COORDINATOR.equals(userRoleCode))
                && BootstrapConstants.ROLE_RM_TL.equals(managerRoleCode)) {
            if (!isEligibleSalesHierarchyManager(manager)) {
                throw new BadRequestException(
                        userRoleCode + " must report to an active RM_TL user."
                );
            }
            return;
        }

        if (BootstrapConstants.ROLE_RM_TL.equals(userRoleCode)) {
            if (!isEligibleSalesHierarchyManager(manager)) {
                throw new BadRequestException("Reporting manager for RM_TL must be active and eligible.");
            }
            if (BootstrapConstants.ROLE_RELATIONSHIP_MANAGER.equals(managerRoleCode)
                    || BootstrapConstants.ROLE_SALES_COORDINATOR.equals(managerRoleCode)
                    || BootstrapConstants.ROLE_SALES_MANAGER.equals(managerRoleCode)
                    || BootstrapConstants.ROLE_SM_TL.equals(managerRoleCode)
                    || BootstrapConstants.ROLE_SM_HEAD.equals(managerRoleCode)
                    || BootstrapConstants.ROLE_RM_TL.equals(managerRoleCode)) {
                throw new BadRequestException(
                        "RM_TL cannot report to RELATIONSHIP_MANAGER, SALES_COORDINATOR, SALES_MANAGER, SM_TL, SM_HEAD, or another RM_TL."
                );
            }
            Set<String> allowedExecutives = Set.of(
                    BootstrapConstants.ROLE_BUSINESS_HEAD,
                    BootstrapConstants.ROLE_ADMIN,
                    BootstrapConstants.ROLE_SUPER_ADMIN
            );
            if (allowedExecutives.contains(managerRoleCode)) {
                return;
            }
        }

        // Enforce strict inbound invariants on SM_TL, SM_HEAD, and RM_TL before designation fallback
        // so unauthorized roles cannot be mapped as direct reportees under team leaders or heads.
        if (BootstrapConstants.ROLE_SM_TL.equals(managerRoleCode)) {
            throw new BadRequestException(
                    "SM_TL can only be assigned as reporting manager for SALES_MANAGER users."
            );
        }

        if (BootstrapConstants.ROLE_SM_HEAD.equals(managerRoleCode)) {
            throw new BadRequestException(
                    "SM_HEAD can only be assigned as reporting manager for SM_TL users."
            );
        }

        if (BootstrapConstants.ROLE_RM_TL.equals(managerRoleCode)) {
            throw new BadRequestException(
                    "RM_TL can only be assigned as reporting manager for RELATIONSHIP_MANAGER or SALES_COORDINATOR users."
            );
        }

        validateDesignationHierarchy(userDesignation, manager.getDesignation());
    }

    private boolean isEligibleSalesHierarchyManager(User manager) {
        if (manager == null || !manager.isActive()) {
            return false;
        }
        Role managerRole = manager.getRole();
        return managerRole != null
                && Boolean.FALSE.equals(managerRole.getDeleted())
                && Status.ACTIVE.equals(managerRole.getStatus());
    }

    public void validateDesignationHierarchy(Designation userDesignation, Designation managerDesignation) {
        if (userDesignation == null || managerDesignation == null) {
            return;
        }
        Integer userLevel = userDesignation.getHierarchyLevel();
        Integer managerLevel = managerDesignation.getHierarchyLevel();
        if (userLevel != null && managerLevel != null && managerLevel >= userLevel) {
            throw new BadRequestException("Reporting manager must be at a higher hierarchy level.");
        }
    }

    public String normalizeRoleCode(String roleCode) {
        if (roleCode == null) {
            return "";
        }
        String normalized = roleCode.trim().toUpperCase(Locale.ROOT);
        return normalized.startsWith("ROLE_") ? normalized.substring(5) : normalized;
    }

}