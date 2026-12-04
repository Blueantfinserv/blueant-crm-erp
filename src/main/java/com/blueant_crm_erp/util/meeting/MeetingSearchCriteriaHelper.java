package com.blueant_crm_erp.util.meeting;

import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.meeting.enums.SalesRole;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.user.entity.Designation;
import com.blueant_crm_erp.user.entity.User;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/**
 * Shared validation, normalization, Criteria LEFT JOIN reuse, and safe sort-translation
 * utilities for Phase 2 server-side filtering and pagination across Prospect and Client searches.
 */
public final class MeetingSearchCriteriaHelper {

    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_FILTER_LIST_SIZE = 50;
    public static final char LIKE_ESCAPE_CHAR = '\\';

    private MeetingSearchCriteriaHelper() {
    }

    public static Pageable validatePageBounds(Pageable pageable) {
        if (pageable == null || pageable.isUnpaged()) {
            return PageRequest.of(0, 20);
        }
        if (pageable.getPageNumber() < 0) {
            throw new BadRequestException("Page number must be zero or positive.");
        }
        if (pageable.getPageSize() < 1 || pageable.getPageSize() > MAX_PAGE_SIZE) {
            throw new BadRequestException("Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
        return pageable;
    }

    public static Sort validateAndBuildSort(
            Sort requestedSort,
            Set<String> allowedProperties,
            Sort defaultUnsortedSort) {
        if (requestedSort == null || requestedSort.isUnsorted()) {
            return defaultUnsortedSort;
        }
        for (Sort.Order order : requestedSort) {
            String property = order.getProperty();
            if (!allowedProperties.contains(property)) {
                throw new BadRequestException("Unsupported sort property: " + property);
            }
        }
        if (requestedSort.getOrderFor("id") == null) {
            return requestedSort.and(Sort.by(Sort.Direction.DESC, "id"));
        }
        return requestedSort;
    }

    public static String escapeLikeLowerPattern(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        String escaped = lower
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }

    public static Set<String> mergeNormalizedStrings(String single, Collection<String> list, boolean toLower) {
        Set<String> merged = new LinkedHashSet<>();
        addNormalizedString(merged, single, toLower);
        if (list != null) {
            if (list.size() > MAX_FILTER_LIST_SIZE) {
                throw new BadRequestException("Filter list size cannot exceed " + MAX_FILTER_LIST_SIZE + " values.");
            }
            for (String item : list) {
                addNormalizedString(merged, item, toLower);
            }
        }
        return merged;
    }

    private static void addNormalizedString(Set<String> target, String value, boolean toLower) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        String trimmed = value.trim();
        target.add(toLower ? trimmed.toLowerCase(Locale.ROOT) : trimmed);
    }

    public static <E extends Enum<E>> Set<E> mergeEnums(E single, Collection<E> list) {
        Set<E> merged = new LinkedHashSet<>();
        if (single != null) {
            merged.add(single);
        }
        if (list != null) {
            if (list.size() > MAX_FILTER_LIST_SIZE) {
                throw new BadRequestException("Filter list size cannot exceed " + MAX_FILTER_LIST_SIZE + " values.");
            }
            for (E item : list) {
                if (item != null) {
                    merged.add(item);
                }
            }
        }
        return merged;
    }

    public static Set<String> normalizeAloneWith(String single, Collection<String> list) {
        Set<String> normalized = new LinkedHashSet<>();
        addAloneWithToken(normalized, single);
        if (list != null) {
            if (list.size() > MAX_FILTER_LIST_SIZE) {
                throw new BadRequestException("aloneWith list cannot exceed " + MAX_FILTER_LIST_SIZE + " values.");
            }
            for (String item : list) {
                addAloneWithToken(normalized, item);
            }
        }
        return normalized;
    }

    private static void addAloneWithToken(Set<String> target, String raw) {
        if (!StringUtils.hasText(raw)) {
            return;
        }
        String token = raw.trim().toUpperCase(Locale.ROOT);
        if ("SOMEONE_ELSE".equals(token)) {
            token = "SOMEONE";
        }
        if (!"SELF".equals(token) && !"SOMEONE".equals(token)) {
            throw new BadRequestException("Invalid aloneWith filter value: " + raw.trim() + ". Allowed values: SELF, SOMEONE.");
        }
        target.add(token);
    }

    public static void validateDateRange(LocalDate fromDate, LocalDate toDate, String rangeLabel) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BadRequestException(rangeLabel + " fromDate cannot be after toDate.");
        }
    }

    public static void applyLocalDateFilter(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Path<LocalDate> datePath,
            LocalDate exactDate,
            LocalDate fromDate,
            LocalDate toDate) {
        if (exactDate != null) {
            predicates.add(cb.equal(datePath, exactDate));
        }
        if (fromDate != null) {
            predicates.add(cb.greaterThanOrEqualTo(datePath, fromDate));
        }
        if (toDate != null) {
            predicates.add(cb.lessThanOrEqualTo(datePath, toDate));
        }
    }

    public static void applyVerifiedAtRangeFilter(
            List<Predicate> predicates,
            CriteriaBuilder cb,
            Path<LocalDateTime> verifiedAtPath,
            LocalDate verifiedFromDate,
            LocalDate verifiedToDate) {
        if (verifiedFromDate != null) {
            predicates.add(cb.greaterThanOrEqualTo(verifiedAtPath, verifiedFromDate.atStartOfDay()));
        }
        if (verifiedToDate != null) {
            if (verifiedToDate.isBefore(LocalDate.MAX)) {
                predicates.add(cb.lessThan(verifiedAtPath, verifiedToDate.plusDays(1).atStartOfDay()));
            } else {
                predicates.add(cb.lessThanOrEqualTo(verifiedAtPath, LocalDateTime.MAX));
            }
        }
    }

    @SuppressWarnings("unchecked")
    public static <X, Y> Join<X, Y> getOrCreateLeftJoin(From<?, X> from, String attributeName) {
        for (Join<?, ?> existing : from.getJoins()) {
            if (attributeName.equals(existing.getAttribute().getName())
                    && existing.getJoinType() == JoinType.LEFT) {
                return (Join<X, Y>) existing;
            }
        }
        return from.join(attributeName, JoinType.LEFT);
    }

    /**
     * Builds the role filter predicate for RM, SC, SM, OTHER.
     * Strictly separates SC (SALES_COORDINATOR / DESIG_SC) from PC_COORDINATOR / DESIG_PC.
     */
    public static Predicate buildEmployeeRolePredicate(
            CriteriaBuilder cb,
            Join<?, User> employeeJoin,
            Set<SalesRole> roles,
            boolean allowSalesManager) {
        Join<User, Role> roleJoin = getOrCreateLeftJoin(employeeJoin, "role");
        Join<User, Designation> designationJoin = getOrCreateLeftJoin(employeeJoin, "designation");

        List<Predicate> perRolePredicates = new ArrayList<>();
        for (SalesRole role : roles) {
            if (role == SalesRole.RM) {
                Predicate rmRole = cb.or(
                        cb.equal(cb.upper(roleJoin.get("code")), "RELATIONSHIP_MANAGER"),
                        cb.equal(cb.upper(roleJoin.get("code")), "ROLE_RELATIONSHIP_MANAGER")
                );
                Predicate rmDesig = cb.equal(cb.upper(designationJoin.get("code")), "RM");
                perRolePredicates.add(cb.or(rmRole, rmDesig));
            } else if (role == SalesRole.SC) {
                Predicate scRole = cb.or(
                        cb.equal(cb.upper(roleJoin.get("code")), "SALES_COORDINATOR"),
                        cb.equal(cb.upper(roleJoin.get("code")), "ROLE_SALES_COORDINATOR")
                );
                Predicate scDesig = cb.equal(cb.upper(designationJoin.get("code")), "SC");
                perRolePredicates.add(cb.or(scRole, scDesig));
            } else if (role == SalesRole.SM && allowSalesManager) {
                Predicate smRole = cb.or(
                        cb.equal(cb.upper(roleJoin.get("code")), "SALES_MANAGER"),
                        cb.equal(cb.upper(roleJoin.get("code")), "ROLE_SALES_MANAGER")
                );
                Predicate smDesig = cb.equal(cb.upper(designationJoin.get("code")), "SM");
                perRolePredicates.add(cb.or(smRole, smDesig));
            } else {
                perRolePredicates.add(cb.disjunction());
            }
        }
        return cb.or(perRolePredicates.toArray(new Predicate[0]));
    }

    public static boolean isCountQuery(CriteriaQuery<?> query) {
        if (query == null) {
            return false;
        }
        Class<?> resultType = query.getResultType();
        return resultType == Long.class || resultType == long.class;
    }

    public static void applyCriteriaSort(
            CriteriaBuilder cb,
            CriteriaQuery<?> query,
            Sort effectiveSort,
            Function<String, List<Expression<?>>> pathResolver) {
        if (isCountQuery(query) || effectiveSort == null || effectiveSort.isUnsorted()) {
            return;
        }
        List<Order> orders = new ArrayList<>();
        for (Sort.Order sortOrder : effectiveSort) {
            List<Expression<?>> expressions = pathResolver.apply(sortOrder.getProperty());
            if (expressions == null || expressions.isEmpty()) {
                throw new BadRequestException("Unsupported sort property: " + sortOrder.getProperty());
            }
            for (Expression<?> expr : expressions) {
                orders.add(sortOrder.isAscending() ? cb.asc(expr) : cb.desc(expr));
            }
        }
        if (!orders.isEmpty()) {
            query.orderBy(orders);
        }
    }
}
