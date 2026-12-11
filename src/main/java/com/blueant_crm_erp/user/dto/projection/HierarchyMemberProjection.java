package com.blueant_crm_erp.user.dto.projection;

/**
 * Lightweight flat projection used for batched single-query resolution of active
 * SM hierarchy members (SM_HEAD -> SM_TL -> SALES_MANAGER) without entity proxies.
 */
public record HierarchyMemberProjection(
        Long id,
        String employeeCode,
        String firstName,
        String lastName,
        String roleCode,
        Long reportingManagerId
) {
    public String getFullName() {
        String first = firstName != null ? firstName.trim() : "";
        String last = lastName != null ? lastName.trim() : "";
        if (first.isEmpty()) {
            return last;
        }
        return last.isEmpty() ? first : first + " " + last;
    }
}
