package com.blueant_crm_erp.meeting.specification;

import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingSearchRequest;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.meeting.enums.SalesRole;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.util.meeting.MeetingSearchCriteriaHelper;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

public final class MeetingSearchSpecification {

    public static final Set<String> ALLOWED_SORT_KEYS = Set.of(
            "id",
            "createdAt",
            "updatedAt",
            "meetingCode",
            "meetingNumber",
            "meetingDate",
            "meetingTime",
            "nextMeetingDate",
            "nextPlanDate",
            "meetingType",
            "meetingStatus",
            "meetingConducted",
            "verificationStatus",
            "verifiedAt",
            "clientName",
            "employeeName",
            "assignedEmployeeName"
    );

    private MeetingSearchSpecification() {
    }

    public static Specification<Meeting> build(MeetingSearchRequest request) {
        if (request == null) {
            return buildSearch(null, "completed", null, Sort.unsorted());
        }
        boolean hasVerificationFilter = request.getVerificationStatus() != null
                || !MeetingSearchCriteriaHelper.mergeEnums(null, request.getVerificationStatuses()).isEmpty()
                || request.getVerifiedFromDate() != null
                || request.getVerifiedToDate() != null;
        return buildSearch(request, hasVerificationFilter ? null : "completed", null, Sort.unsorted());
    }

    /**
     * Phase 2 multi-select server-side filtering + safe Criteria sorting specification for POST /v1/meetings/search.
     */
    public static Specification<Meeting> buildSearch(
            MeetingSearchRequest request,
            String statusFilter,
            String scopedEmployeeCode,
            Sort effectiveSort) {

        MeetingSearchRequest req = request != null ? request : new MeetingSearchRequest();

        Set<VerificationStatus> verificationStatuses = MeetingSearchCriteriaHelper.mergeEnums(
                req.getVerificationStatus(), req.getVerificationStatuses());
        Set<String> employeeCodes = MeetingSearchCriteriaHelper.mergeNormalizedStrings(
                null, req.getEmployeeCodes(), true);
        Set<SalesRole> employeeRoles = MeetingSearchCriteriaHelper.mergeEnums(
                null, req.getEmployeeRoles());
        Set<MeetingType> meetingTypes = MeetingSearchCriteriaHelper.mergeEnums(
                null, req.getMeetingTypes());
        Set<String> meetingTitles = MeetingSearchCriteriaHelper.mergeNormalizedStrings(
                req.getMeetingTitle(), req.getMeetingTitles(), true);
        Set<String> aloneWithSet = MeetingSearchCriteriaHelper.normalizeAloneWith(
                null, req.getAloneWith());
        Set<MeetingConductStatus> conductedSet = MeetingSearchCriteriaHelper.mergeEnums(
                null, req.getMeetingConducted());

        boolean hasVerificationFilter = !verificationStatuses.isEmpty()
                || req.getVerifiedFromDate() != null
                || req.getVerifiedToDate() != null;

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. Default Status Scope (preserves legacy completed-only default when verification filters absent)
            if (hasVerificationFilter) {
                predicates.add(root.get("meetingStatus").in(Arrays.asList(MeetingStatus.COMPLETED, MeetingStatus.NOT_CONDUCTED)));
                predicates.add(cb.equal(root.get("status"), Status.ACTIVE));
            } else if ("completed".equalsIgnoreCase(statusFilter)) {
                predicates.add(cb.equal(root.get("meetingStatus"), MeetingStatus.COMPLETED));
                predicates.add(cb.equal(root.get("status"), Status.ACTIVE));
            } else if ("not_conducted".equalsIgnoreCase(statusFilter)) {
                predicates.add(cb.equal(root.get("meetingStatus"), MeetingStatus.NOT_CONDUCTED));
                predicates.add(cb.equal(root.get("status"), Status.ACTIVE));
            } else if ("all".equalsIgnoreCase(statusFilter)) {
                predicates.add(cb.notEqual(root.get("meetingStatus"), MeetingStatus.CANCELLED));
            } else {
                predicates.add(root.get("meetingStatus").in(Arrays.asList(MeetingStatus.SCHEDULED, MeetingStatus.RESCHEDULED)));
                predicates.add(cb.equal(root.get("status"), Status.ACTIVE));
            }

            Join<Meeting, Lead> leadJoin = MeetingSearchCriteriaHelper.getOrCreateLeftJoin(root, "lead");
            Join<Meeting, User> empJoin = MeetingSearchCriteriaHelper.getOrCreateLeftJoin(root, "assignedEmployee");

            // 2. Server-side RBAC ownership scope (independent AND condition)
            if (StringUtils.hasText(scopedEmployeeCode)) {
                predicates.add(cb.equal(empJoin.get("employeeCode"), scopedEmployeeCode.trim()));
            }

            // 3. Employee Filters
            if (!employeeCodes.isEmpty()) {
                predicates.add(cb.lower(cb.trim(empJoin.get("employeeCode"))).in(employeeCodes));
            }
            if (!employeeRoles.isEmpty()) {
                predicates.add(MeetingSearchCriteriaHelper.buildEmployeeRolePredicate(cb, empJoin, employeeRoles, true));
            }
            if (req.getSalesPersonId() != null) {
                predicates.add(cb.equal(empJoin.get("id"), req.getSalesPersonId()));
            }
            if (StringUtils.hasText(req.getSalesPersonName())) {
                String namePattern = MeetingSearchCriteriaHelper.escapeLikeLowerPattern(req.getSalesPersonName());
                Predicate firstMatch = cb.like(cb.lower(empJoin.get("firstName")), namePattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR);
                Predicate lastMatch = cb.like(cb.lower(empJoin.get("lastName")), namePattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR);
                Expression<String> fullExpr = cb.concat(cb.concat(cb.lower(empJoin.get("firstName")), " "), cb.lower(empJoin.get("lastName")));
                Predicate fullMatch = cb.like(fullExpr, namePattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR);
                predicates.add(cb.or(firstMatch, lastMatch, fullMatch));
            }

            // 4. Meeting Type & Title
            if (!meetingTypes.isEmpty()) {
                predicates.add(root.get("meetingType").in(meetingTypes));
            }
            if (!meetingTitles.isEmpty()) {
                List<Predicate> titlePredicates = new ArrayList<>();
                for (String title : meetingTitles) {
                    String titlePattern = MeetingSearchCriteriaHelper.escapeLikeLowerPattern(title);
                    if (titlePattern != null) {
                        titlePredicates.add(cb.like(cb.lower(root.get("meetingTitle")), titlePattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR));
                    }
                }
                if (!titlePredicates.isEmpty()) {
                    predicates.add(cb.or(titlePredicates.toArray(new Predicate[0])));
                }
            }

            // 5. Inclusive Meeting Date & Next Plan Date (LocalDate)
            MeetingSearchCriteriaHelper.applyLocalDateFilter(
                    predicates, cb, root.get("meetingDate"), null, req.getFromDate(), req.getToDate());
            MeetingSearchCriteriaHelper.applyLocalDateFilter(
                    predicates, cb, root.get("nextMeetingDate"), req.getNextPlanDate(), req.getNextPlanFromDate(), req.getNextPlanToDate());

            // 6. Meeting Conducted
            if (!conductedSet.isEmpty()) {
                predicates.add(root.get("meetingConducted").in(conductedSet));
            }

            // 7. Verification Join (strictly LEFT JOIN to preserve null verification rows when verification filters are absent)
            boolean needsVerifJoin = hasVerificationFilter
                    || !aloneWithSet.isEmpty()
                    || (effectiveSort != null && (effectiveSort.getOrderFor("verificationStatus") != null || effectiveSort.getOrderFor("verifiedAt") != null));

            Join<Meeting, MeetingVerification> verifJoin = needsVerifJoin
                    ? MeetingSearchCriteriaHelper.getOrCreateLeftJoin(root, "verification")
                    : null;

            if (!verificationStatuses.isEmpty() && verifJoin != null) {
                predicates.add(verifJoin.get("verificationStatus").in(verificationStatuses));
            }
            if ((req.getVerifiedFromDate() != null || req.getVerifiedToDate() != null) && verifJoin != null) {
                MeetingSearchCriteriaHelper.applyVerifiedAtRangeFilter(
                        predicates, cb, verifJoin.get("verifiedAt"), req.getVerifiedFromDate(), req.getVerifiedToDate());
            }
            if (!aloneWithSet.isEmpty() && verifJoin != null) {
                Predicate verifiedMatch = cb.and(
                        cb.isNotNull(verifJoin.get("id")),
                        cb.equal(verifJoin.get("verificationStatus"), VerificationStatus.VERIFIED),
                        cb.upper(verifJoin.get("aloneWith")).in(aloneWithSet)
                );
                Predicate meetingFallback = cb.and(
                        cb.or(cb.isNull(verifJoin.get("id")), cb.notEqual(verifJoin.get("verificationStatus"), VerificationStatus.VERIFIED)),
                        cb.upper(root.get("aloneWith")).in(aloneWithSet)
                );
                predicates.add(cb.or(verifiedMatch, meetingFallback));
            }

            // 8. Keyword Search (wildcard-escaped, case-insensitive)
            String kwPattern = MeetingSearchCriteriaHelper.escapeLikeLowerPattern(req.getKeyword());
            if (kwPattern != null) {
                Expression<String> fullExpr = cb.concat(cb.concat(cb.lower(empJoin.get("firstName")), " "), cb.lower(empJoin.get("lastName")));
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("meetingCode")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(leadJoin.get("clientName")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(leadJoin.get("leadCode")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(leadJoin.get("mobileNumber")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(empJoin.get("employeeCode")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(empJoin.get("firstName")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(empJoin.get("lastName")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(fullExpr, kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR)
                ));
            }

            // 9. Deterministic Criteria Sort (skipped on count queries; uses reusable LEFT JOINs)
            MeetingSearchCriteriaHelper.applyCriteriaSort(cb, query, effectiveSort, key ->
                    resolveProspectSortExpressions(key, root, leadJoin, empJoin, verifJoin)
            );

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static List<Expression<?>> resolveProspectSortExpressions(
            String key,
            jakarta.persistence.criteria.Root<Meeting> root,
            Join<Meeting, Lead> leadJoin,
            Join<Meeting, User> empJoin,
            Join<Meeting, MeetingVerification> verifJoin) {
        return switch (key) {
            case "id", "createdAt", "updatedAt", "meetingCode", "meetingNumber",
                 "meetingDate", "meetingTime", "nextMeetingDate", "meetingType",
                 "meetingStatus", "meetingConducted" -> List.of(root.get(key));
            case "nextPlanDate" -> List.of(root.get("nextMeetingDate"));
            case "verificationStatus" -> List.of((verifJoin != null ? verifJoin : MeetingSearchCriteriaHelper.<Meeting, MeetingVerification>getOrCreateLeftJoin(root, "verification")).get("verificationStatus"));
            case "verifiedAt" -> List.of((verifJoin != null ? verifJoin : MeetingSearchCriteriaHelper.<Meeting, MeetingVerification>getOrCreateLeftJoin(root, "verification")).get("verifiedAt"));
            case "clientName" -> List.of(leadJoin.get("clientName"));
            case "employeeName", "assignedEmployeeName" -> List.of(empJoin.get("firstName"), empJoin.get("lastName"));
            default -> List.of();
        };
    }

    public static Specification<Meeting> build(String keyword, String dateFilter, String statusFilter, Integer sequenceFilter) {
        return build(keyword, dateFilter, statusFilter, sequenceFilter, null, null, null, null);
    }

    public static Specification<Meeting> build(String keyword, String dateFilter, String statusFilter, Integer sequenceFilter,
                                               com.blueant_crm_erp.servicerequest.enums.VerificationStatus verificationStatus,
                                               Long salesPersonId,
                                               String salesPersonName,
                                               String salesPersonEmployeeCode) {
        Specification<Meeting> spec = Specification.where(null);

        // 1. Status Filter (Queue Rules)
        Specification<Meeting> statusSpec;
        if (verificationStatus != null) {
            if ("completed".equalsIgnoreCase(statusFilter)) {
                statusSpec = (root, query, cb) -> cb.and(
                    cb.equal(root.get("meetingStatus"), MeetingStatus.COMPLETED),
                    cb.equal(root.get("status"), com.blueant_crm_erp.common.enums.Status.ACTIVE)
                );
            } else if ("not_conducted".equalsIgnoreCase(statusFilter)) {
                statusSpec = (root, query, cb) -> cb.and(
                    cb.equal(root.get("meetingStatus"), MeetingStatus.NOT_CONDUCTED),
                    cb.equal(root.get("status"), com.blueant_crm_erp.common.enums.Status.ACTIVE)
                );
            } else if ("all".equalsIgnoreCase(statusFilter)) {
                // Exclude cancelled
                statusSpec = (root, query, cb) -> cb.notEqual(root.get("meetingStatus"), MeetingStatus.CANCELLED);
            } else {
                // When verificationStatus is specified, include both COMPLETED and NOT_CONDUCTED
                statusSpec = (root, query, cb) -> cb.and(
                    root.get("meetingStatus").in(Arrays.asList(MeetingStatus.COMPLETED, MeetingStatus.NOT_CONDUCTED)),
                    cb.equal(root.get("status"), com.blueant_crm_erp.common.enums.Status.ACTIVE)
                );
            }
        } else if ("completed".equalsIgnoreCase(statusFilter)) {
            statusSpec = (root, query, cb) -> cb.and(
                cb.equal(root.get("meetingStatus"), MeetingStatus.COMPLETED),
                cb.equal(root.get("status"), com.blueant_crm_erp.common.enums.Status.ACTIVE)
            );
        } else if ("not_conducted".equalsIgnoreCase(statusFilter)) {
            statusSpec = (root, query, cb) -> cb.and(
                cb.equal(root.get("meetingStatus"), MeetingStatus.NOT_CONDUCTED),
                cb.equal(root.get("status"), com.blueant_crm_erp.common.enums.Status.ACTIVE)
            );
        } else if ("all".equalsIgnoreCase(statusFilter)) {
            // Exclude cancelled
            statusSpec = (root, query, cb) -> cb.notEqual(root.get("meetingStatus"), MeetingStatus.CANCELLED);
        } else {
            // Default to Actionable Queue: SCHEDULED, RESCHEDULED
            List<MeetingStatus> actionableStatuses = Arrays.asList(MeetingStatus.SCHEDULED, MeetingStatus.RESCHEDULED);
            statusSpec = (root, query, cb) -> cb.and(
                root.get("meetingStatus").in(actionableStatuses),
                cb.equal(root.get("status"), com.blueant_crm_erp.common.enums.Status.ACTIVE)
            );
        }
        spec = spec.and(statusSpec);

        // 2. Date Filter
        if (dateFilter != null && !dateFilter.isBlank()) {
            LocalDate today = LocalDate.now();
            Specification<Meeting> dateSpec = null;
            switch (dateFilter.toLowerCase()) {
                case "today":
                    dateSpec = (root, query, cb) -> cb.equal(root.get("meetingDate"), today);
                    break;
                case "tomorrow":
                    dateSpec = (root, query, cb) -> cb.equal(root.get("meetingDate"), today.plusDays(1));
                    break;
                case "week":
                    // From today up to 7 days
                    dateSpec = (root, query, cb) -> cb.between(root.get("meetingDate"), today, today.plusDays(7));
                    break;
                case "upcoming":
                    dateSpec = (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("meetingDate"), today);
                    break;
                case "completed":
                case "all":
                    // No date restriction
                    break;
                default:
                    break;
            }
            if (dateSpec != null) {
                spec = spec.and(dateSpec);
            }
        }

        // 3. Sequence Filter
        if (sequenceFilter != null) {
            Specification<Meeting> seqSpec = (root, query, cb) -> cb.equal(root.get("meetingNumber"), sequenceFilter);
            spec = spec.and(seqSpec);
        }

        // 4. Keyword Search
        if (keyword != null && !keyword.isBlank()) {
            String likeKeyword = "%" + keyword.trim() + "%";
            Specification<Meeting> keywordSpec = (root, query, cb) -> cb.or(
                    cb.like(root.get("meetingCode"), likeKeyword),
                    cb.like(root.get("lead").get("clientName"), likeKeyword),
                    cb.like(root.get("lead").get("leadCode"), likeKeyword),
                    cb.like(root.get("lead").get("mobileNumber"), likeKeyword),
                    cb.like(root.get("assignedEmployee").get("employeeCode"), likeKeyword),
                    cb.like(root.get("assignedEmployee").get("firstName"), likeKeyword),
                    cb.like(root.get("assignedEmployee").get("lastName"), likeKeyword)
            );
            spec = spec.and(keywordSpec);
        }

        // 5. Verification Status Filter
        if (verificationStatus != null) {
            Specification<Meeting> verificationSpec = (root, query, cb) ->
                cb.equal(root.join("verification").get("verificationStatus"), verificationStatus);
            spec = spec.and(verificationSpec);
        }

        // 6. Sales Person ID Filter
        if (salesPersonId != null) {
            Specification<Meeting> salesPersonSpec = (root, query, cb) -> 
                cb.equal(root.get("assignedEmployee").get("id"), salesPersonId);
            spec = spec.and(salesPersonSpec);
        }

        // 7. Sales Person Name Filter
        if (salesPersonName != null && !salesPersonName.isBlank()) {
            String likeName = "%" + salesPersonName.trim() + "%";
            Specification<Meeting> nameSpec = (root, query, cb) -> cb.or(
                cb.like(root.get("assignedEmployee").get("firstName"), likeName),
                cb.like(root.get("assignedEmployee").get("lastName"), likeName)
            );
            spec = spec.and(nameSpec);
        }

        // 8. Sales Person Employee Code Filter
        if (salesPersonEmployeeCode != null && !salesPersonEmployeeCode.isBlank()) {
            Specification<Meeting> empCodeSpec = (root, query, cb) ->
                cb.equal(root.get("assignedEmployee").get("employeeCode"), salesPersonEmployeeCode);
            spec = spec.and(empCodeSpec);
        }

        return spec;
    }

    /**
     * Builds predicates shared between grouped dashboard aggregations and paginated
     * dashboard meeting queries. Uses explicit scoped employee IDs resolved server-side.
     */
    public static List<Predicate> buildDashboardPredicates(
            CriteriaBuilder cb,
            Root<Meeting> root,
            Join<Meeting, MeetingVerification> verifJoin,
            Set<Long> scopedEmployeeIds,
            MeetingDashboardRequest request) {
        List<Predicate> predicates = new ArrayList<>();
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            predicates.add(cb.disjunction());
            return predicates;
        }

        MeetingDashboardRequest req = request != null ? request : new MeetingDashboardRequest();
        Set<MeetingStatus> meetingStatuses = MeetingSearchCriteriaHelper.mergeEnums(
                req.getMeetingStatus(), req.getMeetingStatuses());
        Set<VerificationStatus> verificationStatuses = MeetingSearchCriteriaHelper.mergeEnums(
                req.getVerificationStatus(), req.getVerificationStatuses());
        Set<MeetingType> meetingTypes = MeetingSearchCriteriaHelper.mergeEnums(
                null, req.getMeetingTypes());
        Set<MeetingMode> meetingModes = SalesDashboardCriteria.resolveEligibleModes(req.getMeetingModes());
        boolean hasMeetingModeFilter = req.getMeetingModes() != null && !req.getMeetingModes().isEmpty();
        Set<MeetingConductStatus> conductedSet = MeetingSearchCriteriaHelper.mergeEnums(
                null, req.getMeetingConducted());

        predicates.add(cb.isFalse(root.get("deleted")));
        predicates.add(cb.equal(root.get("status"), Status.ACTIVE));
        predicates.add(root.get("assignedEmployee").get("id").in(scopedEmployeeIds));

        MeetingSearchCriteriaHelper.applyLocalDateFilter(
                predicates, cb, root.get("meetingDate"), null, req.getFromDate(), req.getToDate());

        if (!meetingStatuses.isEmpty()) {
            predicates.add(root.get("meetingStatus").in(meetingStatuses));
        }

        if (!verificationStatuses.isEmpty()) {
            Join<Meeting, MeetingVerification> effectiveVerif = verifJoin != null
                    ? verifJoin
                    : MeetingSearchCriteriaHelper.getOrCreateLeftJoin(root, "verification");
            predicates.add(effectiveVerif.get("verificationStatus").in(verificationStatuses));
        }

        if (!meetingTypes.isEmpty()) {
            predicates.add(root.get("meetingType").in(meetingTypes));
        }

        if (hasMeetingModeFilter) {
            if (meetingModes.isEmpty()) {
                predicates.add(cb.disjunction());
            } else {
                predicates.add(root.get("meetingMode").in(meetingModes));
            }
        }

        if (!conductedSet.isEmpty()) {
            predicates.add(root.get("meetingConducted").in(conductedSet));
        }

        String kwPattern = MeetingSearchCriteriaHelper.escapeLikeLowerPattern(req.getKeyword());
        if (kwPattern != null) {
            Join<Meeting, Lead> leadJoin = MeetingSearchCriteriaHelper.getOrCreateLeftJoin(root, "lead");
            Join<Meeting, User> empJoin = MeetingSearchCriteriaHelper.getOrCreateLeftJoin(root, "assignedEmployee");
            Expression<String> fullExpr = cb.trim(cb.concat(
                    cb.concat(cb.coalesce(cb.lower(empJoin.get("firstName")), ""), " "),
                    cb.coalesce(cb.lower(empJoin.get("lastName")), "")
            ));
            predicates.add(cb.or(
                    cb.like(cb.lower(root.get("meetingCode")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                    cb.like(cb.lower(leadJoin.get("clientName")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                    cb.like(cb.lower(leadJoin.get("leadCode")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                    cb.like(cb.lower(leadJoin.get("mobileNumber")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                    cb.like(cb.lower(empJoin.get("employeeCode")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                    cb.like(cb.lower(empJoin.get("firstName")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                    cb.like(cb.lower(empJoin.get("lastName")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                    cb.like(fullExpr, kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR)
            ));
        }

        return predicates;
    }

    /**
     * Read-only specification for paginated role-scoped Prospect Meeting dashboard lists.
     */
    public static Specification<Meeting> buildDashboardSearch(
            MeetingDashboardRequest request,
            Set<Long> scopedEmployeeIds,
            Sort effectiveSort) {
        return (root, query, cb) -> {
            List<Predicate> predicates = buildDashboardPredicates(cb, root, null, scopedEmployeeIds, request);

            MeetingSearchCriteriaHelper.applyCriteriaSort(cb, query, effectiveSort, key ->
                    resolveProspectSortExpressions(
                            key,
                            root,
                            MeetingSearchCriteriaHelper.getOrCreateLeftJoin(root, "lead"),
                            MeetingSearchCriteriaHelper.getOrCreateLeftJoin(root, "assignedEmployee"),
                            null
                    )
            );

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

}