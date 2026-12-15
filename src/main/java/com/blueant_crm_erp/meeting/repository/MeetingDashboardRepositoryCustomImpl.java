package com.blueant_crm_erp.meeting.repository;

import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.lead.enums.LeadPriority;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeConversionPeriodProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeMeetingAggregateProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeMeetingPeriodProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeProspectAggregateProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeSalesScopeAggregateProjection;
import com.blueant_crm_erp.meeting.dto.request.ConversionDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest.ProspectBucket;
import com.blueant_crm_erp.meeting.dto.response.ConversionDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.ProspectDashboardItemResponse;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.specification.MeetingSearchSpecification;
import com.blueant_crm_erp.meeting.specification.SalesDashboardCriteria;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import com.blueant_crm_erp.util.date.DateTimeUtil;
import com.blueant_crm_erp.util.meeting.MeetingSearchCriteriaHelper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Executes bounded single-query grouped aggregations across Prospect Meetings,
 * eligible Prospects, and Lead conversion events without N+1 queries.
 */
@Repository
public class MeetingDashboardRepositoryCustomImpl implements MeetingDashboardRepositoryCustom {

    private static final String ASSIGNMENT_DATE_EXPR = "COALESCE(l.assignment_date, DATE(l.assigned_at))";
    private static final String LAST_UPDATED_EXPR =
            "CASE WHEN COALESCE(mt.has_active_task, 0) = 1 " +
            "THEN COALESCE(mt.last_verified_date, " + ASSIGNMENT_DATE_EXPR + ") " +
            "ELSE " + ASSIGNMENT_DATE_EXPR + " END";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<EmployeeMeetingAggregateProjection> aggregateDashboardMetricsByEmployee(
            Set<Long> scopedEmployeeIds,
            MeetingDashboardRequest request) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return List.of();
        }

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<EmployeeMeetingAggregateProjection> cq = cb.createQuery(EmployeeMeetingAggregateProjection.class);
        Root<Meeting> root = cq.from(Meeting.class);
        Join<Meeting, MeetingVerification> verifJoin = MeetingSearchCriteriaHelper.getOrCreateLeftJoin(root, "verification");

        List<Predicate> predicates = MeetingSearchSpecification.buildDashboardPredicates(
                cb, root, verifJoin, scopedEmployeeIds, request);

        Expression<Long> employeeIdExpr = root.get("assignedEmployee").get("id");
        Expression<Long> totalExpr = cb.count(root.get("id"));

        Expression<Long> scheduledExpr = sumWhen(cb, cb.equal(root.get("meetingStatus"), MeetingStatus.SCHEDULED));
        Expression<Long> completedExpr = sumWhen(cb, cb.equal(root.get("meetingStatus"), MeetingStatus.COMPLETED));
        Expression<Long> rescheduledExpr = sumWhen(cb, cb.equal(root.get("meetingStatus"), MeetingStatus.RESCHEDULED));
        Expression<Long> cancelledExpr = sumWhen(cb, cb.equal(root.get("meetingStatus"), MeetingStatus.CANCELLED));
        Expression<Long> noShowExpr = sumWhen(cb, cb.equal(root.get("meetingStatus"), MeetingStatus.NO_SHOW));
        Expression<Long> notConductedExpr = sumWhen(cb, cb.equal(root.get("meetingStatus"), MeetingStatus.NOT_CONDUCTED));

        Expression<Long> pendingVerifExpr = sumWhen(cb, cb.equal(verifJoin.get("verificationStatus"), VerificationStatus.PENDING));
        Expression<Long> verifiedExpr = sumWhen(cb, cb.equal(verifJoin.get("verificationStatus"), VerificationStatus.VERIFIED));
        Expression<Long> rejectedExpr = sumWhen(cb, cb.equal(verifJoin.get("verificationStatus"), VerificationStatus.REJECTED));
        Expression<Long> clarificationExpr = sumWhen(cb, cb.equal(verifJoin.get("verificationStatus"), VerificationStatus.CLARIFICATION));

        cq.select(cb.construct(
                EmployeeMeetingAggregateProjection.class,
                employeeIdExpr,
                totalExpr,
                scheduledExpr,
                completedExpr,
                rescheduledExpr,
                cancelledExpr,
                noShowExpr,
                notConductedExpr,
                pendingVerifExpr,
                verifiedExpr,
                rejectedExpr,
                clarificationExpr
        ));
        cq.where(predicates.toArray(new Predicate[0]));
        cq.groupBy(employeeIdExpr);

        return entityManager.createQuery(cq).getResultList();
    }

    @Override
    public List<EmployeeSalesScopeAggregateProjection> aggregateSalesScopeMetricsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            LocalDate fourPlusFromDate,
            LocalDate fourPlusToDate,
            List<String> eligibleModeNames,
            String keyword) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return List.of();
        }

        Map<String, Object> params = new LinkedHashMap<>();
        String prospectBranch = buildProspectAggregateBranchSql(
                scopedEmployeeIds, today, fourPlusFromDate, fourPlusToDate, eligibleModeNames, keyword, params);
        String meetingBranch = buildMeetingPeriodBranchSql(
                scopedEmployeeIds, today, eligibleModeNames, keyword, params);
        String conversionBranch = buildConversionPeriodBranchSql(
                scopedEmployeeIds, today, keyword, params);

        String sql = "SELECT t.emp_id, " +
                "COALESCE(SUM(t.total_leads), 0), " +
                "COALESCE(SUM(t.pending_leads), 0), " +
                "COALESCE(SUM(t.overdue_leads), 0), " +
                "COALESCE(SUM(t.not_met_30d), 0), " +
                "COALESCE(SUM(t.once_met_30d), 0), " +
                "COALESCE(SUM(t.twice_more_30d), 0), " +
                "COALESCE(SUM(t.four_plus), 0), " +
                "COALESCE(SUM(t.m_today), 0), " +
                "COALESCE(SUM(t.m_week), 0), " +
                "COALESCE(SUM(t.m_this_month), 0), " +
                "COALESCE(SUM(t.m_last_month), 0), " +
                "COALESCE(SUM(t.m_0), 0), " +
                "COALESCE(SUM(t.m_1), 0), " +
                "COALESCE(SUM(t.m_2), 0), " +
                "COALESCE(SUM(t.m_3), 0), " +
                "COALESCE(SUM(t.c_week), 0), " +
                "COALESCE(SUM(t.c_this_month), 0), " +
                "COALESCE(SUM(t.c_last_month), 0), " +
                "COALESCE(SUM(t.c_0), 0), " +
                "COALESCE(SUM(t.c_1), 0), " +
                "COALESCE(SUM(t.c_2), 0), " +
                "COALESCE(SUM(t.c_3), 0), " +
                "COALESCE(SUM(t.pending_task), 0) " +
                "FROM (" +
                prospectBranch + " UNION ALL " + meetingBranch + " UNION ALL " + conversionBranch +
                ") t GROUP BY t.emp_id";

        Query query = entityManager.createNativeQuery(sql);
        bindParameters(query, params);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<EmployeeSalesScopeAggregateProjection> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new EmployeeSalesScopeAggregateProjection(
                    toNullableLong(row[0]),
                    toLong(row[1]),
                    toLong(row[2]),
                    toLong(row[3]),
                    toLong(row[4]),
                    toLong(row[5]),
                    toLong(row[6]),
                    toLong(row[7]),
                    toLong(row[8]),
                    toLong(row[9]),
                    toLong(row[10]),
                    toLong(row[11]),
                    toLong(row[12]),
                    toLong(row[13]),
                    toLong(row[14]),
                    toLong(row[15]),
                    toLong(row[16]),
                    toLong(row[17]),
                    toLong(row[18]),
                    toLong(row[19]),
                    toLong(row[20]),
                    toLong(row[21]),
                    toLong(row[22]),
                    toLong(row[23])
            ));
        }
        return result;
    }

    private String buildProspectAggregateBranchSql(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            LocalDate fourPlusFromDate,
            LocalDate fourPlusToDate,
            List<String> eligibleModeNames,
            String keyword,
            Map<String, Object> params) {
        String baseFromWhere = buildProspectFromAndWhere(
                scopedEmployeeIds, today, fourPlusFromDate, fourPlusToDate, eligibleModeNames, keyword, params);
        params.put("cutoff15", Date.valueOf(DateTimeUtil.overdueCutoff15Days(today)));
        String overdueCondition = "(" + LAST_UPDATED_EXPR + " IS NOT NULL AND " + LAST_UPDATED_EXPR + " < :cutoff15)";
        String pendingCondition = "(" + LAST_UPDATED_EXPR + " IS NULL OR " + LAST_UPDATED_EXPR + " >= :cutoff15)";

        return "SELECT l.assigned_sales_person_id AS emp_id, " +
                "COUNT(DISTINCT l.id) AS total_leads, " +
                "COALESCE(SUM(CASE WHEN " + pendingCondition + " THEN 1 ELSE 0 END), 0) AS pending_leads, " +
                "COALESCE(SUM(CASE WHEN " + overdueCondition + " THEN 1 ELSE 0 END), 0) AS overdue_leads, " +
                "COALESCE(SUM(CASE WHEN COALESCE(mt.completed_30d_count, 0) = 0 THEN 1 ELSE 0 END), 0) AS not_met_30d, " +
                "COALESCE(SUM(CASE WHEN COALESCE(mt.completed_30d_count, 0) = 1 THEN 1 ELSE 0 END), 0) AS once_met_30d, " +
                "COALESCE(SUM(CASE WHEN COALESCE(mt.completed_30d_count, 0) >= 2 THEN 1 ELSE 0 END), 0) AS twice_more_30d, " +
                "COALESCE(SUM(CASE WHEN COALESCE(mt.completed_four_plus_count, 0) >= 4 THEN 1 ELSE 0 END), 0) AS four_plus, " +
                "0 AS m_today, 0 AS m_week, 0 AS m_this_month, 0 AS m_last_month, " +
                "0 AS m_0, 0 AS m_1, 0 AS m_2, 0 AS m_3, " +
                "0 AS c_week, 0 AS c_this_month, 0 AS c_last_month, " +
                "0 AS c_0, 0 AS c_1, 0 AS c_2, 0 AS c_3, " +
                "COALESCE(SUM(" + pendingTaskExpr(pendingCondition) + "), 0) AS pending_task " +
                baseFromWhere +
                " GROUP BY l.assigned_sales_person_id";
    }

    private String buildMeetingPeriodBranchSql(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            List<String> eligibleModeNames,
            String keyword,
            Map<String, Object> params) {
        LocalDate weekStart = DateTimeUtil.startOfWeekMonday(today);
        LocalDate weekEnd = DateTimeUtil.endOfWeekSunday(today);
        List<YearMonth> months = DateTimeUtil.last4CalendarMonths(today);
        LocalDate m0Start = months.get(0).atDay(1);
        LocalDate m0End = months.get(0).atEndOfMonth();
        LocalDate m1Start = months.get(1).atDay(1);
        LocalDate m1End = months.get(1).atEndOfMonth();
        LocalDate m2Start = months.get(2).atDay(1);
        LocalDate m2End = months.get(2).atEndOfMonth();
        LocalDate m3Start = months.get(3).atDay(1);
        LocalDate m3End = months.get(3).atEndOfMonth();

        LocalDate rangeStart = weekStart.isBefore(m0Start) ? weekStart : m0Start;
        LocalDate rangeEnd = weekEnd.isAfter(m3End) ? weekEnd : m3End;

        params.put("scopedIds", scopedEmployeeIds);
        params.put("eligibleModes", effectiveModes(eligibleModeNames));
        params.put("today", Date.valueOf(today));
        params.put("mWeekStart", Date.valueOf(weekStart));
        params.put("mWeekEnd", Date.valueOf(weekEnd));
        params.put("m0Start", Date.valueOf(m0Start));
        params.put("m0End", Date.valueOf(m0End));
        params.put("m1Start", Date.valueOf(m1Start));
        params.put("m1End", Date.valueOf(m1End));
        params.put("m2Start", Date.valueOf(m2Start));
        params.put("m2End", Date.valueOf(m2End));
        params.put("m3Start", Date.valueOf(m3Start));
        params.put("m3End", Date.valueOf(m3End));
        params.put("mRangeStart", Date.valueOf(rangeStart));
        params.put("mRangeEnd", Date.valueOf(rangeEnd));

        StringBuilder sql = new StringBuilder();
        sql.append("SELECT m.assigned_employee_id AS emp_id, ");
        sql.append("0 AS total_leads, 0 AS pending_leads, 0 AS overdue_leads, ");
        sql.append("0 AS not_met_30d, 0 AS once_met_30d, 0 AS twice_more_30d, 0 AS four_plus, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date = :today THEN 1 ELSE 0 END), 0) AS m_today, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :mWeekStart AND :mWeekEnd THEN 1 ELSE 0 END), 0) AS m_week, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m3Start AND :m3End THEN 1 ELSE 0 END), 0) AS m_this_month, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m2Start AND :m2End THEN 1 ELSE 0 END), 0) AS m_last_month, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m0Start AND :m0End THEN 1 ELSE 0 END), 0) AS m_0, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m1Start AND :m1End THEN 1 ELSE 0 END), 0) AS m_1, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m2Start AND :m2End THEN 1 ELSE 0 END), 0) AS m_2, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m3Start AND :m3End THEN 1 ELSE 0 END), 0) AS m_3, ");
        sql.append("0 AS c_week, 0 AS c_this_month, 0 AS c_last_month, ");
        sql.append("0 AS c_0, 0 AS c_1, 0 AS c_2, 0 AS c_3, ");
        sql.append("0 AS pending_task ");
        sql.append("FROM meetings m ");
        sql.append("LEFT JOIN leads l ON l.id = m.lead_id ");
        sql.append("LEFT JOIN users sp ON sp.id = m.assigned_employee_id ");
        sql.append("WHERE m.is_deleted = 0 AND m.status = 'ACTIVE' ");
        sql.append("AND m.assigned_employee_id IN (:scopedIds) ");
        sql.append("AND m.meeting_status = 'COMPLETED' ");
        sql.append("AND m.meeting_conducted = 'CONDUCTED' ");
        sql.append("AND m.meeting_mode IN (:eligibleModes) ");
        sql.append("AND m.meeting_date >= :mRangeStart AND m.meeting_date <= :mRangeEnd ");

        String kw = escapeLikeBangLower(keyword);
        if (kw != null) {
            params.put("kw", kw);
            sql.append("AND (LOWER(m.meeting_code) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(l.client_name, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(l.lead_code, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(l.mobile_number, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(sp.employee_code, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(sp.first_name, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(sp.last_name, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))) LIKE :kw ESCAPE '!') ");
        }
        sql.append("GROUP BY m.assigned_employee_id");
        return sql.toString();
    }

    private String buildConversionPeriodBranchSql(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            String keyword,
            Map<String, Object> params) {
        LocalDate weekStart = DateTimeUtil.startOfWeekMonday(today);
        LocalDate weekEnd = DateTimeUtil.endOfWeekSunday(today);
        List<YearMonth> months = DateTimeUtil.last4CalendarMonths(today);
        LocalDate m0Start = months.get(0).atDay(1);
        LocalDate m0End = months.get(0).atEndOfMonth();
        LocalDate m1Start = months.get(1).atDay(1);
        LocalDate m1End = months.get(1).atEndOfMonth();
        LocalDate m2Start = months.get(2).atDay(1);
        LocalDate m2End = months.get(2).atEndOfMonth();
        LocalDate m3Start = months.get(3).atDay(1);
        LocalDate m3End = months.get(3).atEndOfMonth();

        LocalDate rangeStart = weekStart.isBefore(m0Start) ? weekStart : m0Start;
        LocalDate rangeEnd = weekEnd.isAfter(m3End) ? weekEnd : m3End;

        params.put("cWeekStartDt", Timestamp.valueOf(weekStart.atStartOfDay()));
        params.put("cWeekEndExclDt", Timestamp.valueOf(weekEnd.plusDays(1).atStartOfDay()));
        params.put("c0StartDt", Timestamp.valueOf(m0Start.atStartOfDay()));
        params.put("c0EndExclDt", Timestamp.valueOf(m0End.plusDays(1).atStartOfDay()));
        params.put("c1StartDt", Timestamp.valueOf(m1Start.atStartOfDay()));
        params.put("c1EndExclDt", Timestamp.valueOf(m1End.plusDays(1).atStartOfDay()));
        params.put("c2StartDt", Timestamp.valueOf(m2Start.atStartOfDay()));
        params.put("c2EndExclDt", Timestamp.valueOf(m2End.plusDays(1).atStartOfDay()));
        params.put("c3StartDt", Timestamp.valueOf(m3Start.atStartOfDay()));
        params.put("c3EndExclDt", Timestamp.valueOf(m3End.plusDays(1).atStartOfDay()));

        String baseFromWhere = buildConversionFromAndWhere(
                scopedEmployeeIds, rangeStart, rangeEnd, keyword, params);

        return "SELECT l.converted_sales_person_id AS emp_id, " +
                "0 AS total_leads, 0 AS pending_leads, 0 AS overdue_leads, " +
                "0 AS not_met_30d, 0 AS once_met_30d, 0 AS twice_more_30d, 0 AS four_plus, " +
                "0 AS m_today, 0 AS m_week, 0 AS m_this_month, 0 AS m_last_month, " +
                "0 AS m_0, 0 AS m_1, 0 AS m_2, 0 AS m_3, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :cWeekStartDt AND l.converted_at < :cWeekEndExclDt THEN 1 ELSE 0 END), 0) AS c_week, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :c3StartDt AND l.converted_at < :c3EndExclDt THEN 1 ELSE 0 END), 0) AS c_this_month, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :c2StartDt AND l.converted_at < :c2EndExclDt THEN 1 ELSE 0 END), 0) AS c_last_month, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :c0StartDt AND l.converted_at < :c0EndExclDt THEN 1 ELSE 0 END), 0) AS c_0, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :c1StartDt AND l.converted_at < :c1EndExclDt THEN 1 ELSE 0 END), 0) AS c_1, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :c2StartDt AND l.converted_at < :c2EndExclDt THEN 1 ELSE 0 END), 0) AS c_2, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :c3StartDt AND l.converted_at < :c3EndExclDt THEN 1 ELSE 0 END), 0) AS c_3, " +
                "0 AS pending_task " +
                baseFromWhere +
                " GROUP BY l.converted_sales_person_id";
    }

    @Override
    public List<EmployeeProspectAggregateProjection> aggregateProspectMetricsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            LocalDate fourPlusFromDate,
            LocalDate fourPlusToDate,
            List<String> eligibleModeNames,
            String keyword) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return List.of();
        }

        Map<String, Object> params = new LinkedHashMap<>();
        String baseFromWhere = buildProspectFromAndWhere(
                scopedEmployeeIds, today, fourPlusFromDate, fourPlusToDate, eligibleModeNames, keyword, params);
        params.put("cutoff15", Date.valueOf(DateTimeUtil.overdueCutoff15Days(today)));

        String overdueCondition = "(" + LAST_UPDATED_EXPR + " IS NOT NULL AND " + LAST_UPDATED_EXPR + " < :cutoff15)";
        String pendingCondition = "(" + LAST_UPDATED_EXPR + " IS NULL OR " + LAST_UPDATED_EXPR + " >= :cutoff15)";

        String sql = "SELECT l.assigned_sales_person_id AS emp_id, " +
                "COUNT(DISTINCT l.id) AS total_leads, " +
                "COALESCE(SUM(CASE WHEN " + pendingCondition + " THEN 1 ELSE 0 END), 0) AS pending_leads, " +
                "COALESCE(SUM(CASE WHEN " + overdueCondition + " THEN 1 ELSE 0 END), 0) AS overdue_leads, " +
                "COALESCE(SUM(CASE WHEN COALESCE(mt.completed_30d_count, 0) = 0 THEN 1 ELSE 0 END), 0) AS not_met_30d, " +
                "COALESCE(SUM(CASE WHEN COALESCE(mt.completed_30d_count, 0) = 1 THEN 1 ELSE 0 END), 0) AS once_met_30d, " +
                "COALESCE(SUM(CASE WHEN COALESCE(mt.completed_30d_count, 0) >= 2 THEN 1 ELSE 0 END), 0) AS twice_more_30d, " +
                "COALESCE(SUM(CASE WHEN COALESCE(mt.completed_four_plus_count, 0) >= 4 THEN 1 ELSE 0 END), 0) AS four_plus, " +
                "COALESCE(SUM(" + pendingTaskExpr(pendingCondition) + "), 0) AS pending_task " +
                baseFromWhere +
                " GROUP BY l.assigned_sales_person_id";

        Query query = entityManager.createNativeQuery(sql);
        bindParameters(query, params);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<EmployeeProspectAggregateProjection> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new EmployeeProspectAggregateProjection(
                    toNullableLong(row[0]),
                    toLong(row[1]),
                    toLong(row[2]),
                    toLong(row[3]),
                    toLong(row[4]),
                    toLong(row[5]),
                    toLong(row[6]),
                    toLong(row[7]),
                    toLong(row[8])
            ));
        }
        return result;
    }

    @Override
    public List<EmployeeMeetingPeriodProjection> aggregateCompletedMeetingPeriodsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            List<String> eligibleModeNames,
            String keyword) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return List.of();
        }

        LocalDate weekStart = DateTimeUtil.startOfWeekMonday(today);
        LocalDate weekEnd = DateTimeUtil.endOfWeekSunday(today);
        List<YearMonth> months = DateTimeUtil.last4CalendarMonths(today);
        LocalDate m0Start = months.get(0).atDay(1);
        LocalDate m0End = months.get(0).atEndOfMonth();
        LocalDate m1Start = months.get(1).atDay(1);
        LocalDate m1End = months.get(1).atEndOfMonth();
        LocalDate m2Start = months.get(2).atDay(1);
        LocalDate m2End = months.get(2).atEndOfMonth();
        LocalDate m3Start = months.get(3).atDay(1);
        LocalDate m3End = months.get(3).atEndOfMonth();

        LocalDate rangeStart = weekStart.isBefore(m0Start) ? weekStart : m0Start;
        LocalDate rangeEnd = weekEnd.isAfter(m3End) ? weekEnd : m3End;

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("scopedIds", scopedEmployeeIds);
        params.put("eligibleModes", effectiveModes(eligibleModeNames));
        params.put("today", Date.valueOf(today));
        params.put("weekStart", Date.valueOf(weekStart));
        params.put("weekEnd", Date.valueOf(weekEnd));
        params.put("m0Start", Date.valueOf(m0Start));
        params.put("m0End", Date.valueOf(m0End));
        params.put("m1Start", Date.valueOf(m1Start));
        params.put("m1End", Date.valueOf(m1End));
        params.put("m2Start", Date.valueOf(m2Start));
        params.put("m2End", Date.valueOf(m2End));
        params.put("m3Start", Date.valueOf(m3Start));
        params.put("m3End", Date.valueOf(m3End));
        params.put("rangeStart", Date.valueOf(rangeStart));
        params.put("rangeEnd", Date.valueOf(rangeEnd));

        StringBuilder sql = new StringBuilder();
        sql.append("SELECT m.assigned_employee_id AS emp_id, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date = :today THEN 1 ELSE 0 END), 0) AS today_cnt, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :weekStart AND :weekEnd THEN 1 ELSE 0 END), 0) AS week_cnt, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m3Start AND :m3End THEN 1 ELSE 0 END), 0) AS this_month_cnt, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m2Start AND :m2End THEN 1 ELSE 0 END), 0) AS last_month_cnt, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m0Start AND :m0End THEN 1 ELSE 0 END), 0) AS m0_cnt, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m1Start AND :m1End THEN 1 ELSE 0 END), 0) AS m1_cnt, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m2Start AND :m2End THEN 1 ELSE 0 END), 0) AS m2_cnt, ");
        sql.append("COALESCE(SUM(CASE WHEN m.meeting_date BETWEEN :m3Start AND :m3End THEN 1 ELSE 0 END), 0) AS m3_cnt ");
        sql.append("FROM meetings m ");
        sql.append("LEFT JOIN leads l ON l.id = m.lead_id ");
        sql.append("LEFT JOIN users sp ON sp.id = m.assigned_employee_id ");
        sql.append("WHERE m.is_deleted = 0 AND m.status = 'ACTIVE' ");
        sql.append("AND m.assigned_employee_id IN (:scopedIds) ");
        sql.append("AND m.meeting_status = 'COMPLETED' ");
        sql.append("AND m.meeting_conducted = 'CONDUCTED' ");
        sql.append("AND m.meeting_mode IN (:eligibleModes) ");
        sql.append("AND m.meeting_date >= :rangeStart AND m.meeting_date <= :rangeEnd ");

        String kw = escapeLikeBangLower(keyword);
        if (kw != null) {
            params.put("kw", kw);
            sql.append("AND (LOWER(m.meeting_code) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(l.client_name, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(l.lead_code, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(l.mobile_number, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(sp.employee_code, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(sp.first_name, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(COALESCE(sp.last_name, '')) LIKE :kw ESCAPE '!' ");
            sql.append("OR LOWER(TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))) LIKE :kw ESCAPE '!') ");
        }

        sql.append("GROUP BY m.assigned_employee_id");

        Query query = entityManager.createNativeQuery(sql.toString());
        bindParameters(query, params);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<EmployeeMeetingPeriodProjection> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new EmployeeMeetingPeriodProjection(
                    toNullableLong(row[0]),
                    toLong(row[1]),
                    toLong(row[2]),
                    toLong(row[3]),
                    toLong(row[4]),
                    toLong(row[5]),
                    toLong(row[6]),
                    toLong(row[7]),
                    toLong(row[8])
            ));
        }
        return result;
    }

    @Override
    public List<EmployeeConversionPeriodProjection> aggregateConversionPeriodsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            String keyword) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return List.of();
        }

        LocalDate weekStart = DateTimeUtil.startOfWeekMonday(today);
        LocalDate weekEnd = DateTimeUtil.endOfWeekSunday(today);
        List<YearMonth> months = DateTimeUtil.last4CalendarMonths(today);
        LocalDate m0Start = months.get(0).atDay(1);
        LocalDate m0End = months.get(0).atEndOfMonth();
        LocalDate m1Start = months.get(1).atDay(1);
        LocalDate m1End = months.get(1).atEndOfMonth();
        LocalDate m2Start = months.get(2).atDay(1);
        LocalDate m2End = months.get(2).atEndOfMonth();
        LocalDate m3Start = months.get(3).atDay(1);
        LocalDate m3End = months.get(3).atEndOfMonth();

        LocalDate rangeStart = weekStart.isBefore(m0Start) ? weekStart : m0Start;
        LocalDate rangeEnd = weekEnd.isAfter(m3End) ? weekEnd : m3End;

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("weekStartDt", Timestamp.valueOf(weekStart.atStartOfDay()));
        params.put("weekEndExclDt", Timestamp.valueOf(weekEnd.plusDays(1).atStartOfDay()));
        params.put("m0StartDt", Timestamp.valueOf(m0Start.atStartOfDay()));
        params.put("m0EndExclDt", Timestamp.valueOf(m0End.plusDays(1).atStartOfDay()));
        params.put("m1StartDt", Timestamp.valueOf(m1Start.atStartOfDay()));
        params.put("m1EndExclDt", Timestamp.valueOf(m1End.plusDays(1).atStartOfDay()));
        params.put("m2StartDt", Timestamp.valueOf(m2Start.atStartOfDay()));
        params.put("m2EndExclDt", Timestamp.valueOf(m2End.plusDays(1).atStartOfDay()));
        params.put("m3StartDt", Timestamp.valueOf(m3Start.atStartOfDay()));
        params.put("m3EndExclDt", Timestamp.valueOf(m3End.plusDays(1).atStartOfDay()));

        String baseFromWhere = buildConversionFromAndWhere(
                scopedEmployeeIds, rangeStart, rangeEnd, keyword, params);

        String sql = "SELECT l.converted_sales_person_id AS emp_id, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :weekStartDt AND l.converted_at < :weekEndExclDt THEN 1 ELSE 0 END), 0) AS week_cnt, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :m3StartDt AND l.converted_at < :m3EndExclDt THEN 1 ELSE 0 END), 0) AS this_month_cnt, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :m2StartDt AND l.converted_at < :m2EndExclDt THEN 1 ELSE 0 END), 0) AS last_month_cnt, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :m0StartDt AND l.converted_at < :m0EndExclDt THEN 1 ELSE 0 END), 0) AS m0_cnt, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :m1StartDt AND l.converted_at < :m1EndExclDt THEN 1 ELSE 0 END), 0) AS m1_cnt, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :m2StartDt AND l.converted_at < :m2EndExclDt THEN 1 ELSE 0 END), 0) AS m2_cnt, " +
                "COALESCE(SUM(CASE WHEN l.converted_at >= :m3StartDt AND l.converted_at < :m3EndExclDt THEN 1 ELSE 0 END), 0) AS m3_cnt " +
                baseFromWhere +
                " GROUP BY l.converted_sales_person_id";

        Query query = entityManager.createNativeQuery(sql);
        bindParameters(query, params);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<EmployeeConversionPeriodProjection> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new EmployeeConversionPeriodProjection(
                    toNullableLong(row[0]),
                    toLong(row[1]),
                    toLong(row[2]),
                    toLong(row[3]),
                    toLong(row[4]),
                    toLong(row[5]),
                    toLong(row[6]),
                    toLong(row[7])
            ));
        }
        return result;
    }

    @Override
    public Page<ProspectDashboardItemResponse> findDashboardProspects(
            Set<Long> scopedEmployeeIds,
            ProspectDashboardDrilldownRequest request,
            LocalDate today,
            Pageable pageable) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        ProspectDashboardDrilldownRequest req = request != null ? request : new ProspectDashboardDrilldownRequest();
        ProspectBucket bucket = req.getBucket() != null ? req.getBucket() : ProspectBucket.ALL;
        List<String> eligibleModes = SalesDashboardCriteria.resolveEligibleModeNames(req.getMeetingModes());

        LocalDate fourPlusFrom = bucket == ProspectBucket.FOUR_PLUS_MEETINGS ? req.getFromDate() : null;
        LocalDate fourPlusTo = bucket == ProspectBucket.FOUR_PLUS_MEETINGS ? req.getToDate() : null;

        Map<String, Object> params = new LinkedHashMap<>();
        StringBuilder fromWhere = new StringBuilder(buildProspectFromAndWhere(
                scopedEmployeeIds, today, fourPlusFrom, fourPlusTo, eligibleModes, req.getKeyword(), params));

        LocalDate cutoff15 = DateTimeUtil.overdueCutoff15Days(today);
        switch (bucket) {
            case ALL -> {
                // Base eligible predicate only
            }
            case PENDING -> {
                params.put("cutoff15", Date.valueOf(cutoff15));
                fromWhere.append(" AND (").append(LAST_UPDATED_EXPR).append(" IS NULL OR ")
                        .append(LAST_UPDATED_EXPR).append(" >= :cutoff15)");
            }
            case OVERDUE -> {
                params.put("cutoff15", Date.valueOf(cutoff15));
                fromWhere.append(" AND (").append(LAST_UPDATED_EXPR).append(" IS NOT NULL AND ")
                        .append(LAST_UPDATED_EXPR).append(" < :cutoff15)");
            }
            case NOT_MET_30D -> fromWhere.append(" AND COALESCE(mt.completed_30d_count, 0) = 0");
            case ONCE_MET_30D -> fromWhere.append(" AND COALESCE(mt.completed_30d_count, 0) = 1");
            case TWICE_OR_MORE_MET_30D -> fromWhere.append(" AND COALESCE(mt.completed_30d_count, 0) >= 2");
            case FOUR_PLUS_MEETINGS -> fromWhere.append(" AND COALESCE(mt.completed_four_plus_count, 0) >= 4");
        }

        String countSql = "SELECT COUNT(DISTINCT l.id) " + fromWhere;
        Query countQuery = entityManager.createNativeQuery(countSql);
        bindParameters(countQuery, params);
        long total = toLong(countQuery.getSingleResult());
        if (total == 0L) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        params.put("cutoff15", Date.valueOf(cutoff15));

        String orderByClause = buildProspectOrderBy(pageable.getSort());
        String dataSql = "SELECT " +
                "l.id, l.lead_code, l.unique_lead_id, l.client_name, l.mobile_number, l.email, l.location, " +
                "l.lead_status, l.lead_stage, l.priority, " +
                "sp.id, sp.employee_code, TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, ''))), " +
                ASSIGNMENT_DATE_EXPR + " AS resolved_assignment_date, " +
                "l.assigned_at, " +
                LAST_UPDATED_EXPR + " AS last_updated_date, " +
                "COALESCE(mt.has_active_task, 0) AS has_active_task, " +
                "mt.last_verified_date AS last_verified_date, " +
                "CASE WHEN " + LAST_UPDATED_EXPR + " IS NOT NULL AND " + LAST_UPDATED_EXPR + " < :cutoff15 THEN 1 ELSE 0 END AS is_overdue, " +
                "COALESCE(mt.completed_30d_count, 0) AS completed_30d_count, " +
                "COALESCE(mt.completed_four_plus_count, 0) AS completed_four_plus_count, " +
                "l.created_at " +
                fromWhere + " " + orderByClause;

        Query dataQuery = entityManager.createNativeQuery(dataSql);
        bindParameters(dataQuery, params);
        dataQuery.setFirstResult((int) pageable.getOffset());
        dataQuery.setMaxResults(pageable.getPageSize());

        @SuppressWarnings("unchecked")
        List<Object[]> rows = dataQuery.getResultList();
        List<ProspectDashboardItemResponse> content = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            long count30d = toLong(row[19]);
            String contactStatus = count30d == 0 ? "NOT_MET" : (count30d == 1 ? "ONCE_MET" : "TWICE_OR_MORE_MET");
            content.add(ProspectDashboardItemResponse.builder()
                    .leadId(toNullableLong(row[0]))
                    .leadCode(asString(row[1]))
                    .uniqueLeadId(asString(row[2]))
                    .clientName(asString(row[3]))
                    .mobileNumber(asString(row[4]))
                    .email(asString(row[5]))
                    .location(asString(row[6]))
                    .leadStatus(parseEnum(LeadStatus.class, row[7]))
                    .leadStage(parseEnum(LeadStage.class, row[8]))
                    .priority(parseEnum(LeadPriority.class, row[9]))
                    .assignedSalesPersonId(toNullableLong(row[10]))
                    .assignedEmployeeCode(asString(row[11]))
                    .assignedEmployeeName(normalizeBlankToNull(asString(row[12])))
                    .assignmentDate(toLocalDate(row[13]))
                    .assignedAt(toLocalDateTime(row[14]))
                    .lastUpdatedDate(toLocalDate(row[15]))
                    .hasActiveMeetingTask(toLong(row[16]) == 1L)
                    .lastVerifiedDate(toLocalDate(row[17]))
                    .overdue(toLong(row[18]) == 1L)
                    .completedMeetingsLast30Days(count30d)
                    .completedMeetingsCount(toLong(row[20]))
                    .contactStatus30Days(contactStatus)
                    .createdAt(toLocalDateTime(row[21]))
                    .build());
        }
        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public Page<ConversionDashboardItemResponse> findDashboardConversions(
            Set<Long> scopedEmployeeIds,
            ConversionDashboardDrilldownRequest request,
            Pageable pageable) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        ConversionDashboardDrilldownRequest req = request != null ? request : new ConversionDashboardDrilldownRequest();
        Map<String, Object> params = new LinkedHashMap<>();
        String fromWhere = buildConversionFromAndWhere(
                scopedEmployeeIds, req.getFromDate(), req.getToDate(), req.getKeyword(), params);

        String countSql = "SELECT COUNT(DISTINCT l.id) " + fromWhere;
        Query countQuery = entityManager.createNativeQuery(countSql);
        bindParameters(countQuery, params);
        long total = toLong(countQuery.getSingleResult());
        if (total == 0L) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        String orderByClause = buildConversionOrderBy(pageable.getSort());
        String dataSql = "SELECT " +
                "l.id, l.lead_code, l.unique_lead_id, l.client_name, l.mobile_number, l.email, l.location, " +
                "l.lead_status, l.lead_stage, l.converted_at, " +
                "cu.id, cu.employee_code, TRIM(CONCAT(COALESCE(cu.first_name, ''), ' ', COALESCE(cu.last_name, ''))), " +
                "sp.id, sp.employee_code, TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, ''))) " +
                fromWhere + " " + orderByClause;

        Query dataQuery = entityManager.createNativeQuery(dataSql);
        bindParameters(dataQuery, params);
        dataQuery.setFirstResult((int) pageable.getOffset());
        dataQuery.setMaxResults(pageable.getPageSize());

        @SuppressWarnings("unchecked")
        List<Object[]> rows = dataQuery.getResultList();
        List<ConversionDashboardItemResponse> content = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            content.add(ConversionDashboardItemResponse.builder()
                    .leadId(toNullableLong(row[0]))
                    .leadCode(asString(row[1]))
                    .uniqueLeadId(asString(row[2]))
                    .clientName(asString(row[3]))
                    .mobileNumber(asString(row[4]))
                    .email(asString(row[5]))
                    .location(asString(row[6]))
                    .leadStatus(parseEnum(LeadStatus.class, row[7]))
                    .leadStage(parseEnum(LeadStage.class, row[8]))
                    .convertedAt(toLocalDateTime(row[9]))
                    .convertedSalesPersonId(toNullableLong(row[10]))
                    .convertedEmployeeCode(asString(row[11]))
                    .convertedEmployeeName(normalizeBlankToNull(asString(row[12])))
                    .assignedSalesPersonId(toNullableLong(row[13]))
                    .assignedEmployeeCode(asString(row[14]))
                    .assignedEmployeeName(normalizeBlankToNull(asString(row[15])))
                    .build());
        }
        return new PageImpl<>(content, pageable, total);
    }

    private String buildProspectFromAndWhere(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            LocalDate fourPlusFromDate,
            LocalDate fourPlusToDate,
            List<String> eligibleModeNames,
            String keyword,
            Map<String, Object> params) {
        LocalDate start30 = DateTimeUtil.startOfLast30Days(today);

        params.put("scopedIds", scopedEmployeeIds);
        params.put("excludedStatuses", SalesDashboardCriteria.EXCLUDED_PROSPECT_STATUS_NAMES);
        params.put("excludedDupStatus", SalesDashboardCriteria.EXCLUDED_DUPLICATE_STATUS_NAME);
        params.put("eligibleModes", effectiveModes(eligibleModeNames));
        params.put("start30", Date.valueOf(start30));
        params.put("today", Date.valueOf(today));

        StringBuilder fourPlusRangeSql = new StringBuilder();
        if (fourPlusFromDate != null) {
            params.put("fourPlusFromDate", Date.valueOf(fourPlusFromDate));
            fourPlusRangeSql.append(" AND m.meeting_date >= :fourPlusFromDate");
        }
        if (fourPlusToDate != null) {
            params.put("fourPlusToDate", Date.valueOf(fourPlusToDate));
            fourPlusRangeSql.append(" AND m.meeting_date <= :fourPlusToDate");
        }

        StringBuilder sb = new StringBuilder();
        sb.append("FROM leads l ");
        sb.append("LEFT JOIN users sp ON sp.id = l.assigned_sales_person_id ");
        sb.append("LEFT JOIN ( ");
        sb.append("  SELECT m.lead_id AS lead_id, ");
        sb.append("    MAX(CASE WHEN m.meeting_status IN ('SCHEDULED', 'RESCHEDULED') THEN 1 ELSE 0 END) AS has_active_task, ");
        sb.append("    SUM(CASE WHEN m.meeting_type = 'FOLLOW_UP' ");
        sb.append("              AND m.meeting_status IN ('SCHEDULED', 'RESCHEDULED') ");
        sb.append("              AND m.meeting_mode IN (:eligibleModes) ");
        sb.append("             THEN 1 ELSE 0 END) AS active_followup_count, ");
        sb.append("    MAX(CASE WHEN m.meeting_status IN ('COMPLETED', 'NOT_CONDUCTED') ");
        sb.append("              AND mv.id IS NOT NULL AND mv.is_deleted = 0 ");
        sb.append("              AND mv.verification_status = 'VERIFIED' AND mv.verified_at IS NOT NULL ");
        sb.append("             THEN DATE(mv.verified_at) ELSE NULL END) AS last_verified_date, ");
        sb.append("    SUM(CASE WHEN m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' ");
        sb.append("              AND m.meeting_mode IN (:eligibleModes) ");
        sb.append("              AND m.meeting_date BETWEEN :start30 AND :today ");
        sb.append("             THEN 1 ELSE 0 END) AS completed_30d_count, ");
        sb.append("    SUM(CASE WHEN m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' ");
        sb.append("              AND m.meeting_mode IN (:eligibleModes) ").append(fourPlusRangeSql).append(" ");
        sb.append("             THEN 1 ELSE 0 END) AS completed_four_plus_count ");
        sb.append("  FROM meetings m ");
        sb.append("  INNER JOIN leads l2 ON l2.id = m.lead_id ");
        sb.append("  LEFT JOIN meeting_verifications mv ON mv.meeting_id = m.id ");
        sb.append("  WHERE m.is_deleted = 0 AND m.status = 'ACTIVE' ");
        sb.append("    AND l2.assigned_sales_person_id IN (:scopedIds) ");
        sb.append("    AND l2.is_deleted = 0 ");
        sb.append("    AND NOT (l2.lead_status = 'TRANSFERRED' AND l2.converted_at IS NOT NULL) ");
        sb.append("    AND l2.lead_status NOT IN (:excludedStatuses) ");
        sb.append("    AND l2.duplicate_lead_status <> :excludedDupStatus ");
        sb.append("  GROUP BY m.lead_id ");
        sb.append(") mt ON mt.lead_id = l.id ");
        sb.append("WHERE l.assigned_sales_person_id IN (:scopedIds) ");
        sb.append("  AND l.is_deleted = 0 ");
        sb.append("  AND NOT (l.lead_status = 'TRANSFERRED' AND l.converted_at IS NOT NULL) ");
        sb.append("  AND l.lead_status NOT IN (:excludedStatuses) ");
        sb.append("  AND l.duplicate_lead_status <> :excludedDupStatus ");

        String kw = escapeLikeBangLower(keyword);
        if (kw != null) {
            params.put("kw", kw);
            sb.append(" AND (LOWER(l.lead_code) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(l.client_name) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(l.mobile_number) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(COALESCE(l.email, '')) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(COALESCE(sp.employee_code, '')) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(COALESCE(sp.first_name, '')) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(COALESCE(sp.last_name, '')) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))) LIKE :kw ESCAPE '!') ");
        }
        return sb.toString();
    }

    private String buildConversionFromAndWhere(
            Set<Long> scopedEmployeeIds,
            LocalDate fromDate,
            LocalDate toDate,
            String keyword,
            Map<String, Object> params) {
        params.put("scopedIds", scopedEmployeeIds);

        StringBuilder sb = new StringBuilder();
        sb.append("FROM leads l ");
        sb.append("LEFT JOIN users cu ON cu.id = l.converted_sales_person_id ");
        sb.append("LEFT JOIN users sp ON sp.id = l.assigned_sales_person_id ");
        sb.append("WHERE l.is_deleted = 0 ");
        sb.append("  AND l.converted_at IS NOT NULL ");
        sb.append("  AND l.converted_sales_person_id IN (:scopedIds) ");

        if (fromDate != null) {
            params.put("convFromDt", Timestamp.valueOf(fromDate.atStartOfDay()));
            sb.append(" AND l.converted_at >= :convFromDt ");
        }
        if (toDate != null) {
            params.put("convToExclDt", Timestamp.valueOf(toDate.plusDays(1).atStartOfDay()));
            sb.append(" AND l.converted_at < :convToExclDt ");
        }

        String kw = escapeLikeBangLower(keyword);
        if (kw != null) {
            params.put("kw", kw);
            sb.append(" AND (LOWER(l.lead_code) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(l.client_name) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(l.mobile_number) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(COALESCE(l.email, '')) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(COALESCE(cu.employee_code, '')) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(COALESCE(cu.first_name, '')) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(COALESCE(cu.last_name, '')) LIKE :kw ESCAPE '!' ");
            sb.append("   OR LOWER(TRIM(CONCAT(COALESCE(cu.first_name, ''), ' ', COALESCE(cu.last_name, '')))) LIKE :kw ESCAPE '!') ");
        }
        return sb.toString();
    }

    private String buildProspectOrderBy(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return "ORDER BY (last_updated_date IS NULL) ASC, last_updated_date ASC, l.id DESC";
        }
        List<String> clauses = new ArrayList<>();
        boolean hasId = false;
        for (Sort.Order order : sort) {
            String dir = order.isAscending() ? "ASC" : "DESC";
            String prop = order.getProperty();
            if ("id".equals(prop) || "leadId".equals(prop)) {
                clauses.add("l.id " + dir);
                hasId = true;
            } else if ("lastUpdatedDate".equals(prop)) {
                if ("ASC".equals(dir)) {
                    clauses.add("(last_updated_date IS NULL) ASC, last_updated_date ASC");
                } else {
                    clauses.add("last_updated_date DESC");
                }
            } else {
                String expr = switch (prop) {
                    case "leadCode" -> "l.lead_code";
                    case "clientName" -> "l.client_name";
                    case "leadStatus" -> "l.lead_status";
                    case "leadStage" -> "l.lead_stage";
                    case "priority" -> "l.priority";
                    case "assignedAt" -> "l.assigned_at";
                    case "assignmentDate" -> "resolved_assignment_date";
                    case "completedMeetingsLast30Days" -> "completed_30d_count";
                    case "completedMeetingsCount" -> "completed_four_plus_count";
                    case "createdAt" -> "l.created_at";
                    case "assignedEmployeeName" -> "sp.first_name " + dir + ", sp.last_name";
                    default -> throw new BadRequestException("Unsupported prospect sort property: " + prop);
                };
                clauses.add(expr + " " + dir);
            }
        }
        if (!hasId) {
            clauses.add("l.id DESC");
        }
        return "ORDER BY " + String.join(", ", clauses);
    }

    private String buildConversionOrderBy(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return "ORDER BY l.converted_at DESC, l.id DESC";
        }
        List<String> clauses = new ArrayList<>();
        boolean hasId = false;
        for (Sort.Order order : sort) {
            String dir = order.isAscending() ? "ASC" : "DESC";
            String prop = order.getProperty();
            if ("id".equals(prop) || "leadId".equals(prop)) {
                clauses.add("l.id " + dir);
                hasId = true;
            } else {
                String expr = switch (prop) {
                    case "leadCode" -> "l.lead_code";
                    case "clientName" -> "l.client_name";
                    case "convertedAt" -> "l.converted_at";
                    case "convertedEmployeeName" -> "cu.first_name " + dir + ", cu.last_name";
                    default -> throw new BadRequestException("Unsupported conversion sort property: " + prop);
                };
                clauses.add(expr + " " + dir);
            }
        }
        if (!hasId) {
            clauses.add("l.id DESC");
        }
        return "ORDER BY " + String.join(", ", clauses);
    }

    private List<String> effectiveModes(List<String> eligibleModeNames) {
        return (eligibleModeNames == null || eligibleModeNames.isEmpty())
                ? SalesDashboardCriteria.ELIGIBLE_MEETING_MODE_NAMES
                : eligibleModeNames;
    }

    /**
     * Non-overlapping Pending Task count per eligible non-overdue prospect:
     * leads without an active scheduled/rescheduled FOLLOW_UP contribute 1,
     * while leads with active scheduled/rescheduled FOLLOW_UP tasks contribute
     * only their active FOLLOW_UP task count (zero extra lead count).
     */
    private String pendingTaskExpr(String pendingCondition) {
        return "CASE WHEN " + pendingCondition + " THEN " +
                "CASE WHEN COALESCE(mt.active_followup_count, 0) = 0 " +
                "THEN 1 ELSE COALESCE(mt.active_followup_count, 0) END " +
                "ELSE 0 END";
    }

    private String escapeLikeBangLower(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String escaped = raw.trim().toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }

    private void bindParameters(Query query, Map<String, Object> params) {
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            query.setParameter(entry.getKey(), entry.getValue());
        }
    }

    private long toLong(Object val) {
        return val == null ? 0L : ((Number) val).longValue();
    }

    private Long toNullableLong(Object val) {
        return val == null ? null : ((Number) val).longValue();
    }

    private String asString(Object val) {
        return val != null ? val.toString() : null;
    }

    private String normalizeBlankToNull(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }

    private LocalDate toLocalDate(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof LocalDate ld) {
            return ld;
        }
        if (val instanceof Date d) {
            return d.toLocalDate();
        }
        if (val instanceof Timestamp ts) {
            return ts.toLocalDateTime().toLocalDate();
        }
        if (val instanceof LocalDateTime ldt) {
            return ldt.toLocalDate();
        }
        return LocalDate.parse(val.toString());
    }

    private LocalDateTime toLocalDateTime(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (val instanceof Timestamp ts) {
            return ts.toLocalDateTime();
        }
        return LocalDateTime.parse(val.toString().replace(' ', 'T'));
    }

    private <E extends Enum<E>> E parseEnum(Class<E> enumType, Object val) {
        if (val == null) {
            return null;
        }
        return Enum.valueOf(enumType, val.toString());
    }

    private Expression<Long> sumWhen(CriteriaBuilder cb, Predicate condition) {
        return cb.coalesce(
                cb.sum(cb.<Long>selectCase().when(condition, 1L).otherwise(0L)),
                0L
        );
    }
}
