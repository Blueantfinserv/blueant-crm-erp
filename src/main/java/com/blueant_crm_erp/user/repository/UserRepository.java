package com.blueant_crm_erp.user.repository;

import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.user.dto.projection.HierarchyMemberProjection;
import com.blueant_crm_erp.user.entity.Department;
import com.blueant_crm_erp.user.entity.Designation;
import com.blueant_crm_erp.user.entity.Team;
import com.blueant_crm_erp.user.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * =============================================================================
 * User Repository
 * =============================================================================
 *
 * Repository for User Entity.
 *
 * Responsibilities
 * -----------------------------------------------------------------------------
 * • CRUD Operations
 * • Dynamic Search (Specification)
 * • Authentication Support
 * • Duplicate Validation
 * • Reporting Hierarchy
 * • Team Management
 * • Dropdown APIs
 * • Dashboard Statistics
 * • Soft Delete Support
 *
 * Project : BlueAnt CRM ERP Platform
 * Module  : User Management
 *
 * Hierarchy
 * -----------------------------------------------------------------------------
 * Business Head
 *        ↓
 * Sales Manager
 *        ↓
 * Team Leader
 *        ↓
 * Sales Person
 *
 * @author BlueAnt CRM ERP Team
 * @since 1.0.0
 * =============================================================================
 */
@Repository
public interface UserRepository
        extends JpaRepository<User, Long>,
        JpaSpecificationExecutor<User> {

    // =========================================================================
    // Find By Id
    // =========================================================================

    Optional<User> findByIdAndDeletedFalse(Long id);

    Optional<User> findByIdAndDeletedTrue(Long id);

    // =========================================================================
    // Employee Code
    // =========================================================================

    Optional<User> findByEmployeeCodeIgnoreCase(String employeeCode);

    Optional<User> findByEmployeeCodeIgnoreCaseAndDeletedFalse(
            String employeeCode
    );

    List<User> findAllByEmployeeCodeInIgnoreCaseAndDeletedFalse(
            java.util.Collection<String> employeeCodes
    );

    boolean existsByEmployeeCodeIgnoreCase(String employeeCode);

    boolean existsByEmployeeCodeIgnoreCaseAndDeletedFalse(
            String employeeCode
    );

    // =========================================================================
    // Email
    // =========================================================================

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByEmailIgnoreCaseAndDeletedFalse(
            String email
    );

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndDeletedFalse(
            String email
    );

    /**
     * =========================================================================
     * Authentication
     * =========================================================================
     */

    /**
     * Finds user by Employee Code, Email or Mobile Number.
     *
     * Used by Spring Security during authentication.
     */
    @EntityGraph(attributePaths = {"role"})
    Optional<User> findByEmployeeCodeIgnoreCaseOrEmailIgnoreCaseOrMobileNumberAndDeletedFalse(
            String employeeCode,
            String email,
            String mobileNumber
    );

    /**
     * Finds user profile with all associations eager loaded.
     * Used for returning complete user details without N+1 queries.
     */
    @EntityGraph(attributePaths = {"role", "department", "designation", "team", "reportingManager"})
    Optional<User> findProfileByEmployeeCodeIgnoreCaseAndDeletedFalse(
            String employeeCode
    );

    // =========================================================================
    // Mobile
    // =========================================================================

    Optional<User> findByMobileNumber(String mobileNumber);

    Optional<User> findByMobileNumberAndDeletedFalse(
            String mobileNumber
    );

    boolean existsByMobileNumber(String mobileNumber);

    boolean existsByMobileNumberAndDeletedFalse(
            String mobileNumber
    );

    // =========================================================================
    // Exists
    // =========================================================================

    boolean existsByIdAndDeletedFalse(Long id);

    // =========================================================================
    // Listing
    // =========================================================================

    List<User> findAllByDeletedFalseOrderByFirstNameAsc();

    List<User> findAllByOrderByFirstNameAsc();

    List<User> findAllByStatusAndDeletedFalseOrderByFirstNameAsc(
            Status status
    );

    List<User> findAllByDepartmentAndDeletedFalseOrderByFirstNameAsc(
            Department department
    );

    List<User> findAllByDesignationAndDeletedFalseOrderByFirstNameAsc(
            Designation designation
    );

    List<User> findAllByTeamAndDeletedFalseOrderByFirstNameAsc(
            Team team
    );

    List<User> findAllByRoleAndDeletedFalseOrderByFirstNameAsc(
            Role role
    );

    // =========================================================================
    // Reporting Manager
    // =========================================================================

    List<User> findAllByReportingManagerAndDeletedFalseOrderByFirstNameAsc(
            User reportingManager
    );

    List<User> findAllByReportingManagerIdAndDeletedFalseOrderByFirstNameAsc(
            Long reportingManagerId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id IN :ids AND u.deleted = false ORDER BY u.id ASC")
    List<User> findAllByIdInAndDeletedFalseForUpdate(@Param("ids") Collection<Long> ids);

    @Query("SELECT u.reportingManager.id FROM User u WHERE u.id = :userId AND u.deleted = false")
    Optional<Long> findReportingManagerIdByUserIdAndDeletedFalse(@Param("userId") Long userId);

    @Query("""
            SELECT COUNT(u) > 0 FROM User u
            JOIN u.role r
            WHERE u.reportingManager.id = :managerId
              AND u.deleted = false
              AND u.status = :status
              AND UPPER(r.code) IN :roleCodes
            """)
    boolean existsActiveDirectReporteeWithRoles(
            @Param("managerId") Long managerId,
            @Param("status") Status status,
            @Param("roleCodes") Collection<String> roleCodes
    );

    @Query("""
            SELECT new com.blueant_crm_erp.user.dto.projection.HierarchyMemberProjection(
                u.id,
                u.employeeCode,
                u.firstName,
                u.lastName,
                r.code,
                u.reportingManager.id
            )
            FROM User u
            JOIN u.role r
            WHERE u.reportingManager.id IN :managerIds
              AND u.deleted = false
              AND u.status = :status
              AND u.accountEnabled = true
              AND u.accountLocked = false
              AND r.deleted = false
              AND r.status = :status
              AND UPPER(r.code) IN :roleCodes
            ORDER BY u.firstName ASC, u.lastName ASC, u.id ASC
            """)
    List<HierarchyMemberProjection> findHierarchyMembersByManagerIdsAndRoleCodes(
            @Param("managerIds") Collection<Long> managerIds,
            @Param("status") Status status,
            @Param("roleCodes") Collection<String> roleCodes
    );

    @Query("""
            SELECT new com.blueant_crm_erp.user.dto.projection.HierarchyMemberProjection(
                u.id,
                u.employeeCode,
                u.firstName,
                u.lastName,
                r.code,
                u.reportingManager.id
            )
            FROM User u
            JOIN u.role r
            WHERE u.id = :userId
              AND u.deleted = false
              AND u.status = :status
              AND u.accountEnabled = true
              AND u.accountLocked = false
              AND r.deleted = false
              AND r.status = :status
            """)
    Optional<HierarchyMemberProjection> findActiveHierarchyProjectionById(
            @Param("userId") Long userId,
            @Param("status") Status status
    );

    @Query("""
            SELECT new com.blueant_crm_erp.user.dto.projection.HierarchyMemberProjection(
                u.id,
                u.employeeCode,
                u.firstName,
                u.lastName,
                r.code,
                u.reportingManager.id
            )
            FROM User u
            JOIN u.role r
            WHERE u.deleted = false
              AND u.status = :status
              AND u.accountEnabled = true
              AND u.accountLocked = false
              AND r.deleted = false
              AND r.status = :status
              AND UPPER(r.code) IN :roleCodes
            ORDER BY u.firstName ASC, u.lastName ASC, u.id ASC
            """)
    List<HierarchyMemberProjection> findActiveHierarchyMembersByRoleCodes(
            @Param("status") Status status,
            @Param("roleCodes") Collection<String> roleCodes
    );

    // =========================================================================
    // Dropdown
    // =========================================================================

    List<User> findAllByStatusAndAccountEnabledTrueAndDeletedFalseOrderByFirstNameAsc(
            Status status
    );

    // =========================================================================
    // Dashboard Count
    // =========================================================================

    long countByDeletedFalse();

    long countByStatusAndDeletedFalse(
            Status status
    );

    long countByDepartmentAndDeletedFalse(
            Department department
    );

    long countByDesignationAndDeletedFalse(
            Designation designation
    );

    long countByTeamAndDeletedFalse(
            Team team
    );

    long countByRoleAndDeletedFalse(
            Role role
    );

    long countByReportingManagerAndDeletedFalse(
            User reportingManager
    );

}