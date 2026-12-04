package com.blueant_crm_erp.client.specification;

import com.blueant_crm_erp.client.dto.request.ClientMeetingVerificationSearchRequest;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.client.entity.ClientMeetingVerificationBusinessItem;
import com.blueant_crm_erp.client.enums.PcBusinessType;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.SalesRole;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.util.meeting.MeetingSearchCriteriaHelper;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * =============================================================================
 * Client Meeting Verification Specification
 * =============================================================================
 *
 * Dynamic JPA Specification for advanced search and filtering on Client Meeting
 * Verifications.
 *
 * Critical Data Integrity Guarantees:
 * 1. Strictly filters isCurrent = true on every query to eliminate historical duplicate rows.
 * 2. Uses LEFT JOIN on all associations to prevent accidental exclusion of nullable relationships.
 * 3. Uses EXISTS subquery for businessType filtering to prevent row multiplication/Cartesian products.
 * 4. Applies role-based ownership scoping server-side as an independent AND predicate.
 */
public final class ClientMeetingVerificationSpecification {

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
            "meetingStatus",
            "meetingConducted",
            "verificationStatus",
            "verifiedAt",
            "attemptNumber",
            "clientName",
            "employeeName",
            "assignedEmployeeName"
    );

    private ClientMeetingVerificationSpecification() {
    }

    public static Specification<ClientMeetingVerification> build(
            ClientMeetingVerificationSearchRequest request,
            Long scopedEmployeeId) {
        return build(request, scopedEmployeeId, Sort.unsorted());
    }

    public static Specification<ClientMeetingVerification> build(
            ClientMeetingVerificationSearchRequest request,
            Long scopedEmployeeId,
            Sort effectiveSort) {

        ClientMeetingVerificationSearchRequest req = request != null
                ? request
                : new ClientMeetingVerificationSearchRequest();

        Set<VerificationStatus> verificationStatuses = MeetingSearchCriteriaHelper.mergeEnums(
                req.getVerificationStatus(), req.getVerificationStatuses());
        Set<String> employeeCodes = MeetingSearchCriteriaHelper.mergeNormalizedStrings(
                req.getEmployeeCode(), req.getEmployeeCodes(), true);
        Set<SalesRole> employeeRoles = MeetingSearchCriteriaHelper.mergeEnums(
                req.getEmployeeRole(), req.getEmployeeRoles());
        Set<String> aloneWithSet = MeetingSearchCriteriaHelper.normalizeAloneWith(
                null, req.getAloneWith());
        Set<MeetingConductStatus> conductedSet = MeetingSearchCriteriaHelper.mergeEnums(
                null, req.getMeetingConducted());
        Set<String> businessTypes = MeetingSearchCriteriaHelper.mergeNormalizedStrings(
                req.getBusinessType(), req.getBusinessTypes(), false);

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. Mandatory data integrity invariant: filter only current verification attempts
            predicates.add(cb.isTrue(root.get("isCurrent")));

            // Reusable LEFT JOINs on parent associations
            Join<ClientMeetingVerification, ClientMeeting> meetingJoin =
                    MeetingSearchCriteriaHelper.getOrCreateLeftJoin(root, "clientMeeting");
            Join<ClientMeeting, Client> clientJoin =
                    MeetingSearchCriteriaHelper.getOrCreateLeftJoin(meetingJoin, "client");
            Join<ClientMeeting, User> employeeJoin =
                    MeetingSearchCriteriaHelper.getOrCreateLeftJoin(meetingJoin, "assignedEmployee");

            // Server-side ownership scoping for non-elevated callers (RM / SC) as independent AND predicate
            if (scopedEmployeeId != null) {
                predicates.add(cb.equal(employeeJoin.get("id"), scopedEmployeeId));
            }

            // 2. Verification Statuses (PENDING, VERIFIED, REJECTED)
            if (!verificationStatuses.isEmpty()) {
                predicates.add(root.get("verificationStatus").in(verificationStatuses));
            }

            // 3. Date Ranges (inclusive meetingDate, half-open verifiedAt, inclusive nextPlanDate)
            MeetingSearchCriteriaHelper.applyLocalDateFilter(
                    predicates, cb, meetingJoin.get("meetingDate"), null, req.getFromDate(), req.getToDate());
            MeetingSearchCriteriaHelper.applyVerifiedAtRangeFilter(
                    predicates, cb, root.get("verifiedAt"), req.getVerifiedFromDate(), req.getVerifiedToDate());
            MeetingSearchCriteriaHelper.applyLocalDateFilter(
                    predicates, cb, meetingJoin.get("nextPlanDate"), req.getNextPlanDate(), req.getNextPlanFromDate(), req.getNextPlanToDate());

            // 4. Meeting Code
            if (StringUtils.hasText(req.getMeetingCode())) {
                String pattern = MeetingSearchCriteriaHelper.escapeLikeLowerPattern(req.getMeetingCode());
                predicates.add(cb.like(cb.lower(meetingJoin.get("meetingCode")), pattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR));
            }

            // 5. Client Name
            if (StringUtils.hasText(req.getClientName())) {
                String pattern = MeetingSearchCriteriaHelper.escapeLikeLowerPattern(req.getClientName());
                predicates.add(cb.like(cb.lower(clientJoin.get("clientName")), pattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR));
            }

            // 6. Client Mobile Number
            if (StringUtils.hasText(req.getMobileNumber())) {
                String pattern = MeetingSearchCriteriaHelper.escapeLikeLowerPattern(req.getMobileNumber());
                predicates.add(cb.like(cb.lower(clientJoin.get("mobileNumber")), pattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR));
            }

            // 7. Employee Name
            if (StringUtils.hasText(req.getEmployeeName())) {
                String empPattern = MeetingSearchCriteriaHelper.escapeLikeLowerPattern(req.getEmployeeName());
                Predicate firstMatch = cb.like(cb.lower(employeeJoin.get("firstName")), empPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR);
                Predicate lastMatch = cb.like(cb.lower(employeeJoin.get("lastName")), empPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR);
                Expression<String> concatName = cb.concat(cb.concat(cb.lower(employeeJoin.get("firstName")), " "), cb.lower(employeeJoin.get("lastName")));
                Predicate fullMatch = cb.like(concatName, empPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR);
                predicates.add(cb.or(firstMatch, lastMatch, fullMatch));
            }

            // 8. Employee Codes (singular + plural OR)
            if (!employeeCodes.isEmpty()) {
                predicates.add(cb.lower(cb.trim(employeeJoin.get("employeeCode"))).in(employeeCodes));
            }

            // 9. Employee Roles (strict SC vs PC_COORDINATOR separation; SM returns 0 rows)
            if (!employeeRoles.isEmpty()) {
                predicates.add(MeetingSearchCriteriaHelper.buildEmployeeRolePredicate(cb, employeeJoin, employeeRoles, false));
            }

            // 10. Alone With (SELF / SOMEONE across verification override with fallback to ClientMeeting)
            if (!aloneWithSet.isEmpty()) {
                Expression<String> resolvedAloneWith = cb.<String>selectCase()
                        .when(cb.and(
                                cb.isNotNull(root.get("aloneWith")),
                                cb.notEqual(cb.trim(root.get("aloneWith")), "")),
                                root.get("aloneWith"))
                        .otherwise(meetingJoin.get("aloneWith"));
                predicates.add(cb.upper(cb.trim(resolvedAloneWith)).in(aloneWithSet));
            }

            // 11. Meeting Conducted (CONDUCTED / NOT_CONDUCTED)
            if (!conductedSet.isEmpty()) {
                predicates.add(meetingJoin.get("meetingConducted").in(conductedSet));
            }

            // 12. Business Generated (YES / NO)
            if (StringUtils.hasText(req.getBusinessGenerated())) {
                String bgVal = req.getBusinessGenerated().trim().toUpperCase();
                Predicate verifBg = cb.equal(cb.upper(root.get("businessGenerated")), bgVal);
                Predicate meetingBg = cb.equal(cb.upper(meetingJoin.get("businessGenerated")), bgVal);
                predicates.add(cb.or(verifBg, cb.and(cb.isNull(root.get("businessGenerated")), meetingBg)));
            }

            // 13. Business Types (OR across selected values using EXISTS subquery + legacy fallback)
            if (!businessTypes.isEmpty()) {
                List<Predicate> legacyPredicates = new ArrayList<>();

                Subquery<Long> itemSubquery = query.subquery(Long.class);
                Root<ClientMeetingVerificationBusinessItem> itemRoot = itemSubquery.from(ClientMeetingVerificationBusinessItem.class);
                itemSubquery.select(itemRoot.get("id"));
                Predicate correlation = cb.equal(itemRoot.get("verification"), root);

                List<Predicate> itemTypeMatches = new ArrayList<>();
                for (String rawType : businessTypes) {
                    String normalizedType = PcBusinessType.normalize(rawType);
                    String rawPattern = MeetingSearchCriteriaHelper.escapeLikeLowerPattern(rawType);
                    itemTypeMatches.add(cb.equal(cb.upper(itemRoot.get("businessType")), normalizedType.toUpperCase()));
                    if (rawPattern != null) {
                        itemTypeMatches.add(cb.like(cb.lower(itemRoot.get("businessType")), rawPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR));
                        legacyPredicates.add(cb.like(cb.lower(root.get("businessTypes")), rawPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR));
                        legacyPredicates.add(cb.like(cb.lower(root.get("investmentType")), rawPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR));
                        legacyPredicates.add(cb.like(cb.lower(meetingJoin.get("businessTypes")), rawPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR));
                    }
                }
                itemSubquery.where(cb.and(correlation, cb.or(itemTypeMatches.toArray(new Predicate[0]))));

                List<Predicate> combined = new ArrayList<>();
                combined.add(cb.exists(itemSubquery));
                combined.addAll(legacyPredicates);
                predicates.add(cb.or(combined.toArray(new Predicate[0])));
            }

            // 14. General Keyword Filter (includes clients.client_code; wildcard escaped; no tokenization)
            String kwPattern = MeetingSearchCriteriaHelper.escapeLikeLowerPattern(req.getKeyword());
            if (kwPattern != null) {
                Expression<String> concatName = cb.concat(cb.concat(cb.lower(employeeJoin.get("firstName")), " "), cb.lower(employeeJoin.get("lastName")));
                predicates.add(cb.or(
                        cb.like(cb.lower(meetingJoin.get("meetingCode")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(clientJoin.get("clientCode")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(clientJoin.get("clientName")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(clientJoin.get("mobileNumber")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(employeeJoin.get("employeeCode")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(employeeJoin.get("firstName")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(cb.lower(employeeJoin.get("lastName")), kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR),
                        cb.like(concatName, kwPattern, MeetingSearchCriteriaHelper.LIKE_ESCAPE_CHAR)
                ));
            }

            // 15. Deterministic Criteria Sort (skipped on count queries; uses reusable LEFT JOINs)
            MeetingSearchCriteriaHelper.applyCriteriaSort(cb, query, effectiveSort, key ->
                    resolveClientSortExpressions(key, root, meetingJoin, clientJoin, employeeJoin)
            );

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static List<Expression<?>> resolveClientSortExpressions(
            String key,
            Root<ClientMeetingVerification> root,
            Join<ClientMeetingVerification, ClientMeeting> meetingJoin,
            Join<ClientMeeting, Client> clientJoin,
            Join<ClientMeeting, User> employeeJoin) {
        return switch (key) {
            case "id", "createdAt", "updatedAt", "verificationStatus", "verifiedAt", "attemptNumber" ->
                    List.of(root.get(key));
            case "meetingCode", "meetingNumber", "meetingDate", "meetingTime",
                 "meetingStatus", "meetingConducted", "nextPlanDate" ->
                    List.of(meetingJoin.get(key));
            case "nextMeetingDate" -> List.of(meetingJoin.get("nextPlanDate"));
            case "clientName" -> List.of(clientJoin.get("clientName"));
            case "employeeName", "assignedEmployeeName" ->
                    List.of(employeeJoin.get("firstName"), employeeJoin.get("lastName"));
            default -> List.of();
        };
    }
}
