package com.blueant_crm_erp.meeting.repository;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.enums.ClientPaymentStatus;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.lead.enums.LeadPriority;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeClientMetricsProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeConversionPeriodProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeMeetingAggregateProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeMeetingPeriodProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeProspectAggregateProjection;
import com.blueant_crm_erp.meeting.dto.projection.EmployeeSalesScopeAggregateProjection;
import com.blueant_crm_erp.meeting.dto.projection.WeeklyCountProjection;
import com.blueant_crm_erp.meeting.dto.request.ConversionDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest.TaskScope;
import com.blueant_crm_erp.meeting.dto.request.PendingTaskDrilldownRequest.TaskType;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.ProspectDashboardDrilldownRequest.ProspectBucket;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest.ClientOriginFilter;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest.ContactRecencyFilter;
import com.blueant_crm_erp.meeting.dto.request.WeeklyMeetingProspectDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.response.ClientBusinessDetailItem;
import com.blueant_crm_erp.meeting.dto.response.ConversionDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.PendingTaskItemResponse;
import com.blueant_crm_erp.meeting.dto.response.ProspectDashboardItemResponse;
import com.blueant_crm_erp.meeting.dto.response.RmTlClientDrilldownItemResponse;
import com.blueant_crm_erp.meeting.dto.response.WeeklyMeetingProspectItemResponse;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.meeting.service.SalesHierarchyScopeResolver;
import com.blueant_crm_erp.meeting.specification.MeetingSearchSpecification;
import com.blueant_crm_erp.meeting.specification.SalesDashboardCriteria;
import com.blueant_crm_erp.meeting.specification.SalesDashboardDateUtil;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Executes bounded single-query grouped aggregations across Prospect Meetings,
 * eligible Prospects, and Lead conversion events without N+1 queries.
 */
@Repository
public class MeetingDashboardRepositoryCustomImpl implements MeetingDashboardRepositoryCustom {

    private static final String ASSIGNMENT_DATE_EXPR = "COALESCE(l.assignment_date, DATE(l.assigned_at))";
    private static final String LEAD_TODAY_DUE_EXPR = "COALESCE(DATE(l.next_plan_date), " + ASSIGNMENT_DATE_EXPR + ")";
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
                "COALESCE(SUM(t.pending_task), 0), " +
                "COALESCE(SUM(t.todays_task), 0), " +
                "COALESCE(SUM(t.future_7d_task), 0), " +
                "COALESCE(SUM(t.cum_1), 0), " +
                "COALESCE(SUM(t.cum_2), 0), " +
                "COALESCE(SUM(t.cum_3), 0), " +
                "COALESCE(SUM(t.cum_4), 0), " +
                "COALESCE(SUM(t.cum_5), 0), " +
                "COALESCE(SUM(t.cum_6), 0), " +
                "COALESCE(SUM(t.cum_7), 0), " +
                "COALESCE(SUM(t.cum_8), 0), " +
                "COALESCE(SUM(t.cum_9), 0), " +
                "COALESCE(SUM(t.cum_10), 0) " +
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
                    toLong(row[23]),
                    toLong(row[24]),
                    toLong(row[25]),
                    toLong(row[26]),
                    toLong(row[27]),
                    toLong(row[28]),
                    toLong(row[29]),
                    toLong(row[30]),
                    toLong(row[31]),
                    toLong(row[32]),
                    toLong(row[33]),
                    toLong(row[34]),
                    toLong(row[35])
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
                "COALESCE(SUM(" + pendingTaskExpr(pendingCondition) + "), 0) AS pending_task, " +
                "COALESCE(SUM(" + todaysTaskExpr(pendingCondition) + "), 0) AS todays_task, " +
                "COALESCE(SUM(CASE WHEN COALESCE(mt.completed_prev_week_count, 0) = 0 THEN 1 ELSE 0 END), 0) AS future_7d_task, " +
                cumulativeProspectColumnsSql() + " " +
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
        sql.append("0 AS pending_task, 0 AS todays_task, 0 AS future_7d_task, ");
        sql.append("0 AS cum_1, 0 AS cum_2, 0 AS cum_3, 0 AS cum_4, 0 AS cum_5, ");
        sql.append("0 AS cum_6, 0 AS cum_7, 0 AS cum_8, 0 AS cum_9, 0 AS cum_10 ");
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
                "0 AS pending_task, 0 AS todays_task, 0 AS future_7d_task, " +
                "0 AS cum_1, 0 AS cum_2, 0 AS cum_3, 0 AS cum_4, 0 AS cum_5, " +
                "0 AS cum_6, 0 AS cum_7, 0 AS cum_8, 0 AS cum_9, 0 AS cum_10 " +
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
                "COALESCE(SUM(" + pendingTaskExpr(pendingCondition) + "), 0) AS pending_task, " +
                "COALESCE(SUM(" + todaysTaskExpr(pendingCondition) + "), 0) AS todays_task, " +
                "COALESCE(SUM(CASE WHEN COALESCE(mt.completed_prev_week_count, 0) = 0 THEN 1 ELSE 0 END), 0) AS future_7d_task, " +
                cumulativeProspectColumnsSql() + " " +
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
                    toLong(row[20])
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
        if (bucket == ProspectBucket.MIN_COMPLETED_MEETINGS) {
            Integer minMeetings = req.getMinCompletedMeetings();
            if (minMeetings == null
                    || minMeetings < SalesDashboardCriteria.MIN_CUMULATIVE_MEETING_THRESHOLD
                    || minMeetings > SalesDashboardCriteria.MAX_CUMULATIVE_MEETING_THRESHOLD) {
                throw new BadRequestException("minCompletedMeetings must be between "
                        + SalesDashboardCriteria.MIN_CUMULATIVE_MEETING_THRESHOLD
                        + " and " + SalesDashboardCriteria.MAX_CUMULATIVE_MEETING_THRESHOLD + ".");
            }
            params.put("minCompletedMeetings", minMeetings);
        }
        String overdueCondition = "(" + LAST_UPDATED_EXPR + " IS NOT NULL AND " + LAST_UPDATED_EXPR + " < :cutoff15)";
        String pendingCondition = "(" + LAST_UPDATED_EXPR + " IS NULL OR " + LAST_UPDATED_EXPR + " >= :cutoff15)";
        switch (bucket) {
            case ALL -> {
                // Base eligible predicate only
            }
            case PENDING -> {
                params.put("cutoff15", Date.valueOf(cutoff15));
                fromWhere.append(" AND ").append(pendingCondition);
            }
            case OVERDUE -> {
                params.put("cutoff15", Date.valueOf(cutoff15));
                fromWhere.append(" AND ").append(overdueCondition);
            }
            case TODAYS_TASK -> {
                params.put("cutoff15", Date.valueOf(cutoff15));
                fromWhere.append(" AND ").append(pendingCondition)
                        .append(" AND (COALESCE(mt.today_active_meeting_count, 0) > 0 ")
                        .append("OR (COALESCE(mt.has_active_task, 0) = 0 AND ")
                        .append(LEAD_TODAY_DUE_EXPR).append(" = :today))");
            }
            case FUTURE_7_DAYS -> fromWhere.append(" AND COALESCE(mt.completed_prev_week_count, 0) = 0");
            case NOT_MET_30D -> fromWhere.append(" AND COALESCE(mt.completed_30d_count, 0) = 0");
            case ONCE_MET_30D -> fromWhere.append(" AND COALESCE(mt.completed_30d_count, 0) = 1");
            case TWICE_OR_MORE_MET_30D -> fromWhere.append(" AND COALESCE(mt.completed_30d_count, 0) >= 2");
            case FOUR_PLUS_MEETINGS -> fromWhere.append(" AND COALESCE(mt.completed_four_plus_count, 0) >= 4");
            case MIN_COMPLETED_MEETINGS -> fromWhere.append(" AND COALESCE(mt.completed_lifetime_count, 0) >= :minCompletedMeetings");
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
        enrichProspectPageDetails(content, eligibleModes);
        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public List<WeeklyCountProjection> aggregateWeeklyConversions(
            Set<Long> scopedEmployeeIds,
            LocalDate startDate,
            LocalDate today,
            String keyword) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()
                || startDate == null || today == null || today.isBefore(startDate)) {
            return List.of();
        }
        Map<String, Object> params = new LinkedHashMap<>();
        String sql = buildWeeklyConversionSql("TEAM_CONV", "convScopedIds", scopedEmployeeIds, startDate, today, keyword, params)
                + " ORDER BY wk_start ASC";

        Query query = entityManager.createNativeQuery(sql);
        bindParameters(query, params);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<WeeklyCountProjection> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            LocalDate wk = toLocalDate(row[1]);
            if (wk != null) {
                result.add(new WeeklyCountProjection(wk, toLong(row[2])));
            }
        }
        return result;
    }

    @Override
    public List<WeeklyCountProjection> aggregateWeeklyConductedProspects(
            Set<Long> scopedEmployeeIds,
            LocalDate startDate,
            LocalDate today,
            List<String> eligibleModeNames,
            String keyword) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()
                || startDate == null || today == null || today.isBefore(startDate)) {
            return List.of();
        }
        Map<String, Object> params = new LinkedHashMap<>();
        String sql = buildWeeklyConductedSql("TEAM_COND", "condScopedIds", scopedEmployeeIds, startDate, today, eligibleModeNames, keyword, params)
                + " ORDER BY wk_start ASC";

        Query query = entityManager.createNativeQuery(sql);
        bindParameters(query, params);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<WeeklyCountProjection> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            LocalDate wk = toLocalDate(row[1]);
            if (wk != null) {
                result.add(new WeeklyCountProjection(wk, toLong(row[2])));
            }
        }
        return result;
    }

    @Override
    public Map<String, List<WeeklyCountProjection>> aggregateWeeklyTrends(
            Set<Long> teamSmIds,
            Long callerUserId,
            LocalDate startDate,
            LocalDate today,
            List<String> eligibleModeNames,
            String keyword) {
        Map<String, List<WeeklyCountProjection>> bySeries = new LinkedHashMap<>();
        bySeries.put("TEAM_CONV", new ArrayList<>());
        bySeries.put("TEAM_COND", new ArrayList<>());
        bySeries.put("OWN_CONV", new ArrayList<>());
        bySeries.put("OWN_COND", new ArrayList<>());

        if (startDate == null || today == null || today.isBefore(startDate)) {
            return bySeries;
        }

        boolean hasTeam = teamSmIds != null && !teamSmIds.isEmpty();
        boolean hasCaller = callerUserId != null;
        if (!hasTeam && !hasCaller) {
            return bySeries;
        }

        Set<Long> ownIds = hasCaller ? Set.of(callerUserId) : Set.of();
        boolean sameAsOwn = hasTeam && hasCaller && teamSmIds.equals(ownIds);

        Map<String, Object> params = new LinkedHashMap<>();
        List<String> branches = new ArrayList<>(4);
        if (hasTeam) {
            branches.add(buildWeeklyConversionSql("TEAM_CONV", "teamConvIds", teamSmIds, startDate, today, keyword, params));
            branches.add(buildWeeklyConductedSql("TEAM_COND", "teamCondIds", teamSmIds, startDate, today, eligibleModeNames, keyword, params));
        }
        if (hasCaller && !sameAsOwn) {
            branches.add(buildWeeklyConversionSql("OWN_CONV", "ownConvIds", ownIds, startDate, today, keyword, params));
            branches.add(buildWeeklyConductedSql("OWN_COND", "ownCondIds", ownIds, startDate, today, eligibleModeNames, keyword, params));
        }

        String sql = String.join(" UNION ALL ", branches) + " ORDER BY wk_start ASC";
        Query query = entityManager.createNativeQuery(sql);
        bindParameters(query, params);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        for (Object[] row : rows) {
            String series = asString(row[0]);
            LocalDate wk = toLocalDate(row[1]);
            if (series != null && wk != null && bySeries.containsKey(series)) {
                bySeries.get(series).add(new WeeklyCountProjection(wk, toLong(row[2])));
            }
        }
        if (sameAsOwn) {
            bySeries.put("OWN_CONV", bySeries.get("TEAM_CONV"));
            bySeries.put("OWN_COND", bySeries.get("TEAM_COND"));
        }
        return bySeries;
    }

    @Override
    public Map<String, List<WeeklyCountProjection>> aggregateWeeklyTrendsForScopes(
            Map<String, Set<Long>> scopeIdsByPrefix,
            LocalDate startDate,
            LocalDate today,
            List<String> eligibleModeNames,
            String keyword) {
        Map<String, List<WeeklyCountProjection>> bySeries = new LinkedHashMap<>();
        if (scopeIdsByPrefix == null || scopeIdsByPrefix.isEmpty()) {
            return bySeries;
        }

        for (String prefix : scopeIdsByPrefix.keySet()) {
            bySeries.put(prefix + "_CONV", new ArrayList<>());
            bySeries.put(prefix + "_COND", new ArrayList<>());
        }

        if (startDate == null || today == null || today.isBefore(startDate)) {
            return bySeries;
        }

        Map<String, Object> params = new LinkedHashMap<>();
        List<String> branches = new ArrayList<>();
        // Deduplicate identical non-empty ID sets so repeated subsets share a single SQL UNION branch
        Map<Set<Long>, String> executedPrefixByIds = new LinkedHashMap<>();
        Map<String, String> aliasPrefixByRequestedPrefix = new LinkedHashMap<>();
        int scopeIdx = 0;

        for (Map.Entry<String, Set<Long>> entry : scopeIdsByPrefix.entrySet()) {
            String prefix = entry.getKey();
            Set<Long> rawIds = entry.getValue();
            if (rawIds == null || rawIds.isEmpty()) {
                continue;
            }
            Set<Long> normalizedIds = new LinkedHashSet<>(rawIds);
            String canonicalPrefix = executedPrefixByIds.get(normalizedIds);
            if (canonicalPrefix != null) {
                aliasPrefixByRequestedPrefix.put(prefix, canonicalPrefix);
                continue;
            }
            executedPrefixByIds.put(normalizedIds, prefix);
            int idx = scopeIdx++;
            branches.add(buildWeeklyConversionSql(
                    prefix + "_CONV", "convScopeIds" + idx, normalizedIds, startDate, today, keyword, params));
            branches.add(buildWeeklyConductedSql(
                    prefix + "_COND", "condScopeIds" + idx, normalizedIds, startDate, today, eligibleModeNames, keyword, params));
        }

        if (branches.isEmpty()) {
            return bySeries;
        }

        String sql = String.join(" UNION ALL ", branches) + " ORDER BY wk_start ASC";
        Query query = entityManager.createNativeQuery(sql);
        bindParameters(query, params);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        for (Object[] row : rows) {
            String series = asString(row[0]);
            LocalDate wk = toLocalDate(row[1]);
            if (series != null && wk != null && bySeries.containsKey(series)) {
                bySeries.get(series).add(new WeeklyCountProjection(wk, toLong(row[2])));
            }
        }

        for (Map.Entry<String, String> alias : aliasPrefixByRequestedPrefix.entrySet()) {
            bySeries.put(alias.getKey() + "_CONV", bySeries.get(alias.getValue() + "_CONV"));
            bySeries.put(alias.getKey() + "_COND", bySeries.get(alias.getValue() + "_COND"));
        }

        return bySeries;
    }

    private String buildWeeklyConversionSql(
            String seriesKey,
            String scopeParamName,
            Set<Long> scopedIds,
            LocalDate startDate,
            LocalDate today,
            String keyword,
            Map<String, Object> params) {
        params.put("convStartAnchor", Date.valueOf(startDate));
        params.put("convFromDt", Timestamp.valueOf(startDate.atStartOfDay()));
        params.put("convToExclDt", Timestamp.valueOf(today.plusDays(1).atStartOfDay()));
        params.put(scopeParamName, scopedIds);

        StringBuilder sb = new StringBuilder();
        sb.append("SELECT '").append(seriesKey).append("' AS series_kind, ");
        sb.append("GREATEST(:convStartAnchor, DATE_SUB(DATE(l.converted_at), INTERVAL WEEKDAY(DATE(l.converted_at)) DAY)) AS wk_start, ");
        sb.append("COUNT(DISTINCT l.id) AS cnt ");
        sb.append("FROM leads l ");
        sb.append("LEFT JOIN users cu ON cu.id = l.converted_sales_person_id ");
        sb.append("WHERE l.is_deleted = 0 AND l.converted_at IS NOT NULL ");
        sb.append("AND l.converted_sales_person_id IN (:").append(scopeParamName).append(") ");
        sb.append("AND l.converted_at >= :convFromDt AND l.converted_at < :convToExclDt ");
        String kw = escapeLikeBangLower(keyword);
        if (kw != null) {
            params.put("convKw", kw);
            sb.append("AND (LOWER(l.lead_code) LIKE :convKw ESCAPE '!' ");
            sb.append("  OR LOWER(l.client_name) LIKE :convKw ESCAPE '!' ");
            sb.append("  OR LOWER(l.mobile_number) LIKE :convKw ESCAPE '!' ");
            sb.append("  OR LOWER(COALESCE(l.email, '')) LIKE :convKw ESCAPE '!' ");
            sb.append("  OR LOWER(COALESCE(cu.employee_code, '')) LIKE :convKw ESCAPE '!' ");
            sb.append("  OR LOWER(COALESCE(cu.first_name, '')) LIKE :convKw ESCAPE '!' ");
            sb.append("  OR LOWER(COALESCE(cu.last_name, '')) LIKE :convKw ESCAPE '!' ");
            sb.append("  OR LOWER(TRIM(CONCAT(COALESCE(cu.first_name, ''), ' ', COALESCE(cu.last_name, '')))) LIKE :convKw ESCAPE '!') ");
        }
        sb.append("GROUP BY wk_start");
        return sb.toString();
    }

    private String buildWeeklyConductedSql(
            String seriesKey,
            String scopeParamName,
            Set<Long> scopedIds,
            LocalDate startDate,
            LocalDate today,
            List<String> eligibleModeNames,
            String keyword,
            Map<String, Object> params) {
        params.put("condStartDate", Date.valueOf(startDate));
        params.put("condEndDate", Date.valueOf(today));
        params.put("condModes", effectiveModes(eligibleModeNames));
        params.put(scopeParamName, scopedIds);

        StringBuilder sb = new StringBuilder();
        sb.append("SELECT '").append(seriesKey).append("' AS series_kind, ");
        sb.append("GREATEST(:condStartDate, DATE_SUB(m.meeting_date, INTERVAL WEEKDAY(m.meeting_date) DAY)) AS wk_start, ");
        sb.append("COUNT(DISTINCT m.lead_id) AS cnt ");
        sb.append("FROM meetings m ");
        sb.append("INNER JOIN leads l ON l.id = m.lead_id ");
        sb.append("LEFT JOIN users sp ON sp.id = m.assigned_employee_id ");
        sb.append("WHERE m.is_deleted = 0 AND m.status = 'ACTIVE' AND l.is_deleted = 0 ");
        sb.append("AND m.assigned_employee_id IN (:").append(scopeParamName).append(") ");
        sb.append("AND m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' ");
        sb.append("AND m.meeting_mode IN (:condModes) ");
        sb.append("AND m.meeting_date >= :condStartDate AND m.meeting_date <= :condEndDate ");
        String kw = escapeLikeBangLower(keyword);
        if (kw != null) {
            params.put("condKw", kw);
            sb.append("AND (LOWER(m.meeting_code) LIKE :condKw ESCAPE '!' ");
            sb.append("  OR LOWER(COALESCE(l.client_name, '')) LIKE :condKw ESCAPE '!' ");
            sb.append("  OR LOWER(COALESCE(l.lead_code, '')) LIKE :condKw ESCAPE '!' ");
            sb.append("  OR LOWER(COALESCE(l.mobile_number, '')) LIKE :condKw ESCAPE '!' ");
            sb.append("  OR LOWER(COALESCE(sp.employee_code, '')) LIKE :condKw ESCAPE '!' ");
            sb.append("  OR LOWER(COALESCE(sp.first_name, '')) LIKE :condKw ESCAPE '!' ");
            sb.append("  OR LOWER(COALESCE(sp.last_name, '')) LIKE :condKw ESCAPE '!' ");
            sb.append("  OR LOWER(TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))) LIKE :condKw ESCAPE '!') ");
        }
        sb.append("GROUP BY wk_start");
        return sb.toString();
    }

    @Override
    public Page<PendingTaskItemResponse> findDashboardPendingTasks(
            Set<Long> scopedEmployeeIds,
            PendingTaskDrilldownRequest request,
            LocalDate today,
            Pageable pageable) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        PendingTaskDrilldownRequest req = request != null ? request : new PendingTaskDrilldownRequest();
        TaskScope taskScope = req.getTaskScope() != null ? req.getTaskScope() : TaskScope.PENDING;
        TaskType taskTypeFilter = req.getTaskType();
        List<String> eligibleModes = SalesDashboardCriteria.resolveEligibleModeNames(req.getMeetingModes());

        Map<String, Object> params = new LinkedHashMap<>();
        String baseProspectFromWhere = buildProspectFromAndWhere(
                scopedEmployeeIds, today, null, null, eligibleModes, req.getKeyword(), params);

        LocalDate cutoff15 = DateTimeUtil.overdueCutoff15Days(today);
        params.put("cutoff15", Date.valueOf(cutoff15));
        String pendingCondition = "(" + LAST_UPDATED_EXPR + " IS NULL OR " + LAST_UPDATED_EXPR + " >= :cutoff15)";

        String leadDueExpr = taskScope == TaskScope.TODAY ? LEAD_TODAY_DUE_EXPR : ASSIGNMENT_DATE_EXPR;
        String leadBranchCondition = taskScope == TaskScope.TODAY
                ? " AND COALESCE(mt.has_active_task, 0) = 0 AND " + LEAD_TODAY_DUE_EXPR + " = :today"
                : " AND COALESCE(mt.active_followup_count, 0) = 0";

        String leadBranchSql =
                "SELECT 'LEAD_TASK' AS task_type, " +
                "l.id AS lead_id, l.lead_code, l.unique_lead_id, l.client_name, l.mobile_number, l.email, l.location, " +
                "l.lead_status, l.lead_stage, l.priority, " +
                "sp.id AS sp_id, sp.employee_code AS sp_code, " +
                "TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, ''))) AS sp_name, " +
                "NULL AS meeting_id, NULL AS meeting_code, NULL AS meeting_title, " +
                "NULL AS meeting_number, NULL AS meeting_type, NULL AS meeting_mode, " +
                "NULL AS meeting_status, NULL AS meeting_date, NULL AS meeting_time, " +
                "DATE(l.next_plan_date) AS m_next_followup_date, " +
                "COALESCE(NULLIF(TRIM(l.meeting_remarks), ''), NULLIF(TRIM(l.remarks), '')) AS item_remarks, " +
                leadDueExpr + " AS due_date, " +
                ASSIGNMENT_DATE_EXPR + " AS assignment_date, l.assigned_at, " +
                LAST_UPDATED_EXPR + " AS last_updated_date " +
                baseProspectFromWhere + " AND " + pendingCondition + leadBranchCondition;

        String meetingBranchSql = buildPendingTaskMeetingBranchSql(
                baseProspectFromWhere, taskScope, taskTypeFilter, pendingCondition);

        String unionSql;
        if (taskTypeFilter == TaskType.LEAD_TASK) {
            unionSql = leadBranchSql;
        } else if (taskTypeFilter == TaskType.FOLLOW_UP_MEETING || taskTypeFilter == TaskType.MEETING_TASK) {
            unionSql = meetingBranchSql;
        } else {
            unionSql = leadBranchSql + " UNION ALL " + meetingBranchSql;
        }

        String countSql = "SELECT COUNT(*) FROM (" + unionSql + ") tasks_cnt";
        Query countQuery = entityManager.createNativeQuery(countSql);
        bindParameters(countQuery, params);
        long total = toLong(countQuery.getSingleResult());
        if (total == 0L) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        String orderBy = buildPendingTaskOrderBy(pageable.getSort());
        String dataSql = "SELECT task_type, lead_id, lead_code, unique_lead_id, client_name, mobile_number, email, location, " +
                "lead_status, lead_stage, priority, sp_id, sp_code, sp_name, " +
                "meeting_id, meeting_code, meeting_title, meeting_number, meeting_type, meeting_mode, meeting_status, " +
                "meeting_date, meeting_time, m_next_followup_date, item_remarks, due_date, " +
                "assignment_date, assigned_at, last_updated_date " +
                "FROM (" + unionSql + ") tasks " + orderBy;

        Query dataQuery = entityManager.createNativeQuery(dataSql);
        bindParameters(dataQuery, params);
        dataQuery.setFirstResult((int) pageable.getOffset());
        dataQuery.setMaxResults(pageable.getPageSize());

        @SuppressWarnings("unchecked")
        List<Object[]> rows = dataQuery.getResultList();
        List<PendingTaskItemResponse> content = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            content.add(PendingTaskItemResponse.builder()
                    .taskType(asString(row[0]))
                    .leadId(toNullableLong(row[1]))
                    .leadCode(asString(row[2]))
                    .uniqueLeadId(asString(row[3]))
                    .clientName(asString(row[4]))
                    .mobileNumber(asString(row[5]))
                    .email(asString(row[6]))
                    .location(asString(row[7]))
                    .leadStatus(parseEnum(LeadStatus.class, row[8]))
                    .leadStage(parseEnum(LeadStage.class, row[9]))
                    .priority(parseEnum(LeadPriority.class, row[10]))
                    .assignedSalesPersonId(toNullableLong(row[11]))
                    .assignedEmployeeCode(asString(row[12]))
                    .assignedEmployeeName(normalizeBlankToNull(asString(row[13])))
                    .meetingId(toNullableLong(row[14]))
                    .meetingCode(asString(row[15]))
                    .meetingTitle(asString(row[16]))
                    .meetingNumber(toNullableInteger(row[17]))
                    .meetingType(parseEnum(MeetingType.class, row[18]))
                    .meetingMode(parseEnum(MeetingMode.class, row[19]))
                    .meetingStatus(parseEnum(MeetingStatus.class, row[20]))
                    .meetingDate(toLocalDate(row[21]))
                    .meetingTime(toLocalTime(row[22]))
                    .nextFollowupDate(toLocalDate(row[23]))
                    .lastRemarks(asString(row[24]))
                    .dueDate(toLocalDate(row[25]))
                    .assignmentDate(toLocalDate(row[26]))
                    .assignedAt(toLocalDateTime(row[27]))
                    .lastUpdatedDate(toLocalDate(row[28]))
                    .build());
        }
        enrichPendingTaskPageDetails(content, eligibleModes);
        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public Page<WeeklyMeetingProspectItemResponse> findWeeklyConductedProspects(
            Set<Long> scopedEmployeeIds,
            WeeklyMeetingProspectDrilldownRequest request,
            LocalDate fromDate,
            LocalDate toDate,
            Pageable pageable) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()
                || fromDate == null || toDate == null || toDate.isBefore(fromDate)) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        WeeklyMeetingProspectDrilldownRequest req = request != null ? request : new WeeklyMeetingProspectDrilldownRequest();
        List<String> eligibleModes = SalesDashboardCriteria.resolveEligibleModeNames(req.getMeetingModes());

        Map<String, Object> params = new LinkedHashMap<>();
        String fromWhere = buildWeeklyConductedFromAndWhere(
                scopedEmployeeIds, fromDate, toDate, eligibleModes, req.getKeyword(), params);

        String countSql = "SELECT COUNT(DISTINCT m.lead_id) " + fromWhere;
        Query countQuery = entityManager.createNativeQuery(countSql);
        bindParameters(countQuery, params);
        long total = toLong(countQuery.getSingleResult());
        if (total == 0L) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        String orderBy = buildWeeklyMeetingProspectOrderBy(pageable.getSort());
        String dataSql = "SELECT lead_id, lead_code, unique_lead_id, client_name, mobile_number, email, location, " +
                "lead_status, lead_stage, priority, assigned_emp_id, assigned_emp_code, assigned_emp_name, " +
                "meeting_id, meeting_code, meeting_title, meeting_number, meeting_type, meeting_mode, meeting_status, " +
                "meeting_date, meeting_time, next_followup_date, last_remarks, week_meetings_count " +
                "FROM (" +
                "  SELECT l.id AS lead_id, l.lead_code, l.unique_lead_id, l.client_name, l.mobile_number, l.email, l.location, " +
                "  l.lead_status, l.lead_stage, l.priority, " +
                "  sp.id AS assigned_emp_id, sp.employee_code AS assigned_emp_code, " +
                "  TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, ''))) AS assigned_emp_name, " +
                "  m.id AS meeting_id, m.meeting_code, m.meeting_title, m.meeting_sequence AS meeting_number, " +
                "  m.meeting_type, m.meeting_mode, m.meeting_status, " +
                "  m.meeting_date, m.meeting_time, DATE(m.next_meeting_date) AS next_followup_date, " +
                "  COALESCE(NULLIF(TRIM(m.remarks), ''), NULLIF(TRIM(l.meeting_remarks), ''), NULLIF(TRIM(l.remarks), '')) AS last_remarks, " +
                "  ROW_NUMBER() OVER (PARTITION BY m.lead_id ORDER BY m.meeting_date DESC, m.id DESC) AS rn, " +
                "  COUNT(*) OVER (PARTITION BY m.lead_id) AS week_meetings_count " +
                fromWhere +
                ") ranked WHERE ranked.rn = 1 " + orderBy;

        Query dataQuery = entityManager.createNativeQuery(dataSql);
        bindParameters(dataQuery, params);
        dataQuery.setFirstResult((int) pageable.getOffset());
        dataQuery.setMaxResults(pageable.getPageSize());

        @SuppressWarnings("unchecked")
        List<Object[]> rows = dataQuery.getResultList();
        List<WeeklyMeetingProspectItemResponse> content = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            content.add(WeeklyMeetingProspectItemResponse.builder()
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
                    .meetingId(toNullableLong(row[13]))
                    .meetingCode(asString(row[14]))
                    .meetingTitle(asString(row[15]))
                    .meetingNumber(toNullableInteger(row[16]))
                    .meetingType(parseEnum(MeetingType.class, row[17]))
                    .meetingMode(parseEnum(MeetingMode.class, row[18]))
                    .meetingStatus(parseEnum(MeetingStatus.class, row[19]))
                    .meetingDate(toLocalDate(row[20]))
                    .meetingTime(toLocalTime(row[21]))
                    .nextFollowupDate(toLocalDate(row[22]))
                    .lastRemarks(asString(row[23]))
                    .weekMeetingsCount(toLong(row[24]))
                    .build());
        }
        enrichWeeklyMeetingProspectCounts(content, eligibleModes);
        return new PageImpl<>(content, pageable, total);
    }

    private String buildPendingTaskMeetingBranchSql(
            String prospectBase,
            TaskScope taskScope,
            TaskType taskTypeFilter,
            String pendingCondition) {
        int whereIdx = prospectBase.lastIndexOf("WHERE l.assigned_sales_person_id");
        String joins = prospectBase.substring(0, whereIdx);
        String whereClause = prospectBase.substring(whereIdx);

        String meetingTypePredicate = taskScope == TaskScope.PENDING
                ? " AND m2.meeting_type = 'FOLLOW_UP'"
                : (taskTypeFilter == TaskType.FOLLOW_UP_MEETING ? " AND m2.meeting_type = 'FOLLOW_UP'" : "");
        String meetingDatePredicate = taskScope == TaskScope.TODAY
                ? " AND m2.meeting_date = :today"
                : "";

        return "SELECT CASE WHEN m2.meeting_type = 'FOLLOW_UP' THEN 'FOLLOW_UP_MEETING' ELSE 'MEETING_TASK' END AS task_type, " +
                "l.id AS lead_id, l.lead_code, l.unique_lead_id, l.client_name, l.mobile_number, l.email, l.location, " +
                "l.lead_status, l.lead_stage, l.priority, " +
                "sp.id AS sp_id, sp.employee_code AS sp_code, " +
                "TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, ''))) AS sp_name, " +
                "m2.id AS meeting_id, m2.meeting_code, m2.meeting_title, " +
                "m2.meeting_sequence AS meeting_number, m2.meeting_type, m2.meeting_mode, " +
                "m2.meeting_status, m2.meeting_date, m2.meeting_time, " +
                "DATE(m2.next_meeting_date) AS m_next_followup_date, " +
                "NULLIF(TRIM(m2.remarks), '') AS item_remarks, " +
                "m2.meeting_date AS due_date, " +
                ASSIGNMENT_DATE_EXPR + " AS assignment_date, l.assigned_at, " +
                LAST_UPDATED_EXPR + " AS last_updated_date " +
                joins +
                "INNER JOIN meetings m2 ON m2.lead_id = l.id AND m2.is_deleted = 0 AND m2.status = 'ACTIVE' " +
                "AND m2.meeting_status IN ('SCHEDULED', 'RESCHEDULED') " +
                "AND m2.meeting_mode IN (:eligibleModes)" +
                meetingTypePredicate +
                meetingDatePredicate + " " +
                whereClause +
                " AND " + pendingCondition;
    }

    private String buildWeeklyConductedFromAndWhere(
            Set<Long> scopedEmployeeIds,
            LocalDate fromDate,
            LocalDate toDate,
            List<String> eligibleModeNames,
            String keyword,
            Map<String, Object> params) {
        params.put("scopedIds", scopedEmployeeIds);
        params.put("eligibleModes", effectiveModes(eligibleModeNames));
        params.put("wStartDate", Date.valueOf(fromDate));
        params.put("wEndDate", Date.valueOf(toDate));

        StringBuilder sb = new StringBuilder();
        sb.append("FROM meetings m ");
        sb.append("INNER JOIN leads l ON l.id = m.lead_id ");
        sb.append("LEFT JOIN users sp ON sp.id = m.assigned_employee_id ");
        sb.append("WHERE m.is_deleted = 0 AND m.status = 'ACTIVE' ");
        sb.append("AND l.is_deleted = 0 ");
        sb.append("AND m.assigned_employee_id IN (:scopedIds) ");
        sb.append("AND m.meeting_status = 'COMPLETED' ");
        sb.append("AND m.meeting_conducted = 'CONDUCTED' ");
        sb.append("AND m.meeting_mode IN (:eligibleModes) ");
        sb.append("AND m.meeting_date >= :wStartDate AND m.meeting_date <= :wEndDate ");

        String kw = escapeLikeBangLower(keyword);
        if (kw != null) {
            params.put("kw", kw);
            sb.append("AND (LOWER(m.meeting_code) LIKE :kw ESCAPE '!' ");
            sb.append("OR LOWER(COALESCE(l.client_name, '')) LIKE :kw ESCAPE '!' ");
            sb.append("OR LOWER(COALESCE(l.lead_code, '')) LIKE :kw ESCAPE '!' ");
            sb.append("OR LOWER(COALESCE(l.mobile_number, '')) LIKE :kw ESCAPE '!' ");
            sb.append("OR LOWER(COALESCE(sp.employee_code, '')) LIKE :kw ESCAPE '!' ");
            sb.append("OR LOWER(COALESCE(sp.first_name, '')) LIKE :kw ESCAPE '!' ");
            sb.append("OR LOWER(COALESCE(sp.last_name, '')) LIKE :kw ESCAPE '!' ");
            sb.append("OR LOWER(TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))) LIKE :kw ESCAPE '!') ");
        }
        return sb.toString();
    }

    private void enrichProspectPageDetails(
            List<ProspectDashboardItemResponse> content,
            List<String> eligibleModes) {
        if (content == null || content.isEmpty()) {
            return;
        }
        Set<Long> leadIds = new LinkedHashSet<>();
        for (ProspectDashboardItemResponse item : content) {
            if (item.getLeadId() != null) {
                leadIds.add(item.getLeadId());
            }
        }
        if (leadIds.isEmpty()) {
            return;
        }

        String sql = "SELECT l.id, " +
                "last_completed.last_meeting_date, " +
                "COALESCE(active_m.active_remarks, last_completed.completed_remarks, NULLIF(TRIM(l.meeting_remarks), ''), NULLIF(TRIM(l.remarks), '')) AS last_remarks, " +
                "COALESCE(DATE(active_m.next_meeting_date), DATE(last_completed.next_meeting_date), DATE(l.next_plan_date)) AS next_followup_date, " +
                "COALESCE(active_m.meeting_date, DATE(l.next_plan_date), " + ASSIGNMENT_DATE_EXPR + ") AS due_date, " +
                "active_m.meeting_id, active_m.meeting_code, active_m.meeting_title, active_m.meeting_sequence, active_m.meeting_status " +
                "FROM leads l " +
                "LEFT JOIN (" +
                "  SELECT m.lead_id, m.id AS meeting_id, m.meeting_code, m.meeting_title, m.meeting_sequence, m.meeting_status, " +
                "    m.meeting_date, m.next_meeting_date, NULLIF(TRIM(m.remarks), '') AS active_remarks, " +
                "    ROW_NUMBER() OVER (PARTITION BY m.lead_id ORDER BY m.meeting_date ASC, m.id DESC) AS rn " +
                "  FROM meetings m " +
                "  WHERE m.lead_id IN (:leadIds) AND m.is_deleted = 0 AND m.status = 'ACTIVE' " +
                "    AND m.meeting_status IN ('SCHEDULED', 'RESCHEDULED')" +
                ") active_m ON active_m.lead_id = l.id AND active_m.rn = 1 " +
                "LEFT JOIN (" +
                "  SELECT m.lead_id, m.meeting_date AS last_meeting_date, m.next_meeting_date, " +
                "    NULLIF(TRIM(m.remarks), '') AS completed_remarks, " +
                "    ROW_NUMBER() OVER (PARTITION BY m.lead_id ORDER BY m.meeting_date DESC, m.id DESC) AS rn " +
                "  FROM meetings m " +
                "  WHERE m.lead_id IN (:leadIds) AND m.is_deleted = 0 AND m.status = 'ACTIVE' " +
                "    AND m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' " +
                "    AND m.meeting_mode IN (:eligibleModes)" +
                ") last_completed ON last_completed.lead_id = l.id AND last_completed.rn = 1 " +
                "WHERE l.id IN (:leadIds)";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("leadIds", leadIds);
        query.setParameter("eligibleModes", effectiveModes(eligibleModes));

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        Map<Long, Object[]> byLeadId = new HashMap<>(rows.size());
        for (Object[] row : rows) {
            Long id = toNullableLong(row[0]);
            if (id != null) {
                byLeadId.put(id, row);
            }
        }
        for (ProspectDashboardItemResponse item : content) {
            Object[] row = byLeadId.get(item.getLeadId());
            if (row != null) {
                item.setLastMeetingDate(toLocalDate(row[1]));
                item.setLastRemarks(asString(row[2]));
                item.setNextFollowupDate(toLocalDate(row[3]));
                item.setDueDate(toLocalDate(row[4]));
                item.setActiveMeetingId(toNullableLong(row[5]));
                item.setActiveMeetingCode(asString(row[6]));
                item.setActiveMeetingTitle(asString(row[7]));
                item.setActiveMeetingNumber(toNullableInteger(row[8]));
                item.setActiveMeetingStatus(parseEnum(MeetingStatus.class, row[9]));
            }
        }
    }

    private void enrichConversionPageDetails(List<ConversionDashboardItemResponse> content) {
        if (content == null || content.isEmpty()) {
            return;
        }
        Set<Long> leadIds = new LinkedHashSet<>();
        for (ConversionDashboardItemResponse item : content) {
            if (item.getLeadId() != null) {
                leadIds.add(item.getLeadId());
            }
        }
        if (leadIds.isEmpty()) {
            return;
        }

        String sql = "SELECT l.id, c.id AS client_id, c.client_code, " +
                "COALESCE(last_m.meeting_remarks, NULLIF(TRIM(l.meeting_remarks), ''), NULLIF(TRIM(l.remarks), '')) AS last_remarks, " +
                "COALESCE(cnt_m.completed_cnt, 0) AS completed_cnt " +
                "FROM leads l " +
                "LEFT JOIN clients c ON c.lead_id = l.id AND c.is_deleted = 0 " +
                "LEFT JOIN (" +
                "  SELECT m.lead_id, COUNT(*) AS completed_cnt " +
                "  FROM meetings m " +
                "  WHERE m.lead_id IN (:leadIds) AND m.is_deleted = 0 AND m.status = 'ACTIVE' " +
                "    AND m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' " +
                "    AND m.meeting_mode IN (:eligibleModes) " +
                "  GROUP BY m.lead_id" +
                ") cnt_m ON cnt_m.lead_id = l.id " +
                "LEFT JOIN (" +
                "  SELECT m.lead_id, NULLIF(TRIM(m.remarks), '') AS meeting_remarks, " +
                "    ROW_NUMBER() OVER (PARTITION BY m.lead_id ORDER BY m.meeting_date DESC, m.id DESC) AS rn " +
                "  FROM meetings m " +
                "  WHERE m.lead_id IN (:leadIds) AND m.is_deleted = 0 AND m.status = 'ACTIVE' " +
                "    AND m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED'" +
                ") last_m ON last_m.lead_id = l.id AND last_m.rn = 1 " +
                "WHERE l.id IN (:leadIds)";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("leadIds", leadIds);
        query.setParameter("eligibleModes", SalesDashboardCriteria.ELIGIBLE_MEETING_MODE_NAMES);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        Map<Long, Object[]> byLeadId = new HashMap<>(rows.size());
        for (Object[] row : rows) {
            Long id = toNullableLong(row[0]);
            if (id != null) {
                byLeadId.put(id, row);
            }
        }
        for (ConversionDashboardItemResponse item : content) {
            Object[] row = byLeadId.get(item.getLeadId());
            if (row != null) {
                item.setClientId(toNullableLong(row[1]));
                item.setClientCode(asString(row[2]));
                item.setLastRemarks(asString(row[3]));
                item.setCompletedMeetingsCount(toLong(row[4]));
            }
        }
    }

    private void enrichPendingTaskPageDetails(
            List<PendingTaskItemResponse> content,
            List<String> eligibleModes) {
        if (content == null || content.isEmpty()) {
            return;
        }
        Set<Long> leadIds = new LinkedHashSet<>();
        for (PendingTaskItemResponse item : content) {
            if (item.getLeadId() != null) {
                leadIds.add(item.getLeadId());
            }
        }
        if (leadIds.isEmpty()) {
            return;
        }

        String sql = "SELECT l.id, agg_completed.last_meeting_date, last_completed.completed_remarks, " +
                "COALESCE(DATE(last_completed.next_meeting_date), DATE(l.next_plan_date)) AS next_followup_date, " +
                "COALESCE(agg_completed.completed_cnt, 0) AS completed_cnt " +
                "FROM leads l " +
                "LEFT JOIN (" +
                "  SELECT m.lead_id, MAX(m.meeting_date) AS last_meeting_date, COUNT(*) AS completed_cnt " +
                "  FROM meetings m " +
                "  WHERE m.lead_id IN (:leadIds) AND m.is_deleted = 0 AND m.status = 'ACTIVE' " +
                "    AND m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' " +
                "    AND m.meeting_mode IN (:eligibleModes) " +
                "  GROUP BY m.lead_id" +
                ") agg_completed ON agg_completed.lead_id = l.id " +
                "LEFT JOIN (" +
                "  SELECT m.lead_id, m.next_meeting_date, NULLIF(TRIM(m.remarks), '') AS completed_remarks, " +
                "    ROW_NUMBER() OVER (PARTITION BY m.lead_id ORDER BY m.meeting_date DESC, m.id DESC) AS rn " +
                "  FROM meetings m " +
                "  WHERE m.lead_id IN (:leadIds) AND m.is_deleted = 0 AND m.status = 'ACTIVE' " +
                "    AND m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' " +
                "    AND m.meeting_mode IN (:eligibleModes)" +
                ") last_completed ON last_completed.lead_id = l.id AND last_completed.rn = 1 " +
                "WHERE l.id IN (:leadIds)";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("leadIds", leadIds);
        query.setParameter("eligibleModes", effectiveModes(eligibleModes));

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        Map<Long, Object[]> byLeadId = new HashMap<>(rows.size());
        for (Object[] row : rows) {
            Long id = toNullableLong(row[0]);
            if (id != null) {
                byLeadId.put(id, row);
            }
        }
        for (PendingTaskItemResponse item : content) {
            Object[] row = byLeadId.get(item.getLeadId());
            if (row != null) {
                item.setLastMeetingDate(toLocalDate(row[1]));
                if (!StringUtils.hasText(item.getLastRemarks())) {
                    item.setLastRemarks(normalizeBlankToNull(asString(row[2])));
                }
                if (item.getNextFollowupDate() == null) {
                    item.setNextFollowupDate(toLocalDate(row[3]));
                }
                item.setCompletedMeetingsCount(toLong(row[4]));
            }
        }
    }

    private void enrichWeeklyMeetingProspectCounts(
            List<WeeklyMeetingProspectItemResponse> content,
            List<String> eligibleModes) {
        if (content == null || content.isEmpty()) {
            return;
        }
        Set<Long> leadIds = new LinkedHashSet<>();
        for (WeeklyMeetingProspectItemResponse item : content) {
            if (item.getLeadId() != null) {
                leadIds.add(item.getLeadId());
            }
        }
        if (leadIds.isEmpty()) {
            return;
        }

        String sql = "SELECT m.lead_id, COUNT(*) " +
                "FROM meetings m " +
                "WHERE m.lead_id IN (:leadIds) AND m.is_deleted = 0 AND m.status = 'ACTIVE' " +
                "  AND m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' " +
                "  AND m.meeting_mode IN (:eligibleModes) " +
                "GROUP BY m.lead_id";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("leadIds", leadIds);
        query.setParameter("eligibleModes", effectiveModes(eligibleModes));

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        Map<Long, Long> counts = new HashMap<>(rows.size());
        for (Object[] row : rows) {
            Long id = toNullableLong(row[0]);
            if (id != null) {
                counts.put(id, toLong(row[1]));
            }
        }
        for (WeeklyMeetingProspectItemResponse item : content) {
            item.setCompletedMeetingsCount(counts.getOrDefault(item.getLeadId(), 0L));
        }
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
        enrichConversionPageDetails(content);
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
        LocalDate prevWeekStart = SalesDashboardDateUtil.previousWeekMonday(today);
        LocalDate prevWeekEnd = SalesDashboardDateUtil.previousWeekSunday(today);

        params.put("scopedIds", scopedEmployeeIds);
        params.put("excludedStatuses", SalesDashboardCriteria.EXCLUDED_PROSPECT_STATUS_NAMES);
        params.put("excludedDupStatus", SalesDashboardCriteria.EXCLUDED_DUPLICATE_STATUS_NAME);
        params.put("eligibleModes", effectiveModes(eligibleModeNames));
        params.put("start30", Date.valueOf(start30));
        params.put("today", Date.valueOf(today));
        params.put("prevWeekStart", Date.valueOf(prevWeekStart));
        params.put("prevWeekEnd", Date.valueOf(prevWeekEnd));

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
        sb.append("    SUM(CASE WHEN m.meeting_status IN ('SCHEDULED', 'RESCHEDULED') ");
        sb.append("              AND m.meeting_mode IN (:eligibleModes) ");
        sb.append("              AND m.meeting_date = :today ");
        sb.append("             THEN 1 ELSE 0 END) AS today_active_meeting_count, ");
        sb.append("    MAX(CASE WHEN m.meeting_status IN ('COMPLETED', 'NOT_CONDUCTED') ");
        sb.append("              AND mv.id IS NOT NULL AND mv.is_deleted = 0 ");
        sb.append("              AND mv.verification_status = 'VERIFIED' AND mv.verified_at IS NOT NULL ");
        sb.append("             THEN DATE(mv.verified_at) ELSE NULL END) AS last_verified_date, ");
        sb.append("    SUM(CASE WHEN m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' ");
        sb.append("              AND m.meeting_mode IN (:eligibleModes) ");
        sb.append("              AND m.meeting_date BETWEEN :start30 AND :today ");
        sb.append("             THEN 1 ELSE 0 END) AS completed_30d_count, ");
        sb.append("    SUM(CASE WHEN m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' ");
        sb.append("              AND m.meeting_mode IN (:eligibleModes) ");
        sb.append("              AND m.meeting_date BETWEEN :prevWeekStart AND :prevWeekEnd ");
        sb.append("             THEN 1 ELSE 0 END) AS completed_prev_week_count, ");
        sb.append("    SUM(CASE WHEN m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' ");
        sb.append("              AND m.meeting_mode IN (:eligibleModes) ");
        sb.append("             THEN 1 ELSE 0 END) AS completed_lifetime_count, ");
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

    private String buildPendingTaskOrderBy(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return "ORDER BY (tasks.due_date IS NULL) ASC, tasks.due_date ASC, (tasks.last_updated_date IS NULL) ASC, tasks.last_updated_date ASC, tasks.lead_id DESC, COALESCE(tasks.meeting_id, 0) DESC";
        }
        List<String> clauses = new ArrayList<>();
        boolean hasDeterministicKey = false;
        for (Sort.Order order : sort) {
            String dir = order.isAscending() ? "ASC" : "DESC";
            String prop = order.getProperty();
            if ("id".equals(prop) || "leadId".equals(prop)) {
                clauses.add("tasks.lead_id " + dir);
                hasDeterministicKey = true;
            } else if ("dueDate".equals(prop)) {
                if ("ASC".equals(dir)) {
                    clauses.add("(tasks.due_date IS NULL) ASC, tasks.due_date ASC");
                } else {
                    clauses.add("tasks.due_date DESC");
                }
            } else if ("lastUpdatedDate".equals(prop)) {
                if ("ASC".equals(dir)) {
                    clauses.add("(tasks.last_updated_date IS NULL) ASC, tasks.last_updated_date ASC");
                } else {
                    clauses.add("tasks.last_updated_date DESC");
                }
            } else {
                String expr = switch (prop) {
                    case "taskType" -> "tasks.task_type";
                    case "leadCode" -> "tasks.lead_code";
                    case "clientName" -> "tasks.client_name";
                    case "meetingDate" -> "tasks.meeting_date";
                    case "assignedEmployeeName" -> "tasks.sp_name";
                    default -> throw new BadRequestException("Unsupported pending task sort property: " + prop);
                };
                clauses.add(expr + " " + dir);
            }
        }
        if (!hasDeterministicKey) {
            clauses.add("tasks.lead_id DESC");
            clauses.add("COALESCE(tasks.meeting_id, 0) DESC");
        }
        return "ORDER BY " + String.join(", ", clauses);
    }

    private String buildWeeklyMeetingProspectOrderBy(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return "ORDER BY ranked.meeting_date DESC, ranked.meeting_id DESC, ranked.lead_id DESC";
        }
        List<String> clauses = new ArrayList<>();
        boolean hasId = false;
        for (Sort.Order order : sort) {
            String dir = order.isAscending() ? "ASC" : "DESC";
            String prop = order.getProperty();
            if ("id".equals(prop) || "leadId".equals(prop)) {
                clauses.add("ranked.lead_id " + dir);
                hasId = true;
            } else {
                String expr = switch (prop) {
                    case "meetingDate" -> "ranked.meeting_date";
                    case "leadCode" -> "ranked.lead_code";
                    case "clientName" -> "ranked.client_name";
                    case "weekMeetingsCount" -> "ranked.week_meetings_count";
                    case "assignedEmployeeName" -> "ranked.assigned_emp_name";
                    default -> throw new BadRequestException("Unsupported weekly meeting prospect sort property: " + prop);
                };
                clauses.add(expr + " " + dir);
            }
        }
        if (!hasId) {
            clauses.add("ranked.meeting_id DESC");
            clauses.add("ranked.lead_id DESC");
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

    /**
     * Non-overlapping Today's Task count per eligible non-overdue prospect:
     * active scheduled/rescheduled eligible-mode meetings due today take precedence;
     * otherwise unscheduled prospects (has_active_task = 0) due today by next_plan_date
     * or assignment_date contribute 1.
     */
    private String todaysTaskExpr(String pendingCondition) {
        return "CASE WHEN " + pendingCondition + " THEN " +
                "CASE WHEN COALESCE(mt.today_active_meeting_count, 0) > 0 " +
                "THEN COALESCE(mt.today_active_meeting_count, 0) " +
                "WHEN COALESCE(mt.has_active_task, 0) = 0 AND " + LEAD_TODAY_DUE_EXPR + " = :today " +
                "THEN 1 ELSE 0 END " +
                "ELSE 0 END";
    }

    private String cumulativeProspectColumnsSql() {
        StringBuilder sb = new StringBuilder();
        for (int k = SalesDashboardCriteria.MIN_CUMULATIVE_MEETING_THRESHOLD;
             k <= SalesDashboardCriteria.MAX_CUMULATIVE_MEETING_THRESHOLD;
             k++) {
            if (k > SalesDashboardCriteria.MIN_CUMULATIVE_MEETING_THRESHOLD) {
                sb.append(", ");
            }
            sb.append("COALESCE(SUM(CASE WHEN COALESCE(mt.completed_lifetime_count, 0) >= ")
                    .append(k).append(" THEN 1 ELSE 0 END), 0) AS cum_").append(k);
        }
        return sb.toString();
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

    private Integer toNullableInteger(Object val) {
        return val == null ? null : ((Number) val).intValue();
    }

    private LocalTime toLocalTime(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof LocalTime lt) {
            return lt;
        }
        if (val instanceof Time t) {
            return t.toLocalTime();
        }
        return LocalTime.parse(val.toString());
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

    @Override
    public List<EmployeeClientMetricsProjection> aggregateClientMetricsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate today,
            LocalDate fromDate,
            LocalDate toDate,
            boolean hasMeetingModeFilter,
            List<String> eligibleModeNames,
            String keyword,
            int notMetWeeks) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return List.of();
        }

        LocalDate weekStart = DateTimeUtil.startOfWeekMonday(today);
        LocalDate weekEnd = DateTimeUtil.endOfWeekSunday(today);
        LocalDate prevWeekStart = SalesDashboardDateUtil.previousWeekMonday(today);
        LocalDate prevWeekEnd = SalesDashboardDateUtil.previousWeekSunday(today);
        LocalDate last2MStart = SalesDashboardDateUtil.last2MonthsStartDate(today);
        LocalDate notMetFrom = SalesDashboardDateUtil.notMetFromDate(today, notMetWeeks);
        LocalDate minRecencyDate = notMetFrom.isBefore(prevWeekStart) ? notMetFrom : prevWeekStart;
        if (last2MStart.isBefore(minRecencyDate)) {
            minRecencyDate = last2MStart;
        }
        List<YearMonth> months = DateTimeUtil.last4CalendarMonths(today);
        LocalDate m0Start = months.get(0).atDay(1);
        LocalDate m0End = months.get(0).atEndOfMonth();
        LocalDate m1Start = months.get(1).atDay(1);
        LocalDate m1End = months.get(1).atEndOfMonth();
        LocalDate m2Start = months.get(2).atDay(1);
        LocalDate m2End = months.get(2).atEndOfMonth();
        LocalDate m3Start = months.get(3).atDay(1);
        LocalDate m3End = months.get(3).atEndOfMonth();

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("clientScopedIds", scopedEmployeeIds);
        params.put("cmModes", effectiveModes(eligibleModeNames));
        params.put("cmToday", Date.valueOf(today));
        params.put("cmWeekStart", Date.valueOf(weekStart));
        params.put("cmWeekEnd", Date.valueOf(weekEnd));
        params.put("cmPrevWeekStart", Date.valueOf(prevWeekStart));
        params.put("cmPrevWeekEnd", Date.valueOf(prevWeekEnd));
        params.put("cmLast2MStart", Date.valueOf(last2MStart));
        params.put("cmNotMetFrom", Date.valueOf(notMetFrom));
        params.put("cmMinRecencyDate", Date.valueOf(minRecencyDate));
        params.put("cmM0Start", Date.valueOf(m0Start));
        params.put("cmM0End", Date.valueOf(m0End));
        params.put("cmM1Start", Date.valueOf(m1Start));
        params.put("cmM1End", Date.valueOf(m1End));
        params.put("cmM2Start", Date.valueOf(m2Start));
        params.put("cmM2End", Date.valueOf(m2End));
        params.put("cmM3Start", Date.valueOf(m3Start));
        params.put("cmM3End", Date.valueOf(m3End));
        params.put("cmM3StartTs", Timestamp.valueOf(m3Start.atStartOfDay()));
        params.put("cmM3EndExclTs", Timestamp.valueOf(m3End.plusDays(1).atStartOfDay()));
        params.put("cmM2StartTs", Timestamp.valueOf(m2Start.atStartOfDay()));
        params.put("cmM2EndExclTs", Timestamp.valueOf(m2End.plusDays(1).atStartOfDay()));

        String cmRangeCond = buildDateRangeCondition("cm.meeting_date", "cmFromDate", "cmToDate", fromDate, toDate, params);
        String leadMtgRangeCond = buildDateRangeCondition("m.meeting_date", "cmFromDate", "cmToDate", fromDate, toDate, params);

        String kw = escapeLikeBangLower(keyword);
        String clientKwSql = "";
        String meetingKwSql = "";
        String leadKwSql = "";
        String convKwSql = "";
        String updateKwSql = "";
        if (kw != null) {
            params.put("clientKw", kw);
            clientKwSql = " AND (LOWER(c.client_code) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(c.client_name) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(c.mobile_number) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(c.email, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.employee_code, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.first_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.last_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))) LIKE :clientKw ESCAPE '!')";
            meetingKwSql = " AND (LOWER(cm.meeting_code) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(c.client_code) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(c.client_name) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(c.mobile_number) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(c.email, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.employee_code, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.first_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.last_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))) LIKE :clientKw ESCAPE '!')";
            leadKwSql = " AND (LOWER(l.lead_code) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(l.client_name) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(l.mobile_number) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(l.email, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.employee_code, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.first_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.last_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))) LIKE :clientKw ESCAPE '!')";
            convKwSql = " AND (LOWER(l.lead_code) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(l.client_name) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(l.mobile_number) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(l.email, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(cu.employee_code, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(cu.first_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(cu.last_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(TRIM(CONCAT(COALESCE(cu.first_name, ''), ' ', COALESCE(cu.last_name, '')))) LIKE :clientKw ESCAPE '!')";
            updateKwSql = " AND (LOWER(m.meeting_code) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(l.client_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(l.lead_code, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(l.mobile_number, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.employee_code, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.first_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(COALESCE(sp.last_name, '')) LIKE :clientKw ESCAPE '!' "
                    + "OR LOWER(TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))) LIKE :clientKw ESCAPE '!')";
        }

        String portfolioBranch = "SELECT c.sales_person_id AS emp_id, "
                + "COUNT(DISTINCT c.id) AS total_clients, "
                + "COALESCE(SUM(CASE WHEN c.lead_id IS NULL THEN 1 ELSE 0 END), 0) AS crm_assigned_clients, "
                + "COALESCE(SUM(CASE WHEN c.lead_id IS NOT NULL THEN 1 ELSE 0 END), 0) AS converted_clients, "
                + "COALESCE(SUM(CASE WHEN c.client_status = 'ACTIVE' THEN 1 ELSE 0 END), 0) AS active_clients, "
                + "COALESCE(SUM(CASE WHEN c.client_status = 'INACTIVE' THEN 1 ELSE 0 END), 0) AS inactive_clients, "
                + "COALESCE(SUM(CASE WHEN c.client_status = 'SUSPENDED' THEN 1 ELSE 0 END), 0) AS suspended_clients, "
                + "COALESCE(SUM(CASE WHEN c.client_status = 'ACTIVE' AND c.next_followup_date IS NOT NULL AND c.next_followup_date >= :cmToday THEN 1 ELSE 0 END), 0) AS pending_client_followups, "
                + "COALESCE(SUM(CASE WHEN c.client_status = 'ACTIVE' AND c.next_followup_date IS NOT NULL AND c.next_followup_date < :cmToday THEN 1 ELSE 0 END), 0) AS overdue_client_followups, "
                + "0 AS cm_total, 0 AS cm_scheduled, 0 AS cm_completed, 0 AS cm_rescheduled, "
                + "0 AS cm_cancelled, 0 AS cm_no_show, 0 AS cm_not_conducted, 0 AS cm_pending, "
                + "0 AS cmv_pending, 0 AS cmv_verified, 0 AS cmv_rejected, 0 AS cmv_clarification, "
                + "0 AS cm_today, 0 AS cm_week, 0 AS cm_this_month, 0 AS cm_last_month, "
                + "0 AS cm_m0, 0 AS cm_m1, 0 AS cm_m2, 0 AS cm_m3, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_total, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_today, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_week, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_this_month, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_last_month, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m0, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m1, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m2, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m3, "
                + "0 AS l_total, 0 AS l_new, 0 AS l_calling, 0 AS l_followup, "
                + "0 AS l_mtg_sched, 0 AS l_mtg_comp, 0 AS l_active_work, 0 AS l_converted, "
                + "0 AS total_lead_conversions, 0 AS l_conv_this_month, 0 AS l_conv_last_month, 0 AS lead_mtg_updates, "
                + "COALESCE(SUM(CASE WHEN c.lead_id IS NULL "
                + "AND COALESCE(c.client_since, c.assignment_date, DATE(c.created_at)) BETWEEN :cmM3Start AND :cmM3End "
                + "THEN 1 ELSE 0 END), 0) AS c_new_reg_this_month, "
                + "COALESCE(SUM(CASE WHEN c.lead_id IS NULL "
                + "AND COALESCE(c.client_since, c.assignment_date, DATE(c.created_at)) BETWEEN :cmM2Start AND :cmM2End "
                + "THEN 1 ELSE 0 END), 0) AS c_new_reg_last_month, "
                + "COALESCE(SUM(CASE WHEN c.client_status = 'ACTIVE' AND COALESCE(rec.met_dyn, 0) = 0 THEN 1 ELSE 0 END), 0) AS rec_not_met_dyn, "
                + "COALESCE(SUM(CASE WHEN c.client_status = 'ACTIVE' AND COALESCE(rec.met_lw, 0) = 1 THEN 1 ELSE 0 END), 0) AS rec_met_last_week, "
                + "COALESCE(SUM(CASE WHEN c.client_status = 'ACTIVE' AND COALESCE(rec.met_2m, 0) = 1 THEN 1 ELSE 0 END), 0) AS rec_met_last_2m, "
                + "0 AS l2m_total_meetings, 0 AS l2m_completed_conducted, "
                + "0 AS l2m_sched_resched, 0 AS l2m_not_cond_canc_noshow "
                + "FROM clients c "
                + "LEFT JOIN users sp ON sp.id = c.sales_person_id "
                + "LEFT JOIN ("
                + "  SELECT cm_r.client_id, "
                + "         MAX(CASE WHEN cm_r.meeting_date BETWEEN :cmNotMetFrom AND :cmToday THEN 1 ELSE 0 END) AS met_dyn, "
                + "         MAX(CASE WHEN cm_r.meeting_date BETWEEN :cmPrevWeekStart AND :cmPrevWeekEnd THEN 1 ELSE 0 END) AS met_lw, "
                + "         MAX(CASE WHEN cm_r.meeting_date BETWEEN :cmLast2MStart AND :cmToday THEN 1 ELSE 0 END) AS met_2m "
                + "  FROM client_meetings cm_r "
                + "  WHERE cm_r.is_deleted = 0 "
                + "    AND cm_r.meeting_status = 'COMPLETED' "
                + "    AND cm_r.meeting_conducted = 'CONDUCTED' "
                + "    AND cm_r.meeting_mode IN (:cmModes) "
                + "    AND cm_r.meeting_date BETWEEN :cmMinRecencyDate AND :cmToday "
                + "  GROUP BY cm_r.client_id"
                + ") rec ON rec.client_id = c.id "
                + "WHERE c.is_deleted = 0 AND c.sales_person_id IN (:clientScopedIds)"
                + clientKwSql
                + " GROUP BY c.sales_person_id";

        String verifiedBizAmtExpr = "CASE WHEN cmv.id IS NOT NULL "
                + "AND cmv.verification_status = 'VERIFIED' "
                + "AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES' "
                + "THEN COALESCE(cmv.investment_amount, item_totals.items_sum, 0) ELSE 0 END";

        String cmModeCond = hasMeetingModeFilter ? " AND cm.meeting_mode IN (:cmModes)" : "";
        String cmFilterCond = "(" + cmRangeCond + ")" + cmModeCond;
        String conductedEligibleCond = "cm.meeting_status = 'COMPLETED' AND cm.meeting_conducted = 'CONDUCTED' AND cm.meeting_mode IN (:cmModes)";
        String l2mCond = "cm.meeting_date BETWEEN :cmLast2MStart AND :cmToday" + cmModeCond;

        String clientMeetingBranch = "SELECT c.sales_person_id AS emp_id, "
                + "0 AS total_clients, 0 AS crm_assigned_clients, 0 AS converted_clients, "
                + "0 AS active_clients, 0 AS inactive_clients, 0 AS suspended_clients, "
                + "0 AS pending_client_followups, 0 AS overdue_client_followups, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " THEN 1 ELSE 0 END), 0) AS cm_total, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cm.meeting_status = 'SCHEDULED' THEN 1 ELSE 0 END), 0) AS cm_scheduled, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cm.meeting_status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS cm_completed, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cm.meeting_status = 'RESCHEDULED' THEN 1 ELSE 0 END), 0) AS cm_rescheduled, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cm.meeting_status = 'CANCELLED' THEN 1 ELSE 0 END), 0) AS cm_cancelled, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cm.meeting_status = 'NO_SHOW' THEN 1 ELSE 0 END), 0) AS cm_no_show, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cm.meeting_status = 'NOT_CONDUCTED' THEN 1 ELSE 0 END), 0) AS cm_not_conducted, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cm.meeting_status IN ('SCHEDULED', 'RESCHEDULED') THEN 1 ELSE 0 END), 0) AS cm_pending, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cmv.verification_status = 'PENDING' THEN 1 ELSE 0 END), 0) AS cmv_pending, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cmv.verification_status = 'VERIFIED' THEN 1 ELSE 0 END), 0) AS cmv_verified, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cmv.verification_status = 'REJECTED' THEN 1 ELSE 0 END), 0) AS cmv_rejected, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " AND cmv.verification_status = 'CLARIFICATION' THEN 1 ELSE 0 END), 0) AS cmv_clarification, "
                + "COALESCE(SUM(CASE WHEN " + conductedEligibleCond + " AND cm.meeting_date = :cmToday THEN 1 ELSE 0 END), 0) AS cm_today, "
                + "COALESCE(SUM(CASE WHEN " + conductedEligibleCond + " AND cm.meeting_date BETWEEN :cmWeekStart AND :cmWeekEnd THEN 1 ELSE 0 END), 0) AS cm_week, "
                + "COALESCE(SUM(CASE WHEN " + conductedEligibleCond + " AND cm.meeting_date BETWEEN :cmM3Start AND :cmM3End THEN 1 ELSE 0 END), 0) AS cm_this_month, "
                + "COALESCE(SUM(CASE WHEN " + conductedEligibleCond + " AND cm.meeting_date BETWEEN :cmM2Start AND :cmM2End THEN 1 ELSE 0 END), 0) AS cm_last_month, "
                + "COALESCE(SUM(CASE WHEN " + conductedEligibleCond + " AND cm.meeting_date BETWEEN :cmM0Start AND :cmM0End THEN 1 ELSE 0 END), 0) AS cm_m0, "
                + "COALESCE(SUM(CASE WHEN " + conductedEligibleCond + " AND cm.meeting_date BETWEEN :cmM1Start AND :cmM1End THEN 1 ELSE 0 END), 0) AS cm_m1, "
                + "COALESCE(SUM(CASE WHEN " + conductedEligibleCond + " AND cm.meeting_date BETWEEN :cmM2Start AND :cmM2End THEN 1 ELSE 0 END), 0) AS cm_m2, "
                + "COALESCE(SUM(CASE WHEN " + conductedEligibleCond + " AND cm.meeting_date BETWEEN :cmM3Start AND :cmM3End THEN 1 ELSE 0 END), 0) AS cm_m3, "
                + "COALESCE(SUM(CASE WHEN " + cmFilterCond + " THEN (" + verifiedBizAmtExpr + ") ELSE 0 END), 0) AS biz_total, "
                + "COALESCE(SUM(CASE WHEN cm.meeting_date = :cmToday" + cmModeCond + " THEN (" + verifiedBizAmtExpr + ") ELSE 0 END), 0) AS biz_today, "
                + "COALESCE(SUM(CASE WHEN cm.meeting_date BETWEEN :cmWeekStart AND :cmWeekEnd" + cmModeCond + " THEN (" + verifiedBizAmtExpr + ") ELSE 0 END), 0) AS biz_week, "
                + "COALESCE(SUM(CASE WHEN cm.meeting_date BETWEEN :cmM3Start AND :cmM3End" + cmModeCond + " THEN (" + verifiedBizAmtExpr + ") ELSE 0 END), 0) AS biz_this_month, "
                + "COALESCE(SUM(CASE WHEN cm.meeting_date BETWEEN :cmM2Start AND :cmM2End" + cmModeCond + " THEN (" + verifiedBizAmtExpr + ") ELSE 0 END), 0) AS biz_last_month, "
                + "COALESCE(SUM(CASE WHEN cm.meeting_date BETWEEN :cmM0Start AND :cmM0End" + cmModeCond + " THEN (" + verifiedBizAmtExpr + ") ELSE 0 END), 0) AS biz_m0, "
                + "COALESCE(SUM(CASE WHEN cm.meeting_date BETWEEN :cmM1Start AND :cmM1End" + cmModeCond + " THEN (" + verifiedBizAmtExpr + ") ELSE 0 END), 0) AS biz_m1, "
                + "COALESCE(SUM(CASE WHEN cm.meeting_date BETWEEN :cmM2Start AND :cmM2End" + cmModeCond + " THEN (" + verifiedBizAmtExpr + ") ELSE 0 END), 0) AS biz_m2, "
                + "COALESCE(SUM(CASE WHEN cm.meeting_date BETWEEN :cmM3Start AND :cmM3End" + cmModeCond + " THEN (" + verifiedBizAmtExpr + ") ELSE 0 END), 0) AS biz_m3, "
                + "0 AS l_total, 0 AS l_new, 0 AS l_calling, 0 AS l_followup, "
                + "0 AS l_mtg_sched, 0 AS l_mtg_comp, 0 AS l_active_work, 0 AS l_converted, "
                + "0 AS total_lead_conversions, 0 AS l_conv_this_month, 0 AS l_conv_last_month, 0 AS lead_mtg_updates, "
                + "0 AS c_new_reg_this_month, 0 AS c_new_reg_last_month, "
                + "0 AS rec_not_met_dyn, 0 AS rec_met_last_week, 0 AS rec_met_last_2m, "
                + "COALESCE(SUM(CASE WHEN " + l2mCond + " THEN 1 ELSE 0 END), 0) AS l2m_total_meetings, "
                + "COALESCE(SUM(CASE WHEN " + l2mCond + " AND cm.meeting_status = 'COMPLETED' AND cm.meeting_conducted = 'CONDUCTED' THEN 1 ELSE 0 END), 0) AS l2m_completed_conducted, "
                + "COALESCE(SUM(CASE WHEN " + l2mCond + " AND cm.meeting_status IN ('SCHEDULED', 'RESCHEDULED') THEN 1 ELSE 0 END), 0) AS l2m_sched_resched, "
                + "COALESCE(SUM(CASE WHEN " + l2mCond + " AND (cm.meeting_status IN ('NOT_CONDUCTED', 'CANCELLED', 'NO_SHOW') OR (cm.meeting_status = 'COMPLETED' AND COALESCE(cm.meeting_conducted, '') <> 'CONDUCTED')) THEN 1 ELSE 0 END), 0) AS l2m_not_cond_canc_noshow "
                + "FROM client_meetings cm "
                + "INNER JOIN clients c ON c.id = cm.client_id "
                + "LEFT JOIN users sp ON sp.id = c.sales_person_id "
                + "LEFT JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "  SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "  WHERE cmv2.client_meeting_id = cm.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + ") "
                + "LEFT JOIN ("
                + "  SELECT bi.client_meeting_verification_id AS verif_id, "
                + "         COALESCE(SUM(CASE WHEN bi.amount > 0 THEN bi.amount ELSE 0 END), 0) AS items_sum "
                + "  FROM client_meeting_verification_business_items bi "
                + "  GROUP BY bi.client_meeting_verification_id"
                + ") item_totals ON item_totals.verif_id = cmv.id "
                + "WHERE cm.is_deleted = 0 AND c.is_deleted = 0 AND c.sales_person_id IN (:clientScopedIds)"
                + meetingKwSql
                + " GROUP BY c.sales_person_id";

        String leadPipelineBranch = "SELECT l.assigned_sales_person_id AS emp_id, "
                + "0 AS total_clients, 0 AS crm_assigned_clients, 0 AS converted_clients, "
                + "0 AS active_clients, 0 AS inactive_clients, 0 AS suspended_clients, "
                + "0 AS pending_client_followups, 0 AS overdue_client_followups, "
                + "0 AS cm_total, 0 AS cm_scheduled, 0 AS cm_completed, 0 AS cm_rescheduled, "
                + "0 AS cm_cancelled, 0 AS cm_no_show, 0 AS cm_not_conducted, 0 AS cm_pending, "
                + "0 AS cmv_pending, 0 AS cmv_verified, 0 AS cmv_rejected, 0 AS cmv_clarification, "
                + "0 AS cm_today, 0 AS cm_week, 0 AS cm_this_month, 0 AS cm_last_month, "
                + "0 AS cm_m0, 0 AS cm_m1, 0 AS cm_m2, 0 AS cm_m3, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_total, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_today, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_week, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_this_month, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_last_month, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m0, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m1, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m2, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m3, "
                + "COUNT(DISTINCT l.id) AS l_total, "
                + "COALESCE(SUM(CASE WHEN l.lead_status = 'NEW' THEN 1 ELSE 0 END), 0) AS l_new, "
                + "COALESCE(SUM(CASE WHEN l.lead_status IN ('ASSIGNED', 'CONTACTED') THEN 1 ELSE 0 END), 0) AS l_calling, "
                + "COALESCE(SUM(CASE WHEN l.lead_status = 'FOLLOW_UP_PENDING' THEN 1 ELSE 0 END), 0) AS l_followup, "
                + "COALESCE(SUM(CASE WHEN l.lead_status = 'MEETING_SCHEDULED' THEN 1 ELSE 0 END), 0) AS l_mtg_sched, "
                + "COALESCE(SUM(CASE WHEN l.lead_status = 'MEETING_COMPLETED' THEN 1 ELSE 0 END), 0) AS l_mtg_comp, "
                + "COALESCE(SUM(CASE WHEN l.lead_status IN ('WORK_IN_PROGRESS', 'DOCUMENT_PENDING', 'ON_HOLD') THEN 1 ELSE 0 END), 0) AS l_active_work, "
                + "COALESCE(SUM(CASE WHEN l.lead_status = 'CONVERTED' THEN 1 ELSE 0 END), 0) AS l_converted, "
                + "0 AS total_lead_conversions, 0 AS l_conv_this_month, 0 AS l_conv_last_month, 0 AS lead_mtg_updates, "
                + "0 AS c_new_reg_this_month, 0 AS c_new_reg_last_month, "
                + "0 AS rec_not_met_dyn, 0 AS rec_met_last_week, 0 AS rec_met_last_2m, "
                + "0 AS l2m_total_meetings, 0 AS l2m_completed_conducted, "
                + "0 AS l2m_sched_resched, 0 AS l2m_not_cond_canc_noshow "
                + "FROM leads l "
                + "LEFT JOIN users sp ON sp.id = l.assigned_sales_person_id "
                + "WHERE l.is_deleted = 0 AND l.duplicate_lead_status <> 'DUPLICATE' "
                + "AND l.assigned_sales_person_id IN (:clientScopedIds)"
                + leadKwSql
                + " GROUP BY l.assigned_sales_person_id";

        String conversionBranch = "SELECT l.converted_sales_person_id AS emp_id, "
                + "0 AS total_clients, 0 AS crm_assigned_clients, 0 AS converted_clients, "
                + "0 AS active_clients, 0 AS inactive_clients, 0 AS suspended_clients, "
                + "0 AS pending_client_followups, 0 AS overdue_client_followups, "
                + "0 AS cm_total, 0 AS cm_scheduled, 0 AS cm_completed, 0 AS cm_rescheduled, "
                + "0 AS cm_cancelled, 0 AS cm_no_show, 0 AS cm_not_conducted, 0 AS cm_pending, "
                + "0 AS cmv_pending, 0 AS cmv_verified, 0 AS cmv_rejected, 0 AS cmv_clarification, "
                + "0 AS cm_today, 0 AS cm_week, 0 AS cm_this_month, 0 AS cm_last_month, "
                + "0 AS cm_m0, 0 AS cm_m1, 0 AS cm_m2, 0 AS cm_m3, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_total, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_today, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_week, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_this_month, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_last_month, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m0, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m1, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m2, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m3, "
                + "0 AS l_total, 0 AS l_new, 0 AS l_calling, 0 AS l_followup, "
                + "0 AS l_mtg_sched, 0 AS l_mtg_comp, 0 AS l_active_work, 0 AS l_converted, "
                + "COUNT(DISTINCT l.id) AS total_lead_conversions, "
                + "COALESCE(SUM(CASE WHEN l.converted_at >= :cmM3StartTs AND l.converted_at < :cmM3EndExclTs THEN 1 ELSE 0 END), 0) AS l_conv_this_month, "
                + "COALESCE(SUM(CASE WHEN l.converted_at >= :cmM2StartTs AND l.converted_at < :cmM2EndExclTs THEN 1 ELSE 0 END), 0) AS l_conv_last_month, "
                + "0 AS lead_mtg_updates, "
                + "0 AS c_new_reg_this_month, 0 AS c_new_reg_last_month, "
                + "0 AS rec_not_met_dyn, 0 AS rec_met_last_week, 0 AS rec_met_last_2m, "
                + "0 AS l2m_total_meetings, 0 AS l2m_completed_conducted, "
                + "0 AS l2m_sched_resched, 0 AS l2m_not_cond_canc_noshow "
                + "FROM leads l "
                + "LEFT JOIN users cu ON cu.id = l.converted_sales_person_id "
                + "WHERE l.is_deleted = 0 AND l.converted_at IS NOT NULL "
                + "AND l.converted_sales_person_id IN (:clientScopedIds)"
                + convKwSql
                + " GROUP BY l.converted_sales_person_id";

        String meetingUpdatesBranch = "SELECT m.assigned_employee_id AS emp_id, "
                + "0 AS total_clients, 0 AS crm_assigned_clients, 0 AS converted_clients, "
                + "0 AS active_clients, 0 AS inactive_clients, 0 AS suspended_clients, "
                + "0 AS pending_client_followups, 0 AS overdue_client_followups, "
                + "0 AS cm_total, 0 AS cm_scheduled, 0 AS cm_completed, 0 AS cm_rescheduled, "
                + "0 AS cm_cancelled, 0 AS cm_no_show, 0 AS cm_not_conducted, 0 AS cm_pending, "
                + "0 AS cmv_pending, 0 AS cmv_verified, 0 AS cmv_rejected, 0 AS cmv_clarification, "
                + "0 AS cm_today, 0 AS cm_week, 0 AS cm_this_month, 0 AS cm_last_month, "
                + "0 AS cm_m0, 0 AS cm_m1, 0 AS cm_m2, 0 AS cm_m3, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_total, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_today, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_week, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_this_month, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_last_month, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m0, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m1, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m2, "
                + "CAST(0.00 AS DECIMAL(15, 2)) AS biz_m3, "
                + "0 AS l_total, 0 AS l_new, 0 AS l_calling, 0 AS l_followup, "
                + "0 AS l_mtg_sched, 0 AS l_mtg_comp, 0 AS l_active_work, 0 AS l_converted, "
                + "0 AS total_lead_conversions, 0 AS l_conv_this_month, 0 AS l_conv_last_month, "
                + "COUNT(DISTINCT mu.id) AS lead_mtg_updates, "
                + "0 AS c_new_reg_this_month, 0 AS c_new_reg_last_month, "
                + "0 AS rec_not_met_dyn, 0 AS rec_met_last_week, 0 AS rec_met_last_2m, "
                + "0 AS l2m_total_meetings, 0 AS l2m_completed_conducted, "
                + "0 AS l2m_sched_resched, 0 AS l2m_not_cond_canc_noshow "
                + "FROM meeting_updates mu "
                + "INNER JOIN meetings m ON m.id = mu.meeting_id "
                + "LEFT JOIN leads l ON l.id = m.lead_id "
                + "LEFT JOIN users sp ON sp.id = m.assigned_employee_id "
                + "WHERE m.is_deleted = 0 AND m.status = 'ACTIVE' "
                + "AND m.assigned_employee_id IN (:clientScopedIds) AND (" + leadMtgRangeCond + ")"
                + updateKwSql
                + " GROUP BY m.assigned_employee_id";

        String sql = "SELECT t.emp_id, "
                + "COALESCE(SUM(t.total_clients), 0), "
                + "COALESCE(SUM(t.crm_assigned_clients), 0), "
                + "COALESCE(SUM(t.converted_clients), 0), "
                + "COALESCE(SUM(t.active_clients), 0), "
                + "COALESCE(SUM(t.inactive_clients), 0), "
                + "COALESCE(SUM(t.suspended_clients), 0), "
                + "COALESCE(SUM(t.pending_client_followups), 0), "
                + "COALESCE(SUM(t.overdue_client_followups), 0), "
                + "COALESCE(SUM(t.cm_total), 0), "
                + "COALESCE(SUM(t.cm_scheduled), 0), "
                + "COALESCE(SUM(t.cm_completed), 0), "
                + "COALESCE(SUM(t.cm_rescheduled), 0), "
                + "COALESCE(SUM(t.cm_cancelled), 0), "
                + "COALESCE(SUM(t.cm_no_show), 0), "
                + "COALESCE(SUM(t.cm_not_conducted), 0), "
                + "COALESCE(SUM(t.cm_pending), 0), "
                + "COALESCE(SUM(t.cmv_pending), 0), "
                + "COALESCE(SUM(t.cmv_verified), 0), "
                + "COALESCE(SUM(t.cmv_rejected), 0), "
                + "COALESCE(SUM(t.cmv_clarification), 0), "
                + "COALESCE(SUM(t.cm_today), 0), "
                + "COALESCE(SUM(t.cm_week), 0), "
                + "COALESCE(SUM(t.cm_this_month), 0), "
                + "COALESCE(SUM(t.cm_last_month), 0), "
                + "COALESCE(SUM(t.cm_m0), 0), "
                + "COALESCE(SUM(t.cm_m1), 0), "
                + "COALESCE(SUM(t.cm_m2), 0), "
                + "COALESCE(SUM(t.cm_m3), 0), "
                + "COALESCE(SUM(t.biz_total), 0), "
                + "COALESCE(SUM(t.biz_today), 0), "
                + "COALESCE(SUM(t.biz_week), 0), "
                + "COALESCE(SUM(t.biz_this_month), 0), "
                + "COALESCE(SUM(t.biz_last_month), 0), "
                + "COALESCE(SUM(t.biz_m0), 0), "
                + "COALESCE(SUM(t.biz_m1), 0), "
                + "COALESCE(SUM(t.biz_m2), 0), "
                + "COALESCE(SUM(t.biz_m3), 0), "
                + "COALESCE(SUM(t.l_total), 0), "
                + "COALESCE(SUM(t.l_new), 0), "
                + "COALESCE(SUM(t.l_calling), 0), "
                + "COALESCE(SUM(t.l_followup), 0), "
                + "COALESCE(SUM(t.l_mtg_sched), 0), "
                + "COALESCE(SUM(t.l_mtg_comp), 0), "
                + "COALESCE(SUM(t.l_active_work), 0), "
                + "COALESCE(SUM(t.l_converted), 0), "
                + "COALESCE(SUM(t.total_lead_conversions), 0), "
                + "COALESCE(SUM(t.l_conv_this_month), 0), "
                + "COALESCE(SUM(t.l_conv_last_month), 0), "
                + "COALESCE(SUM(t.lead_mtg_updates), 0), "
                + "COALESCE(SUM(t.c_new_reg_this_month), 0), "
                + "COALESCE(SUM(t.c_new_reg_last_month), 0), "
                + "COALESCE(SUM(t.rec_not_met_dyn), 0), "
                + "COALESCE(SUM(t.rec_met_last_week), 0), "
                + "COALESCE(SUM(t.rec_met_last_2m), 0), "
                + "COALESCE(SUM(t.l2m_total_meetings), 0), "
                + "COALESCE(SUM(t.l2m_completed_conducted), 0), "
                + "COALESCE(SUM(t.l2m_sched_resched), 0), "
                + "COALESCE(SUM(t.l2m_not_cond_canc_noshow), 0) "
                + "FROM (" + portfolioBranch + " UNION ALL " + clientMeetingBranch
                + " UNION ALL " + leadPipelineBranch + " UNION ALL " + conversionBranch
                + " UNION ALL " + meetingUpdatesBranch
                + ") t GROUP BY t.emp_id";

        Query query = entityManager.createNativeQuery(sql);
        bindParameters(query, params);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<EmployeeClientMetricsProjection> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new EmployeeClientMetricsProjection(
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
                    toLong(row[23]),
                    toLong(row[24]),
                    toLong(row[25]),
                    toLong(row[26]),
                    toLong(row[27]),
                    toLong(row[28]),
                    toBigDecimal(row[29]),
                    toBigDecimal(row[30]),
                    toBigDecimal(row[31]),
                    toBigDecimal(row[32]),
                    toBigDecimal(row[33]),
                    toBigDecimal(row[34]),
                    toBigDecimal(row[35]),
                    toBigDecimal(row[36]),
                    toBigDecimal(row[37]),
                    toLong(row[38]),
                    toLong(row[39]),
                    toLong(row[40]),
                    toLong(row[41]),
                    toLong(row[42]),
                    toLong(row[43]),
                    toLong(row[44]),
                    toLong(row[45]),
                    toLong(row[46]),
                    toLong(row[47]),
                    toLong(row[48]),
                    toLong(row[49]),
                    toLong(row[50]),
                    toLong(row[51]),
                    toLong(row[52]),
                    toLong(row[53]),
                    toLong(row[54]),
                    toLong(row[55]),
                    toLong(row[56]),
                    toLong(row[57]),
                    toLong(row[58])
            ));
        }
        return result;
    }

    @Override
    public ClientBusinessDetailsResult findClientBusinessDetailsByEmployee(
            Set<Long> scopedEmployeeIds,
            LocalDate fromDate,
            LocalDate toDate,
            boolean hasMeetingModeFilter,
            List<String> eligibleModeNames,
            String keyword,
            int limit) {
        int effectiveLimit = Math.max(1, Math.min(limit, MeetingSearchCriteriaHelper.MAX_PAGE_SIZE));
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return new ClientBusinessDetailsResult(List.of(), 0L, effectiveLimit, false);
        }

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("clientScopedIds", scopedEmployeeIds);
        String rangeCond = buildDateRangeCondition("cm.meeting_date", "cbdFromDate", "cbdToDate", fromDate, toDate, params);

        StringBuilder whereExtra = new StringBuilder();
        if (!"1 = 1".equals(rangeCond)) {
            whereExtra.append(" AND ").append(rangeCond);
        }
        if (hasMeetingModeFilter) {
            params.put("cbdModes", effectiveModes(eligibleModeNames));
            whereExtra.append(" AND cm.meeting_mode IN (:cbdModes)");
        }

        String kw = escapeLikeBangLower(keyword);
        if (kw != null) {
            params.put("cbdKw", kw);
            whereExtra.append(" AND (LOWER(cm.meeting_code) LIKE :cbdKw ESCAPE '!' ")
                    .append("OR LOWER(c.client_code) LIKE :cbdKw ESCAPE '!' ")
                    .append("OR LOWER(c.client_name) LIKE :cbdKw ESCAPE '!' ")
                    .append("OR LOWER(c.mobile_number) LIKE :cbdKw ESCAPE '!' ")
                    .append("OR LOWER(COALESCE(c.email, '')) LIKE :cbdKw ESCAPE '!' ")
                    .append("OR LOWER(COALESCE(sp.employee_code, '')) LIKE :cbdKw ESCAPE '!' ")
                    .append("OR LOWER(COALESCE(sp.first_name, '')) LIKE :cbdKw ESCAPE '!' ")
                    .append("OR LOWER(COALESCE(sp.last_name, '')) LIKE :cbdKw ESCAPE '!' ")
                    .append("OR LOWER(TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))) LIKE :cbdKw ESCAPE '!')");
        }

        String innerSql = "SELECT c.id AS client_id, c.client_code, c.client_name, "
                + "CASE WHEN c.lead_id IS NULL THEN 'CRM_ASSIGNED' ELSE 'LEAD_CONVERTED' END AS client_origin, "
                + "c.client_status, sp.id AS sp_id, sp.employee_code, "
                + "TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, ''))) AS sp_name, "
                + "r.code AS role_code, "
                + "COUNT(DISTINCT cm.id) AS verified_mtgs, "
                + "COALESCE(SUM(COALESCE(cmv.investment_amount, item_totals.items_sum, 0)), 0) AS total_biz, "
                + "MAX(cm.meeting_date) AS last_biz_date "
                + "FROM client_meetings cm "
                + "INNER JOIN clients c ON c.id = cm.client_id "
                + "LEFT JOIN users sp ON sp.id = c.sales_person_id "
                + "LEFT JOIN roles r ON r.id = sp.role_id "
                + "INNER JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "  SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "  WHERE cmv2.client_meeting_id = cm.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + ") "
                + "LEFT JOIN ("
                + "  SELECT bi.client_meeting_verification_id AS verif_id, "
                + "         COALESCE(SUM(CASE WHEN bi.amount > 0 THEN bi.amount ELSE 0 END), 0) AS items_sum "
                + "  FROM client_meeting_verification_business_items bi "
                + "  GROUP BY bi.client_meeting_verification_id"
                + ") item_totals ON item_totals.verif_id = cmv.id "
                + "WHERE cm.is_deleted = 0 AND c.is_deleted = 0 "
                + "AND c.sales_person_id IN (:clientScopedIds) "
                + "AND cmv.verification_status = 'VERIFIED' "
                + "AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES' "
                + whereExtra
                + " GROUP BY c.id, c.client_code, c.client_name, c.lead_id, c.client_status, "
                + "sp.id, sp.employee_code, sp.first_name, sp.last_name, r.code "
                + "HAVING COALESCE(SUM(COALESCE(cmv.investment_amount, item_totals.items_sum, 0)), 0) > 0";

        String sql = "SELECT t.*, COUNT(*) OVER() AS total_matching_clients FROM (" + innerSql + ") t "
                + "ORDER BY t.total_biz DESC, t.client_id DESC";

        Query query = entityManager.createNativeQuery(sql);
        bindParameters(query, params);
        query.setMaxResults(effectiveLimit);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        long totalCount = rows.isEmpty() ? 0L : toLong(rows.get(0)[12]);
        List<ClientBusinessDetailItem> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            String roleCode = SalesHierarchyScopeResolver.normalizeRoleCode(asString(row[8]));
            result.add(ClientBusinessDetailItem.builder()
                    .clientId(toNullableLong(row[0]))
                    .clientCode(asString(row[1]))
                    .clientName(asString(row[2]))
                    .clientOrigin(asString(row[3]))
                    .clientStatus(parseEnum(ClientStatus.class, row[4]))
                    .assignedSalesPersonId(toNullableLong(row[5]))
                    .assignedSalesPersonCode(asString(row[6]))
                    .assignedSalesPersonName(normalizeBlankToNull(asString(row[7])))
                    .assignedSalesPersonRole(roleCode.isEmpty() ? null : roleCode)
                    .verifiedBusinessMeetingsCount(toLong(row[9]))
                    .totalBusinessGenerated(toBigDecimal(row[10]))
                    .lastBusinessDate(toLocalDate(row[11]))
                    .build());
        }
        return new ClientBusinessDetailsResult(result, totalCount, effectiveLimit, totalCount > effectiveLimit);
    }

    @Override
    public Page<RmTlClientDrilldownItemResponse> findRmTlDashboardClients(
            Set<Long> scopedEmployeeIds,
            RmTlClientDrilldownRequest request,
            LocalDate today,
            Pageable pageable) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, 0);
        }

        RmTlClientDrilldownRequest req = request != null ? request : new RmTlClientDrilldownRequest();
        Map<String, Object> params = new LinkedHashMap<>();
        StringBuilder whereClause = new StringBuilder();
        appendRmTlClientDirectoryBaseFilters(scopedEmployeeIds, req, params, whereClause, false);

        ContactRecencyFilter effectiveContactFilter = resolveEffectiveContactFilter(req);
        List<String> recencyModes = effectiveModes(SalesDashboardCriteria.resolveEligibleModeNames(req.getMeetingModes()));
        if (effectiveContactFilter != ContactRecencyFilter.ALL) {
            whereClause.append("AND c.client_status = 'ACTIVE' ");
            LocalDate recFrom;
            LocalDate recTo;
            boolean negate;
            switch (effectiveContactFilter) {
                case NOT_MET -> {
                    int weeks = SalesDashboardCriteria.resolveNotMetWeeks(req.getNotMetWeeks());
                    recFrom = SalesDashboardDateUtil.notMetFromDate(today, weeks);
                    recTo = today;
                    negate = true;
                }
                case MET_LAST_WEEK -> {
                    recFrom = SalesDashboardDateUtil.previousWeekMonday(today);
                    recTo = SalesDashboardDateUtil.previousWeekSunday(today);
                    negate = false;
                }
                case MET_LAST_2M -> {
                    recFrom = SalesDashboardDateUtil.last2MonthsStartDate(today);
                    recTo = today;
                    negate = false;
                }
                case NOT_MET_LAST_2M -> {
                    recFrom = SalesDashboardDateUtil.last2MonthsStartDate(today);
                    recTo = today;
                    negate = true;
                }
                default -> throw new IllegalStateException("Unexpected contact filter: " + effectiveContactFilter);
            }
            params.put("cmRecModes", recencyModes);
            params.put("cmRecFrom", Date.valueOf(recFrom));
            params.put("cmRecTo", Date.valueOf(recTo));
            whereClause.append(negate ? "AND NOT EXISTS (" : "AND EXISTS (")
                    .append("SELECT 1 FROM client_meetings cmrec ")
                    .append("WHERE cmrec.client_id = c.id ")
                    .append("AND cmrec.is_deleted = 0 ")
                    .append("AND cmrec.meeting_status = 'COMPLETED' ")
                    .append("AND cmrec.meeting_conducted = 'CONDUCTED' ")
                    .append("AND cmrec.meeting_mode IN (:cmRecModes) ")
                    .append("AND cmrec.meeting_date BETWEEN :cmRecFrom AND :cmRecTo) ");
        }

        String baseFrom = "FROM clients c "
                + "INNER JOIN users sp ON sp.id = c.sales_person_id "
                + "LEFT JOIN roles r ON r.id = sp.role_id ";

        String countSql = "SELECT COUNT(c.id) " + baseFrom + whereClause;
        Query countQuery = entityManager.createNativeQuery(countSql);
        bindParameters(countQuery, params);
        long total = toLong(countQuery.getSingleResult());
        if (total == 0L || pageable.getOffset() >= total) {
            return new PageImpl<>(List.of(), pageable, total);
        }

        params.put("cmLastModes", recencyModes);
        String orderByClause = buildRmTlClientOrderBy(pageable.getSort());
        String dataSql = "SELECT c.id, c.client_code, c.client_name, c.client_status, "
                + "CASE WHEN c.lead_id IS NULL THEN 'CRM_ASSIGNED' ELSE 'LEAD_CONVERTED' END AS client_origin, "
                + "sp.id AS owner_id, "
                + "TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, ''))) AS owner_name, "
                + "r.code AS role_code, "
                + "c.client_since, "
                + "c.assignment_date, "
                + "last_cm.last_conducted_date, "
                + "c.next_followup_date, "
                + "COALESCE(biz.total_verified_biz, 0) AS verified_biz "
                + baseFrom
                + "LEFT JOIN ("
                + "  SELECT cm_last.client_id, MAX(cm_last.meeting_date) AS last_conducted_date "
                + "  FROM client_meetings cm_last "
                + "  WHERE cm_last.is_deleted = 0 "
                + "    AND cm_last.meeting_status = 'COMPLETED' "
                + "    AND cm_last.meeting_conducted = 'CONDUCTED' "
                + "    AND cm_last.meeting_mode IN (:cmLastModes) "
                + "  GROUP BY cm_last.client_id"
                + ") last_cm ON last_cm.client_id = c.id "
                + "LEFT JOIN ("
                + "  SELECT cm_biz.client_id, "
                + "         COALESCE(SUM(CASE WHEN cmv.id IS NOT NULL "
                + "                            AND cmv.verification_status = 'VERIFIED' "
                + "                            AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES' "
                + "                           THEN COALESCE(cmv.investment_amount, item_totals.items_sum, 0) "
                + "                           ELSE 0 END), 0) AS total_verified_biz "
                + "  FROM client_meetings cm_biz "
                + "  INNER JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "    SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "    WHERE cmv2.client_meeting_id = cm_biz.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + "  ) "
                + "  LEFT JOIN ("
                + "    SELECT bi.client_meeting_verification_id AS verif_id, "
                + "           COALESCE(SUM(CASE WHEN bi.amount > 0 THEN bi.amount ELSE 0 END), 0) AS items_sum "
                + "    FROM client_meeting_verification_business_items bi "
                + "    GROUP BY bi.client_meeting_verification_id"
                + "  ) item_totals ON item_totals.verif_id = cmv.id "
                + "  WHERE cm_biz.is_deleted = 0 "
                + "  GROUP BY cm_biz.client_id"
                + ") biz ON biz.client_id = c.id "
                + whereClause + orderByClause;

        Query dataQuery = entityManager.createNativeQuery(dataSql);
        bindParameters(dataQuery, params);
        dataQuery.setFirstResult((int) pageable.getOffset());
        dataQuery.setMaxResults(pageable.getPageSize());

        @SuppressWarnings("unchecked")
        List<Object[]> rows = dataQuery.getResultList();
        List<RmTlClientDrilldownItemResponse> content = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            Long ownerId = toNullableLong(row[5]);
            String ownerName = normalizeBlankToNull(asString(row[6]));
            String roleCode = SalesHierarchyScopeResolver.normalizeRoleCode(asString(row[7]));

            Long currentRmId = null;
            String currentRmName = null;
            Long currentScId = null;
            String currentScName = null;
            if (BootstrapConstants.ROLE_RELATIONSHIP_MANAGER.equals(roleCode)) {
                currentRmId = ownerId;
                currentRmName = ownerName;
            } else if (BootstrapConstants.ROLE_SALES_COORDINATOR.equals(roleCode)) {
                currentScId = ownerId;
                currentScName = ownerName;
            }

            LocalDate lastConductedDate = toLocalDate(row[10]);
            content.add(RmTlClientDrilldownItemResponse.builder()
                    .clientId(toNullableLong(row[0]))
                    .clientCode(asString(row[1]))
                    .clientName(asString(row[2]))
                    .clientStatus(parseEnum(ClientStatus.class, row[3]))
                    .clientOrigin(asString(row[4]))
                    .currentRmId(currentRmId)
                    .currentRmName(currentRmName)
                    .currentScId(currentScId)
                    .currentScName(currentScName)
                    .clientSince(toLocalDate(row[8]))
                    .assignmentDate(toLocalDate(row[9]))
                    .lastConductedMeetingDate(lastConductedDate)
                    .nextFollowupDate(toLocalDate(row[11]))
                    .neverMet(lastConductedDate == null)
                    .verifiedBusinessAmount(toBigDecimal(row[12]))
                    .build());
        }
        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public long countRmTlEligibleContactClients(
            Set<Long> scopedEmployeeIds,
            RmTlClientDrilldownRequest request) {
        if (scopedEmployeeIds == null || scopedEmployeeIds.isEmpty()) {
            return 0L;
        }
        RmTlClientDrilldownRequest req = request != null ? request : new RmTlClientDrilldownRequest();
        if (req.getClientStatus() != null && req.getClientStatus() != ClientStatus.ACTIVE) {
            return 0L;
        }
        Map<String, Object> params = new LinkedHashMap<>();
        StringBuilder whereClause = new StringBuilder();
        appendRmTlClientDirectoryBaseFilters(scopedEmployeeIds, req, params, whereClause, true);

        String sql = "SELECT COUNT(c.id) "
                + "FROM clients c "
                + "INNER JOIN users sp ON sp.id = c.sales_person_id "
                + whereClause;
        Query query = entityManager.createNativeQuery(sql);
        bindParameters(query, params);
        return toLong(query.getSingleResult());
    }

    private void appendRmTlClientDirectoryBaseFilters(
            Set<Long> scopedEmployeeIds,
            RmTlClientDrilldownRequest req,
            Map<String, Object> params,
            StringBuilder whereClause,
            boolean forceActiveStatus) {
        params.put("clientScopedIds", scopedEmployeeIds);
        whereClause.append("WHERE c.is_deleted = 0 ")
                .append("AND c.sales_person_id IN (:clientScopedIds) ");

        if (forceActiveStatus) {
            whereClause.append("AND c.client_status = 'ACTIVE' ");
        } else if (req.getClientStatus() != null) {
            params.put("clientStatus", req.getClientStatus().name());
            whereClause.append("AND c.client_status = :clientStatus ");
        }

        if (req.getClientOrigin() == ClientOriginFilter.CRM_ASSIGNED) {
            whereClause.append("AND c.lead_id IS NULL ");
        } else if (req.getClientOrigin() == ClientOriginFilter.LEAD_CONVERTED) {
            whereClause.append("AND c.lead_id IS NOT NULL ");
        }

        String regDateExpr = "COALESCE(c.client_since, c.assignment_date, DATE(c.created_at))";
        if (req.getRegisteredFromDate() != null) {
            params.put("regFromDate", Date.valueOf(req.getRegisteredFromDate()));
            whereClause.append("AND ").append(regDateExpr).append(" >= :regFromDate ");
        }
        if (req.getRegisteredToDate() != null) {
            params.put("regToDate", Date.valueOf(req.getRegisteredToDate()));
            whereClause.append("AND ").append(regDateExpr).append(" <= :regToDate ");
        }

        if (StringUtils.hasText(req.getSearch())) {
            String trimmedSearch = req.getSearch().trim();
            String kw = escapeLikeBangLower(trimmedSearch);
            params.put("clientKw", kw);
            if (trimmedSearch.matches("\\d{1,18}")) {
                params.put("exactClientId", Long.parseLong(trimmedSearch));
                whereClause.append("AND (c.id = :exactClientId ")
                        .append("OR LOWER(c.client_code) LIKE :clientKw ESCAPE '!' ")
                        .append("OR LOWER(c.client_name) LIKE :clientKw ESCAPE '!') ");
            } else {
                whereClause.append("AND (LOWER(c.client_code) LIKE :clientKw ESCAPE '!' ")
                        .append("OR LOWER(c.client_name) LIKE :clientKw ESCAPE '!') ");
            }
        }
    }

    private static ContactRecencyFilter resolveEffectiveContactFilter(RmTlClientDrilldownRequest req) {
        if (req.getContactFilter() != null) {
            return req.getContactFilter();
        }
        return req.getNotMetWeeks() != null ? ContactRecencyFilter.NOT_MET : ContactRecencyFilter.ALL;
    }

    private String buildRmTlClientOrderBy(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return "ORDER BY c.id DESC";
        }
        String normalizedRoleExpr = "UPPER(REPLACE(COALESCE(r.code, ''), 'ROLE_', ''))";
        String ownerFullNameExpr = "TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, '')))";
        String currentRmNameExpr = "CASE WHEN " + normalizedRoleExpr + " = '"
                + BootstrapConstants.ROLE_RELATIONSHIP_MANAGER
                + "' THEN " + ownerFullNameExpr + " ELSE NULL END";
        String currentScNameExpr = "CASE WHEN " + normalizedRoleExpr + " = '"
                + BootstrapConstants.ROLE_SALES_COORDINATOR
                + "' THEN " + ownerFullNameExpr + " ELSE NULL END";

        List<String> clauses = new ArrayList<>();
        boolean hasId = false;
        for (Sort.Order order : sort) {
            String dir = order.isAscending() ? "ASC" : "DESC";
            String prop = order.getProperty();
            if ("id".equals(prop) || "clientId".equals(prop)) {
                clauses.add("c.id " + dir);
                hasId = true;
            } else if ("clientSince".equals(prop)) {
                clauses.add("(c.client_since IS NULL) ASC, c.client_since " + dir);
            } else if ("assignmentDate".equals(prop)) {
                clauses.add("(c.assignment_date IS NULL) ASC, c.assignment_date " + dir);
            } else if ("lastConductedMeetingDate".equals(prop)) {
                clauses.add("(last_cm.last_conducted_date IS NULL) ASC, last_cm.last_conducted_date " + dir);
            } else if ("nextFollowupDate".equals(prop)) {
                clauses.add("(c.next_followup_date IS NULL) ASC, c.next_followup_date " + dir);
            } else if ("verifiedBusinessAmount".equals(prop)) {
                clauses.add("COALESCE(biz.total_verified_biz, 0) " + dir);
            } else if ("currentRmName".equals(prop)) {
                clauses.add("((" + currentRmNameExpr + ") IS NULL) ASC, (" + currentRmNameExpr + ") " + dir);
            } else if ("currentScName".equals(prop)) {
                clauses.add("((" + currentScNameExpr + ") IS NULL) ASC, (" + currentScNameExpr + ") " + dir);
            } else if ("ownerName".equals(prop)) {
                clauses.add("(" + ownerFullNameExpr + ") " + dir);
            } else {
                String expr = switch (prop) {
                    case "clientCode" -> "c.client_code " + dir;
                    case "clientName" -> "c.client_name " + dir;
                    case "clientStatus" -> "c.client_status " + dir;
                    default -> throw new BadRequestException("Unsupported client sort property: " + prop);
                };
                clauses.add(expr);
            }
        }
        if (!hasId) {
            clauses.add("c.id DESC");
        }
        return "ORDER BY " + String.join(", ", clauses);
    }

    @Override
    public Optional<Client360CoreRow> findClient360Core(Long clientId) {
        if (clientId == null) {
            return Optional.empty();
        }
        String sql = "SELECT "
                + "c.id, c.lead_id, c.client_code, c.client_name, c.client_status, "
                + "c.mobile_number, c.alternate_mobile_number, c.email, c.speciality, c.location, "
                + "c.clinic_address, c.pan_number, c.city, c.state, c.pin_code, "
                + "c.client_since, c.client_source, c.source_description, c.created_by_role, "
                + "c.application_mode, c.application_received_date, "
                + "c.investment_type, c.amc, c.scheme, "
                + "c.first_investment_amount, c.expected_max_sip, "
                + "c.investwell_id, c.client_report_date, "
                + "c.payment_status, c.payment_amount, c.payment_date, c.payment_reference, "
                + "c.next_followup_date, c.best_time_to_meet, c.remarks, c.is_deleted, "
                + "c.sales_person_id, sp.employee_code AS sp_code, "
                + "TRIM(CONCAT(COALESCE(sp.first_name, ''), ' ', COALESCE(sp.last_name, ''))) AS sp_name, "
                + "r.code AS sp_role, "
                + "c.assignment_date, c.assigned_at, "
                + "c.created_at, c.created_by, c.updated_at, c.updated_by "
                + "FROM clients c "
                + "LEFT JOIN users sp ON sp.id = c.sales_person_id "
                + "LEFT JOIN roles r ON r.id = sp.role_id "
                + "WHERE c.id = :clientId";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("clientId", clientId);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Object[] row = rows.get(0);
        return Optional.of(new Client360CoreRow(
                toNullableLong(row[0]),
                toNullableLong(row[1]),
                asString(row[2]),
                asString(row[3]),
                parseEnum(ClientStatus.class, row[4]),
                asString(row[5]),
                asString(row[6]),
                asString(row[7]),
                asString(row[8]),
                asString(row[9]),
                asString(row[10]),
                asString(row[11]),
                asString(row[12]),
                asString(row[13]),
                asString(row[14]),
                toLocalDate(row[15]),
                asString(row[16]),
                asString(row[17]),
                asString(row[18]),
                asString(row[19]),
                toLocalDate(row[20]),
                asString(row[21]),
                asString(row[22]),
                asString(row[23]),
                toNullableBigDecimal(row[24]),
                toNullableBigDecimal(row[25]),
                asString(row[26]),
                toLocalDate(row[27]),
                parseEnum(ClientPaymentStatus.class, row[28]),
                toNullableBigDecimal(row[29]),
                toLocalDate(row[30]),
                asString(row[31]),
                toLocalDate(row[32]),
                asString(row[33]),
                asString(row[34]),
                toBoolean(row[35]),
                toNullableLong(row[36]),
                asString(row[37]),
                normalizeBlankToNull(asString(row[38])),
                SalesHierarchyScopeResolver.normalizeRoleCode(asString(row[39])),
                toLocalDate(row[40]),
                toLocalDateTime(row[41]),
                toLocalDateTime(row[42]),
                asString(row[43]),
                toLocalDateTime(row[44]),
                asString(row[45])
        ));
    }

    @Override
    public List<Client360MeetingRow> findClient360Meetings(Long clientId) {
        String sql = "SELECT "
                + "cm.id, cm.meeting_code, cm.meeting_sequence, "
                + "cm.meeting_date, cm.meeting_time, "
                + "cm.meeting_mode, cm.meeting_location, "
                + "cm.meeting_status, cm.meeting_conducted, cm.client_meeting_status, "
                + "cm.alone_with, cm.person_name, cm.position, "
                + "cm.business_generated, cm.business_types, cm.remarks, "
                + "cm.other_info_notes, cm.client_requirements, cm.preferred_investment_service, "
                + "cm.next_plan_date, cm.next_plan_time, cm.verified_by_pc, "
                + "emp.id AS emp_id, emp.employee_code AS emp_code, "
                + "TRIM(CONCAT(COALESCE(emp.first_name, ''), ' ', COALESCE(emp.last_name, ''))) AS emp_name, "
                + "er.code AS emp_role, "
                + "cm.created_at, cm.created_by, cm.updated_at, cm.updated_by "
                + "FROM client_meetings cm "
                + "LEFT JOIN users emp ON emp.id = cm.assigned_employee_id "
                + "LEFT JOIN roles er ON er.id = emp.role_id "
                + "WHERE cm.client_id = :clientId "
                + "  AND cm.is_deleted = 0 "
                + "ORDER BY cm.meeting_sequence DESC, cm.id DESC";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("clientId", clientId);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<Client360MeetingRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new Client360MeetingRow(
                    toNullableLong(row[0]),
                    asString(row[1]),
                    toNullableInteger(row[2]),
                    toLocalDate(row[3]),
                    toLocalTime(row[4]),
                    parseEnum(MeetingMode.class, row[5]),
                    asString(row[6]),
                    parseEnum(MeetingStatus.class, row[7]),
                    parseEnum(MeetingConductStatus.class, row[8]),
                    asString(row[9]),
                    asString(row[10]),
                    asString(row[11]),
                    asString(row[12]),
                    asString(row[13]),
                    asString(row[14]),
                    asString(row[15]),
                    asString(row[16]),
                    asString(row[17]),
                    asString(row[18]),
                    toLocalDate(row[19]),
                    toLocalTime(row[20]),
                    toBoolean(row[21]),
                    toNullableLong(row[22]),
                    asString(row[23]),
                    normalizeBlankToNull(asString(row[24])),
                    SalesHierarchyScopeResolver.normalizeRoleCode(asString(row[25])),
                    toLocalDateTime(row[26]),
                    asString(row[27]),
                    toLocalDateTime(row[28]),
                    asString(row[29])
            ));
        }
        return result;
    }

    @Override
    public List<Client360VerificationRow> findClient360Verifications(Long clientId) {
        String sql = "SELECT "
                + "cmv.id, cmv.client_meeting_id, cm.meeting_code, "
                + "cmv.attempt_number, cmv.is_current, cmv.verification_status, "
                + "cmv.verified_by, cmv.verified_at, cmv.rejection_reason, "
                + "cmv.new_meeting_date, cmv.meeting_time, "
                + "cmv.blueant_app_used, cmv.alone_with, cmv.person_name, cmv.position, "
                + "cmv.business_generated, cmv.investment_type, cmv.business_types, "
                + "cmv.investment_amount, cmv.remarks, cm.remarks AS meeting_remarks, "
                + "cmv.next_followup_date, cm.next_plan_date, cm.next_plan_time, "
                + "cmv.created_at, cmv.created_by, "
                + "cm.meeting_sequence, cm.meeting_mode, cm.meeting_date, "
                + "cm.meeting_time AS meeting_time_of_day, cm.meeting_location, "
                + "cm.meeting_conducted, cm.client_meeting_status, "
                + "emp.id AS emp_id, emp.employee_code AS emp_code, "
                + "TRIM(CONCAT(COALESCE(emp.first_name, ''), ' ', COALESCE(emp.last_name, ''))) AS emp_name, "
                + "er.code AS emp_role "
                + "FROM client_meeting_verifications cmv "
                + "INNER JOIN client_meetings cm ON cm.id = cmv.client_meeting_id "
                + "LEFT JOIN users emp ON emp.id = cm.assigned_employee_id "
                + "LEFT JOIN roles er ON er.id = emp.role_id "
                + "WHERE cm.client_id = :clientId "
                + "  AND cm.is_deleted = 0 "
                + "  AND cmv.is_deleted = 0 "
                + "ORDER BY cm.meeting_sequence DESC, cm.id DESC, cmv.attempt_number DESC, cmv.id DESC";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("clientId", clientId);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<Client360VerificationRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new Client360VerificationRow(
                    toNullableLong(row[0]),
                    toNullableLong(row[1]),
                    asString(row[2]),
                    toNullableInteger(row[3]),
                    toBoolean(row[4]),
                    parseEnum(VerificationStatus.class, row[5]),
                    asString(row[6]),
                    toLocalDateTime(row[7]),
                    asString(row[8]),
                    toLocalDate(row[9]),
                    toLocalTime(row[10]),
                    asString(row[11]),
                    asString(row[12]),
                    asString(row[13]),
                    asString(row[14]),
                    asString(row[15]),
                    asString(row[16]),
                    asString(row[17]),
                    toNullableBigDecimal(row[18]),
                    asString(row[19]),
                    asString(row[20]),
                    toLocalDate(row[21]),
                    toLocalDate(row[22]),
                    toLocalTime(row[23]),
                    toLocalDateTime(row[24]),
                    asString(row[25]),
                    toNullableInteger(row[26]),
                    parseEnum(MeetingMode.class, row[27]),
                    toLocalDate(row[28]),
                    toLocalTime(row[29]),
                    asString(row[30]),
                    parseEnum(MeetingConductStatus.class, row[31]),
                    asString(row[32]),
                    toNullableLong(row[33]),
                    asString(row[34]),
                    normalizeBlankToNull(asString(row[35])),
                    SalesHierarchyScopeResolver.normalizeRoleCode(asString(row[36]))
            ));
        }
        return result;
    }

    @Override
    public List<Client360BusinessItemRow> findClient360BusinessItems(Collection<Long> verificationIds) {
        if (verificationIds == null || verificationIds.isEmpty()) {
            return List.of();
        }
        String sql = "SELECT bi.client_meeting_verification_id, bi.business_type, bi.amount "
                + "FROM client_meeting_verification_business_items bi "
                + "WHERE bi.client_meeting_verification_id IN (:verificationIds) "
                + "ORDER BY bi.id ASC";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("verificationIds", verificationIds);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<Client360BusinessItemRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new Client360BusinessItemRow(
                    toNullableLong(row[0]),
                    asString(row[1]),
                    toNullableBigDecimal(row[2])
            ));
        }
        return result;
    }

    private String buildDateRangeCondition(
            String columnExpr,
            String fromParam,
            String toParam,
            LocalDate fromDate,
            LocalDate toDate,
            Map<String, Object> params) {
        List<String> parts = new ArrayList<>(2);
        if (fromDate != null) {
            params.put(fromParam, Date.valueOf(fromDate));
            parts.add(columnExpr + " >= :" + fromParam);
        }
        if (toDate != null) {
            params.put(toParam, Date.valueOf(toDate));
            parts.add(columnExpr + " <= :" + toParam);
        }
        return parts.isEmpty() ? "1 = 1" : String.join(" AND ", parts);
    }

    private BigDecimal toBigDecimal(Object val) {
        if (val == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (val instanceof BigDecimal bd) {
            return bd.setScale(2, RoundingMode.HALF_UP);
        }
        return new BigDecimal(val.toString()).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal toNullableBigDecimal(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof BigDecimal bd) {
            return bd.setScale(2, RoundingMode.HALF_UP);
        }
        return new BigDecimal(val.toString()).setScale(2, RoundingMode.HALF_UP);
    }

    private boolean toBoolean(Object val) {
        if (val == null) {
            return false;
        }
        if (val instanceof Boolean b) {
            return b;
        }
        if (val instanceof Number n) {
            return n.longValue() != 0L;
        }
        if (val instanceof byte[] bytes) {
            return bytes.length > 0 && bytes[0] != 0;
        }
        String s = val.toString().trim();
        return "true".equalsIgnoreCase(s) || "1".equals(s);
    }
}
