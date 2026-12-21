package com.blueant_crm_erp.meeting.service;

import com.blueant_crm_erp.auth.security.CustomUserDetails;
import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.user.dto.projection.HierarchyMemberProjection;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.UserRepository;
import com.blueant_crm_erp.util.meeting.MeetingSearchCriteriaHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Resolves the trusted Sales Management hierarchy scope (SM -> SM_TL -> SM_HEAD)
 * exclusively from database user and reporting relationships, never trusting
 * frontend-supplied roles, team IDs, or unauthorized employee filters.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SalesHierarchyScopeResolver {

    private static final Set<String> SM_ROLE_SET = Set.of(BootstrapConstants.ROLE_SALES_MANAGER);
    private static final Set<String> SM_TL_ROLE_SET = Set.of(BootstrapConstants.ROLE_SM_TL);
    private static final Set<String> RM_TL_MEMBER_ROLES = Set.of(
            BootstrapConstants.ROLE_RELATIONSHIP_MANAGER,
            BootstrapConstants.ROLE_SALES_COORDINATOR
    );
    private static final Set<String> ALL_HIERARCHY_ROLES = Set.of(
            BootstrapConstants.ROLE_SM_HEAD,
            BootstrapConstants.ROLE_SM_TL,
            BootstrapConstants.ROLE_SALES_MANAGER
    );

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public ResolvedHierarchyScope resolveScope(MeetingDashboardRequest request) {
        MeetingDashboardRequest effectiveReq = request != null ? request : new MeetingDashboardRequest();
        return resolveScope(
                effectiveReq.getSmEmployeeId(),
                effectiveReq.getSmEmployeeIds(),
                effectiveReq.getSmTlEmployeeId(),
                effectiveReq.getSmTlEmployeeIds(),
                effectiveReq.getRmEmployeeId(),
                effectiveReq.getRmEmployeeIds(),
                effectiveReq.getScEmployeeId(),
                effectiveReq.getScEmployeeIds()
        );
    }

    @Transactional(readOnly = true)
    public ResolvedHierarchyScope resolveScope(
            Long smEmployeeId,
            Collection<Long> smEmployeeIds,
            Long smTlEmployeeId,
            Collection<Long> smTlEmployeeIds) {
        return resolveScope(
                smEmployeeId,
                smEmployeeIds,
                smTlEmployeeId,
                smTlEmployeeIds,
                null,
                null,
                null,
                null
        );
    }

    @Transactional(readOnly = true)
    public ResolvedHierarchyScope resolveScope(
            Long smEmployeeId,
            Collection<Long> smEmployeeIds,
            Long smTlEmployeeId,
            Collection<Long> smTlEmployeeIds,
            Long rmEmployeeId,
            Collection<Long> rmEmployeeIds,
            Long scEmployeeId,
            Collection<Long> scEmployeeIds) {
        HierarchyMemberProjection caller = resolveAuthenticatedCaller();
        String callerRole = normalizeRoleCode(caller.roleCode());

        List<HierarchyMemberProjection> authorizedSmTls = new ArrayList<>();
        List<HierarchyMemberProjection> authorizedSms = new ArrayList<>();
        List<HierarchyMemberProjection> authorizedRms = new ArrayList<>();
        List<HierarchyMemberProjection> authorizedScs = new ArrayList<>();
        Set<Long> authorizedEmployeeIds = new LinkedHashSet<>();

        switch (callerRole) {
            case BootstrapConstants.ROLE_SALES_MANAGER -> {
                authorizedEmployeeIds.add(caller.id());
                authorizedSms.add(caller);
            }
            case BootstrapConstants.ROLE_SM_TL -> {
                authorizedEmployeeIds.add(caller.id());
                authorizedSmTls.add(caller);
                List<HierarchyMemberProjection> directSms = userRepository.findHierarchyMembersByManagerIdsAndRoleCodes(
                        List.of(caller.id()), Status.ACTIVE, SM_ROLE_SET);
                if (directSms.isEmpty()) {
                    log.warn("Resolved SM_TL userId={} employeeCode={} has 0 eligible active direct SALES_MANAGER reportees via reporting_manager_id",
                            caller.id(), caller.employeeCode());
                }
                authorizedSms.addAll(directSms);
                for (HierarchyMemberProjection sm : directSms) {
                    authorizedEmployeeIds.add(sm.id());
                }
            }
            case BootstrapConstants.ROLE_RM_TL -> {
                authorizedEmployeeIds.add(caller.id());
                authorizedSmTls.add(caller);
                List<HierarchyMemberProjection> directRmSc = userRepository.findHierarchyMembersByManagerIdsAndRoleCodes(
                        List.of(caller.id()), Status.ACTIVE, RM_TL_MEMBER_ROLES);
                if (directRmSc.isEmpty()) {
                    log.warn("Resolved RM_TL userId={} employeeCode={} has 0 eligible active direct RM/SC reportees via reporting_manager_id",
                            caller.id(), caller.employeeCode());
                }
                for (HierarchyMemberProjection member : directRmSc) {
                    authorizedEmployeeIds.add(member.id());
                    authorizedSms.add(member);
                    String memberRole = normalizeRoleCode(member.roleCode());
                    if (BootstrapConstants.ROLE_RELATIONSHIP_MANAGER.equals(memberRole)) {
                        authorizedRms.add(member);
                    } else if (BootstrapConstants.ROLE_SALES_COORDINATOR.equals(memberRole)) {
                        authorizedScs.add(member);
                    }
                }
            }
            case BootstrapConstants.ROLE_SM_HEAD -> {
                authorizedEmployeeIds.add(caller.id());
                List<HierarchyMemberProjection> directSmTls = userRepository.findHierarchyMembersByManagerIdsAndRoleCodes(
                        List.of(caller.id()), Status.ACTIVE, SM_TL_ROLE_SET);
                authorizedSmTls.addAll(directSmTls);
                for (HierarchyMemberProjection smTl : directSmTls) {
                    authorizedEmployeeIds.add(smTl.id());
                }
                if (!directSmTls.isEmpty()) {
                    List<Long> smTlIds = directSmTls.stream().map(HierarchyMemberProjection::id).toList();
                    List<HierarchyMemberProjection> descendantSms = userRepository.findHierarchyMembersByManagerIdsAndRoleCodes(
                            smTlIds, Status.ACTIVE, SM_ROLE_SET);
                    authorizedSms.addAll(descendantSms);
                    for (HierarchyMemberProjection sm : descendantSms) {
                        authorizedEmployeeIds.add(sm.id());
                    }
                }
            }
            case BootstrapConstants.ROLE_ADMIN, BootstrapConstants.ROLE_SUPER_ADMIN -> {
                authorizedEmployeeIds.add(caller.id());
                List<HierarchyMemberProjection> allHierarchyMembers = userRepository.findActiveHierarchyMembersByRoleCodes(
                        Status.ACTIVE, ALL_HIERARCHY_ROLES);
                for (HierarchyMemberProjection member : allHierarchyMembers) {
                    String memberRole = normalizeRoleCode(member.roleCode());
                    authorizedEmployeeIds.add(member.id());
                    if (BootstrapConstants.ROLE_SM_TL.equals(memberRole)) {
                        authorizedSmTls.add(member);
                    } else if (BootstrapConstants.ROLE_SALES_MANAGER.equals(memberRole)) {
                        authorizedSms.add(member);
                    }
                }
            }
            default -> {
                log.warn("Unauthorized role {} attempted to access Sales Management meeting dashboard (userId={})",
                        callerRole, caller.id());
                throw new AccessDeniedException(
                        "You are not authorized to access Sales Management meeting dashboards."
                );
            }
        }

        Set<Long> requestedSmIds = mergeIds(smEmployeeId, smEmployeeIds, "smEmployeeIds");
        Set<Long> requestedRmIds = mergeIds(rmEmployeeId, rmEmployeeIds, "rmEmployeeIds");
        Set<Long> requestedScIds = mergeIds(scEmployeeId, scEmployeeIds, "scEmployeeIds");
        Set<Long> requestedSmTlIds = mergeIds(smTlEmployeeId, smTlEmployeeIds, "smTlEmployeeIds");

        Set<Long> authorizedSmTlIdSet = authorizedSmTls.stream()
                .map(HierarchyMemberProjection::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> authorizedRmIdSet = authorizedRms.stream()
                .map(HierarchyMemberProjection::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> authorizedScIdSet = authorizedScs.stream()
                .map(HierarchyMemberProjection::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        if (!requestedSmTlIds.isEmpty()) {
            if (BootstrapConstants.ROLE_SALES_MANAGER.equals(callerRole)) {
                log.warn("SALES_MANAGER userId={} attempted SM_TL filter {}", caller.id(), requestedSmTlIds);
                throw new AccessDeniedException("Sales Manager is not authorized to filter by SM_TL.");
            }
            for (Long requestedTlId : requestedSmTlIds) {
                if (!authorizedSmTlIdSet.contains(requestedTlId)) {
                    log.warn("Cross-team access denied: userId={} role={} requested smTlEmployeeId={}",
                            caller.id(), callerRole, requestedTlId);
                    throw new AccessDeniedException(
                            "Requested team leader (" + requestedTlId + ") is outside your authorized hierarchy."
                    );
                }
            }
        }

        if (!requestedSmIds.isEmpty()) {
            for (Long requestedSmId : requestedSmIds) {
                if (!authorizedEmployeeIds.contains(requestedSmId)) {
                    log.warn("Cross-team access denied: userId={} role={} requested smEmployeeId={}",
                            caller.id(), callerRole, requestedSmId);
                    throw new AccessDeniedException(
                            "Requested employee (" + requestedSmId + ") is outside your authorized scope."
                    );
                }
            }
        }

        if (!requestedRmIds.isEmpty()) {
            for (Long requestedRmId : requestedRmIds) {
                if (!authorizedRmIdSet.contains(requestedRmId)) {
                    log.warn("Cross-team access denied: userId={} role={} requested rmEmployeeId={}",
                            caller.id(), callerRole, requestedRmId);
                    throw new AccessDeniedException(
                            "Requested RM (" + requestedRmId + ") is outside your authorized scope."
                    );
                }
            }
        }

        if (!requestedScIds.isEmpty()) {
            for (Long requestedScId : requestedScIds) {
                if (!authorizedScIdSet.contains(requestedScId)) {
                    log.warn("Cross-team access denied: userId={} role={} requested scEmployeeId={}",
                            caller.id(), callerRole, requestedScId);
                    throw new AccessDeniedException(
                            "Requested SC (" + requestedScId + ") is outside your authorized scope."
                    );
                }
            }
        }

        Set<Long> requestedMemberIds = new LinkedHashSet<>();
        requestedMemberIds.addAll(requestedSmIds);
        requestedMemberIds.addAll(requestedRmIds);
        requestedMemberIds.addAll(requestedScIds);

        Map<Long, List<HierarchyMemberProjection>> smsBySmTlId = new LinkedHashMap<>();
        for (HierarchyMemberProjection smTl : authorizedSmTls) {
            smsBySmTlId.put(smTl.id(), new ArrayList<>());
        }
        for (HierarchyMemberProjection sm : authorizedSms) {
            if (sm.reportingManagerId() != null && smsBySmTlId.containsKey(sm.reportingManagerId())) {
                smsBySmTlId.get(sm.reportingManagerId()).add(sm);
            }
        }
        if (BootstrapConstants.ROLE_SM_HEAD.equals(callerRole)) {
            for (HierarchyMemberProjection smTl : authorizedSmTls) {
                if (smsBySmTlId.getOrDefault(smTl.id(), List.of()).isEmpty()) {
                    log.warn("Resolved SM_HEAD userId={} employeeCode={} has SM_TL userId={} employeeCode={} with 0 eligible active direct SALES_MANAGER reportees via reporting_manager_id",
                            caller.id(), caller.employeeCode(), smTl.id(), smTl.employeeCode());
                }
            }
        }

        // Compute effective employee filter within authorized hierarchy
        Set<Long> effectiveEmployeeIds = new LinkedHashSet<>();
        if (requestedSmTlIds.isEmpty()) {
            effectiveEmployeeIds.addAll(authorizedEmployeeIds);
        } else {
            for (Long tlId : requestedSmTlIds) {
                effectiveEmployeeIds.add(tlId);
                for (HierarchyMemberProjection member : smsBySmTlId.getOrDefault(tlId, List.of())) {
                    effectiveEmployeeIds.add(member.id());
                }
            }
        }

        if (!requestedMemberIds.isEmpty()) {
            effectiveEmployeeIds.retainAll(requestedMemberIds);
        }

        List<HierarchyMemberProjection> effectiveSmTls = requestedSmTlIds.isEmpty()
                ? authorizedSmTls
                : authorizedSmTls.stream().filter(tl -> requestedSmTlIds.contains(tl.id())).toList();

        List<HierarchyMemberProjection> effectiveSms = authorizedSms.stream()
                .filter(sm -> requestedSmTlIds.isEmpty()
                        || (sm.reportingManagerId() != null && requestedSmTlIds.contains(sm.reportingManagerId())))
                .filter(sm -> requestedMemberIds.isEmpty() || requestedMemberIds.contains(sm.id()))
                .toList();

        List<HierarchyMemberProjection> effectiveRms = authorizedRms.stream()
                .filter(rm -> requestedMemberIds.isEmpty() || requestedMemberIds.contains(rm.id()))
                .toList();

        List<HierarchyMemberProjection> effectiveScs = authorizedScs.stream()
                .filter(sc -> requestedMemberIds.isEmpty() || requestedMemberIds.contains(sc.id()))
                .toList();

        return new ResolvedHierarchyScope(
                caller,
                callerRole,
                authorizedEmployeeIds,
                effectiveEmployeeIds,
                authorizedSmTls,
                effectiveSmTls,
                authorizedSms,
                effectiveSms,
                smsBySmTlId,
                authorizedRms,
                effectiveRms,
                authorizedScs,
                effectiveScs
        );
    }

    private HierarchyMemberProjection resolveAuthenticatedCaller() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("Authentication is required.");
        }

        Long userId = null;
        if (auth.getPrincipal() instanceof CustomUserDetails cud) {
            userId = cud.getUserId();
        } else if (auth.getPrincipal() instanceof User u) {
            userId = u.getId();
        }

        if (userId != null) {
            return userRepository.findActiveHierarchyProjectionById(userId, Status.ACTIVE)
                    .orElseThrow(() -> new AccessDeniedException("Authenticated user is inactive or not found."));
        }

        String identifier = auth.getName();
        if (!StringUtils.hasText(identifier)) {
            throw new AccessDeniedException("Authenticated user identifier is missing.");
        }

        User user = userRepository
                .findByEmployeeCodeIgnoreCaseOrEmailIgnoreCaseOrMobileNumberAndDeletedFalse(
                        identifier.trim(), identifier.trim(), identifier.trim())
                .orElseThrow(() -> new AccessDeniedException("Authenticated user not found."));

        if (!user.isActive()
                || user.getRole() == null
                || user.getRole().isDeleted()
                || !Status.ACTIVE.equals(user.getRole().getStatus())) {
            throw new AccessDeniedException("Authenticated user or role is inactive.");
        }

        return new HierarchyMemberProjection(
                user.getId(),
                user.getEmployeeCode(),
                user.getFirstName(),
                user.getLastName(),
                user.getRole().getCode(),
                user.getReportingManager() != null ? user.getReportingManager().getId() : null
        );
    }

    private Set<Long> mergeIds(Long single, Collection<Long> list, String fieldName) {
        Set<Long> merged = new LinkedHashSet<>();
        if (single != null) {
            if (single <= 0) {
                throw new BadRequestException(fieldName + " IDs must be positive.");
            }
            merged.add(single);
        }
        if (list != null) {
            if (list.size() > MeetingSearchCriteriaHelper.MAX_FILTER_LIST_SIZE) {
                throw new BadRequestException(fieldName + " cannot exceed "
                        + MeetingSearchCriteriaHelper.MAX_FILTER_LIST_SIZE + " values.");
            }
            for (Long id : list) {
                if (id != null) {
                    if (id <= 0) {
                        throw new BadRequestException(fieldName + " IDs must be positive.");
                    }
                    merged.add(id);
                }
            }
        }
        return merged;
    }

    public static String normalizeRoleCode(String roleCode) {
        if (roleCode == null) {
            return "";
        }
        String normalized = roleCode.trim().toUpperCase(Locale.ROOT);
        return normalized.startsWith("ROLE_") ? normalized.substring(5) : normalized;
    }

    public record ResolvedHierarchyScope(
            HierarchyMemberProjection caller,
            String callerRoleCode,
            Set<Long> authorizedEmployeeIds,
            Set<Long> effectiveEmployeeIds,
            List<HierarchyMemberProjection> authorizedSmTls,
            List<HierarchyMemberProjection> effectiveSmTls,
            List<HierarchyMemberProjection> authorizedSms,
            List<HierarchyMemberProjection> effectiveSms,
            Map<Long, List<HierarchyMemberProjection>> smsBySmTlId,
            List<HierarchyMemberProjection> authorizedRms,
            List<HierarchyMemberProjection> effectiveRms,
            List<HierarchyMemberProjection> authorizedScs,
            List<HierarchyMemberProjection> effectiveScs
    ) {
        public boolean isRmTlCaller() {
            return BootstrapConstants.ROLE_RM_TL.equals(callerRoleCode);
        }

        public Set<Long> effectiveSmIds() {
            return effectiveSms.stream()
                    .map(HierarchyMemberProjection::id)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }

        public Set<Long> authorizedSmIds() {
            return authorizedSms.stream()
                    .map(HierarchyMemberProjection::id)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }

        public Set<Long> effectiveRmIds() {
            return effectiveRms.stream()
                    .map(HierarchyMemberProjection::id)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }

        public Set<Long> effectiveScIds() {
            return effectiveScs.stream()
                    .map(HierarchyMemberProjection::id)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }
    }
}
