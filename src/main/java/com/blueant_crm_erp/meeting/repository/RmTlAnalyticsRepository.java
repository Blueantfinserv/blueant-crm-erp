package com.blueant_crm_erp.meeting.repository;

import com.blueant_crm_erp.meeting.enums.AnalyticsGranularity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dedicated read-only native SQL repository for RM_TL Calendar-Year Analytics.
 * Executes bounded aggregate queries without N+1 patterns.
 */
@Repository
public class RmTlAnalyticsRepository {

    @PersistenceContext
    private EntityManager entityManager;

    private static final String UNSPLIT_LEGACY_CATEGORY = "__UNSPLIT_LEGACY__";

    private static String canonicalCategoryCaseSql(String expr) {
        return "CASE UPPER(TRIM(" + expr + ")) "
                + "WHEN 'SIP_STP_START' THEN 'SIP_START' "
                + "WHEN 'SIP STP START' THEN 'SIP_START' "
                + "WHEN 'SIP' THEN 'SIP_START' "
                + "WHEN 'NEW SIP' THEN 'SIP_START' "
                + "WHEN 'SIP_STP_STOP' THEN 'SIP_STOP' "
                + "WHEN 'SIP STP STOP' THEN 'SIP_STOP' "
                + "WHEN 'LUMPSUM_SWITCH_CHANGE' THEN 'LUMPSUM' "
                + "WHEN 'LUMPSUM SWITCH / CHANGE' THEN 'LUMPSUM' "
                + "WHEN 'LUMPSUM SWITCH/CHANGE' THEN 'LUMPSUM' "
                + "WHEN 'LUMPSUM SWITCH CHANGE' THEN 'LUMPSUM' "
                + "WHEN 'LUMP_SUM' THEN 'LUMPSUM' "
                + "WHEN 'LUMPSUM' THEN 'LUMPSUM' "
                + "WHEN 'LUMP SUM' THEN 'LUMPSUM' "
                + "WHEN 'CHANGE_OF_BROKER' THEN 'CHANGE_OF_BROKER' "
                + "WHEN 'CHANGE OF BROKER' THEN 'CHANGE_OF_BROKER' "
                + "WHEN 'BROKER_CHANGE' THEN 'CHANGE_OF_BROKER' "
                + "WHEN 'BROKER CHANGE' THEN 'CHANGE_OF_BROKER' "
                + "WHEN 'NEW BROKER CHANGE' THEN 'CHANGE_OF_BROKER' "
                + "WHEN 'REDEEM' THEN 'REDEEM' "
                + "ELSE 'OTHER' END";
    }

    private static final String CANONICAL_BUSINESS_ITEM_CATEGORY_SQL =
            canonicalCategoryCaseSql("bi.business_type");

    private static final String CANONICAL_LEGACY_VERIF_CATEGORY_SQL =
            canonicalCategoryCaseSql("COALESCE(NULLIF(TRIM(cmv.business_types), ''), NULLIF(TRIM(cmv.investment_type), ''))");

    public AssignmentHistoryBaselineStats findAssignmentHistoryBaselineStats(LocalDate asOfDate) {
        String sql = "SELECT "
                + "(SELECT MIN(h.assignment_date) FROM client_assignment_histories h), "
                + "COUNT(c.id), "
                + "COALESCE(SUM(CASE WHEN EXISTS ("
                + "  SELECT 1 FROM client_assignment_histories h "
                + "  WHERE h.client_id = c.id AND h.assignment_date <= :asOfDate"
                + ") THEN 1 ELSE 0 END), 0), "
                + "COALESCE(SUM(CASE WHEN NOT EXISTS ("
                + "  SELECT 1 FROM client_assignment_histories h "
                + "  WHERE h.client_id = c.id AND h.assignment_date <= :asOfDate"
                + ") THEN 1 ELSE 0 END), 0) "
                + "FROM clients c "
                + "WHERE c.is_deleted = 0 AND c.client_status = 'ACTIVE' "
                + "AND COALESCE(c.client_since, DATE(c.created_at)) <= :asOfDate";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("asOfDate", Date.valueOf(asOfDate));
        Object[] row = (Object[]) query.getSingleResult();
        return new AssignmentHistoryBaselineStats(
                toLocalDate(row[0]),
                toLong(row[1]),
                toLong(row[2]),
                toLong(row[3])
        );
    }

    /**
     * Reconstructs month-end client contact coverage across all non-future months in one CTE query.
     * Marks any month with missing baseline assignment history rows explicitly via missingBaselineCount.
     */
    public List<MonthlyContactCoverageRow> aggregateMonthlyContactCoverage(
            Set<Long> scopedRmScIds,
            List<MonthWindow> activeWindows,
            List<String> eligibleModes) {
        if (scopedRmScIds == null || scopedRmScIds.isEmpty() || activeWindows == null || activeWindows.isEmpty()) {
            return List.of();
        }

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("scopedIds", scopedRmScIds);
        params.put("eligibleModes", eligibleModes);

        StringBuilder monthsCte = new StringBuilder("WITH months(month_key, month_start, month_end) AS (");
        for (int i = 0; i < activeWindows.size(); i++) {
            MonthWindow w = activeWindows.get(i);
            if (i > 0) {
                monthsCte.append(" UNION ALL ");
            }
            String pk = "mk" + i;
            String ps = "ms" + i;
            String pe = "me" + i;
            params.put(pk, w.monthKey());
            params.put(ps, Date.valueOf(w.startDate()));
            params.put(pe, Date.valueOf(w.endDate()));
            monthsCte.append("SELECT :").append(pk).append(", :").append(ps).append(", :").append(pe);
        }
        monthsCte.append(") ");

        // Single-pass CTE: evaluate ROW_NUMBER() month-end ownership ONCE per (month, client)
        // instead of repeating the window function 5x per month.
        String sql = monthsCte
                + ", missing_by_month AS ("
                + "  SELECT m.month_key, COUNT(c_miss.id) AS missing_baseline_cnt "
                + "  FROM months m "
                + "  LEFT JOIN clients c_miss "
                + "    ON c_miss.is_deleted = 0 AND c_miss.client_status = 'ACTIVE' "
                + "   AND COALESCE(c_miss.client_since, DATE(c_miss.created_at)) <= m.month_end "
                + "   AND NOT EXISTS (SELECT 1 FROM client_assignment_histories h_miss "
                + "                   WHERE h_miss.client_id = c_miss.id AND h_miss.assignment_date <= m.month_end) "
                + "  GROUP BY m.month_key"
                + "), ranked_owner AS ("
                + "  SELECT m.month_key, m.month_start, m.month_end, h.client_id, h.assigned_to_user_id, "
                + "         ROW_NUMBER() OVER (PARTITION BY m.month_key, h.client_id "
                + "                            ORDER BY h.assignment_date DESC, h.assigned_at DESC, h.id DESC) AS rn "
                + "  FROM months m "
                + "  INNER JOIN client_assignment_histories h ON h.assignment_date <= m.month_end "
                + "  INNER JOIN clients c_elig ON c_elig.id = h.client_id "
                + "  WHERE c_elig.is_deleted = 0 AND c_elig.client_status = 'ACTIVE' "
                + "    AND COALESCE(c_elig.client_since, DATE(c_elig.created_at)) <= m.month_end"
                + "), scoped_owner AS ("
                + "  SELECT month_key, month_start, month_end, client_id "
                + "  FROM ranked_owner "
                + "  WHERE rn = 1 AND assigned_to_user_id IN (:scopedIds)"
                + "), cov_agg AS ("
                + "  SELECT so.month_key, "
                + "         COUNT(DISTINCT so.client_id) AS eligible_clients, "
                + "         COUNT(DISTINCT CASE WHEN cm.id IS NOT NULL THEN so.client_id END) AS contacted_clients, "
                + "         COUNT(DISTINCT CASE WHEN cm.id IS NOT NULL "
                + "           THEN CONCAT('CLIENT:', COALESCE(NULLIF(TRIM(cm.meeting_code), ''), CONCAT('ID-', cm.id))) END) AS total_meetings, "
                + "         COUNT(DISTINCT CASE WHEN cm.id IS NOT NULL AND cm.meeting_mode = 'PHYSICAL' THEN so.client_id END) AS physical_unique_clients, "
                + "         COUNT(DISTINCT CASE WHEN cm.id IS NOT NULL AND cm.meeting_mode = 'PHONE' THEN so.client_id END) AS phone_unique_clients "
                + "  FROM scoped_owner so "
                + "  LEFT JOIN client_meetings cm "
                + "    ON cm.client_id = so.client_id "
                + "   AND cm.is_deleted = 0 "
                + "   AND cm.meeting_status = 'COMPLETED' "
                + "   AND cm.meeting_conducted = 'CONDUCTED' "
                + "   AND cm.meeting_mode IN (:eligibleModes) "
                + "   AND cm.meeting_date BETWEEN so.month_start AND so.month_end "
                + "  GROUP BY so.month_key"
                + ") "
                + "SELECT m.month_key, "
                + "       COALESCE(mbm.missing_baseline_cnt, 0) AS missing_baseline_cnt, "
                + "       COALESCE(ca.eligible_clients, 0) AS eligible_clients, "
                + "       COALESCE(ca.contacted_clients, 0) AS contacted_clients, "
                + "       COALESCE(ca.total_meetings, 0) AS total_meetings, "
                + "       COALESCE(ca.physical_unique_clients, 0) AS physical_unique_clients, "
                + "       COALESCE(ca.phone_unique_clients, 0) AS phone_unique_clients "
                + "FROM months m "
                + "LEFT JOIN missing_by_month mbm ON mbm.month_key = m.month_key "
                + "LEFT JOIN cov_agg ca ON ca.month_key = m.month_key "
                + "ORDER BY m.month_key ASC";

        Query query = entityManager.createNativeQuery(sql);
        bind(query, params);
        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<MonthlyContactCoverageRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new MonthlyContactCoverageRow(
                    row[0].toString(),
                    toLong(row[1]),
                    toLong(row[2]),
                    toLong(row[3]),
                    toLong(row[4]),
                    toLong(row[5]),
                    toLong(row[6])
            ));
        }
        return result;
    }

    /**
     * Single-query category-wise verified business aggregation over the calendar year,
     * plus WTD and YTD conditional rollups. Never double-counts investment_amount + business_items.
     * Preserves NULL amounts explicitly via missing_count.
     */
    public List<MonthlyBusinessCategoryRow> aggregateBusinessByMonthAndCategory(
            Set<Long> scopedRmScIds,
            LocalDate queryStart,
            LocalDate queryEnd,
            LocalDate wtdStart,
            LocalDate wtdEnd,
            LocalDate ytdStart,
            LocalDate ytdEnd,
            List<String> eligibleModes) {
        if (scopedRmScIds == null || scopedRmScIds.isEmpty() || queryStart == null || queryEnd == null || queryEnd.isBefore(queryStart)) {
            return List.of();
        }

        boolean hasWtd = wtdStart != null && wtdEnd != null && !wtdEnd.isBefore(wtdStart);
        boolean hasYtd = ytdStart != null && ytdEnd != null && !ytdEnd.isBefore(ytdStart);

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("scopedIds", scopedRmScIds);
        params.put("qStart", Date.valueOf(queryStart));
        params.put("qEnd", Date.valueOf(queryEnd));
        params.put("eligibleModes", eligibleModes);

        String wtdCond = hasWtd ? "u.meeting_date BETWEEN :wtdStart AND :wtdEnd" : "1 = 0";
        String ytdCond = hasYtd ? "u.meeting_date BETWEEN :ytdStart AND :ytdEnd" : "1 = 0";
        if (hasWtd) {
            params.put("wtdStart", Date.valueOf(wtdStart));
            params.put("wtdEnd", Date.valueOf(wtdEnd));
        }
        if (hasYtd) {
            params.put("ytdStart", Date.valueOf(ytdStart));
            params.put("ytdEnd", Date.valueOf(ytdEnd));
        }

        String itemBranch = "SELECT "
                + "DATE_FORMAT(cm.meeting_date, '%Y-%m') AS month_key, "
                + "cm.meeting_date AS meeting_date, "
                + CANONICAL_BUSINESS_ITEM_CATEGORY_SQL + " AS category, "
                + "bi.amount AS amount "
                + "FROM client_meetings cm "
                + "INNER JOIN clients c ON c.id = cm.client_id "
                + "INNER JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "  SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "  WHERE cmv2.client_meeting_id = cm.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + ") "
                + "INNER JOIN client_meeting_verification_business_items bi "
                + "  ON bi.client_meeting_verification_id = cmv.id "
                + "WHERE cm.is_deleted = 0 AND c.is_deleted = 0 "
                + "  AND c.sales_person_id IN (:scopedIds) "
                + "  AND cmv.verification_status = 'VERIFIED' "
                + "  AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES' "
                + "  AND cm.meeting_mode IN (:eligibleModes) "
                + "  AND cm.meeting_date BETWEEN :qStart AND :qEnd";

        // Legacy fallback ONLY when verification has zero business_items rows AND a single category token
        String legacySingleBranch = "SELECT "
                + "DATE_FORMAT(cm.meeting_date, '%Y-%m') AS month_key, "
                + "cm.meeting_date AS meeting_date, "
                + CANONICAL_LEGACY_VERIF_CATEGORY_SQL + " AS category, "
                + "cmv.investment_amount AS amount "
                + "FROM client_meetings cm "
                + "INNER JOIN clients c ON c.id = cm.client_id "
                + "INNER JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "  SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "  WHERE cmv2.client_meeting_id = cm.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + ") "
                + "WHERE cm.is_deleted = 0 AND c.is_deleted = 0 "
                + "  AND c.sales_person_id IN (:scopedIds) "
                + "  AND cmv.verification_status = 'VERIFIED' "
                + "  AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES' "
                + "  AND cm.meeting_mode IN (:eligibleModes) "
                + "  AND cm.meeting_date BETWEEN :qStart AND :qEnd "
                + "  AND NOT EXISTS (SELECT 1 FROM client_meeting_verification_business_items bi_chk "
                + "                  WHERE bi_chk.client_meeting_verification_id = cmv.id) "
                + "  AND COALESCE(NULLIF(TRIM(cmv.business_types), ''), NULLIF(TRIM(cmv.investment_type), '')) IS NOT NULL "
                + "  AND LOCATE(',', COALESCE(NULLIF(TRIM(cmv.business_types), ''), NULLIF(TRIM(cmv.investment_type), ''))) = 0";

        // Legacy multi-category verifications without item rows are tagged __UNSPLIT_LEGACY__
        // to eliminate a redundant second scan of client_meetings + verifications.
        String legacyUnsplitBranch = "SELECT "
                + "DATE_FORMAT(cm.meeting_date, '%Y-%m') AS month_key, "
                + "cm.meeting_date AS meeting_date, "
                + "'" + UNSPLIT_LEGACY_CATEGORY + "' AS category, "
                + "CAST(NULL AS DECIMAL(15, 2)) AS amount "
                + "FROM client_meetings cm "
                + "INNER JOIN clients c ON c.id = cm.client_id "
                + "INNER JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "  SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "  WHERE cmv2.client_meeting_id = cm.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + ") "
                + "WHERE cm.is_deleted = 0 AND c.is_deleted = 0 "
                + "  AND c.sales_person_id IN (:scopedIds) "
                + "  AND cmv.verification_status = 'VERIFIED' "
                + "  AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES' "
                + "  AND cm.meeting_mode IN (:eligibleModes) "
                + "  AND cm.meeting_date BETWEEN :qStart AND :qEnd "
                + "  AND NOT EXISTS (SELECT 1 FROM client_meeting_verification_business_items bi_chk "
                + "                  WHERE bi_chk.client_meeting_verification_id = cmv.id) "
                + "  AND LOCATE(',', COALESCE(NULLIF(TRIM(cmv.business_types), ''), NULLIF(TRIM(cmv.investment_type), ''))) > 0";

        String sql = "SELECT u.month_key, u.category, "
                + "COUNT(*) AS m_item_cnt, "
                + "COALESCE(SUM(CASE WHEN u.amount IS NULL THEN 1 ELSE 0 END), 0) AS m_missing_cnt, "
                + "COALESCE(SUM(u.amount), 0) AS m_sum, "
                + "COALESCE(SUM(CASE WHEN " + wtdCond + " THEN 1 ELSE 0 END), 0) AS wtd_item_cnt, "
                + "COALESCE(SUM(CASE WHEN " + wtdCond + " AND u.amount IS NULL THEN 1 ELSE 0 END), 0) AS wtd_missing_cnt, "
                + "COALESCE(SUM(CASE WHEN " + wtdCond + " THEN u.amount ELSE 0 END), 0) AS wtd_sum, "
                + "COALESCE(SUM(CASE WHEN " + ytdCond + " THEN 1 ELSE 0 END), 0) AS ytd_item_cnt, "
                + "COALESCE(SUM(CASE WHEN " + ytdCond + " AND u.amount IS NULL THEN 1 ELSE 0 END), 0) AS ytd_missing_cnt, "
                + "COALESCE(SUM(CASE WHEN " + ytdCond + " THEN u.amount ELSE 0 END), 0) AS ytd_sum "
                + "FROM (" + itemBranch + " UNION ALL " + legacySingleBranch + " UNION ALL " + legacyUnsplitBranch + ") u "
                + "WHERE u.category IN ('SIP_START', 'SIP_STOP', 'LUMPSUM', 'CHANGE_OF_BROKER', 'REDEEM', '" + UNSPLIT_LEGACY_CATEGORY + "') "
                + "GROUP BY u.month_key, u.category";

        Query query = entityManager.createNativeQuery(sql);
        bind(query, params);
        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<MonthlyBusinessCategoryRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new MonthlyBusinessCategoryRow(
                    row[0].toString(),
                    row[1].toString(),
                    toLong(row[2]),
                    toLong(row[3]),
                    toBigDecimal(row[4]),
                    toLong(row[5]),
                    toLong(row[6]),
                    toBigDecimal(row[7]),
                    toLong(row[8]),
                    toLong(row[9]),
                    toBigDecimal(row[10])
            ));
        }
        return result;
    }

    public long countUnsplitMultiCategoryLegacyVerifications(
            Set<Long> scopedRmScIds,
            LocalDate queryStart,
            LocalDate queryEnd,
            List<String> eligibleModes) {
        if (scopedRmScIds == null || scopedRmScIds.isEmpty() || queryEnd.isBefore(queryStart)) {
            return 0L;
        }
        String sql = "SELECT COUNT(DISTINCT cmv.id) "
                + "FROM client_meetings cm "
                + "INNER JOIN clients c ON c.id = cm.client_id "
                + "INNER JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "  SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "  WHERE cmv2.client_meeting_id = cm.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + ") "
                + "WHERE cm.is_deleted = 0 AND c.is_deleted = 0 "
                + "  AND c.sales_person_id IN (:scopedIds) "
                + "  AND cmv.verification_status = 'VERIFIED' "
                + "  AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES' "
                + "  AND cm.meeting_mode IN (:eligibleModes) "
                + "  AND cm.meeting_date BETWEEN :qStart AND :qEnd "
                + "  AND NOT EXISTS (SELECT 1 FROM client_meeting_verification_business_items bi_chk "
                + "                  WHERE bi_chk.client_meeting_verification_id = cmv.id) "
                + "  AND LOCATE(',', COALESCE(NULLIF(TRIM(cmv.business_types), ''), NULLIF(TRIM(cmv.investment_type), ''))) > 0";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("scopedIds", scopedRmScIds);
        query.setParameter("eligibleModes", eligibleModes);
        query.setParameter("qStart", Date.valueOf(queryStart));
        query.setParameter("qEnd", Date.valueOf(queryEnd));
        return toLong(query.getSingleResult());
    }

    /**
     * Distinct converted leads with Decision B approved fallback chain:
     * 1) leads.converted_at (EXACT)
     * 2) matching conversion meeting (CONVERTED_CLIENT / ALREADY_CLIENT) meeting_date (MEETING_DATE_FALLBACK)
     * 3) leads.updated_at (LEAD_UPDATED_AT_FALLBACK)
     * Never uses assigned_date, meeting assignment date, PC verification date, or clients.client_since.
     */
    public List<ConvertedLeadBucketRow> aggregateConvertedLeads(
            Set<Long> scopedRmScIds,
            LocalDate yearStart,
            LocalDate yearEnd,
            LocalDate weekStart,
            LocalDate weekEnd,
            LocalDate thisMonthStart,
            LocalDate thisMonthEnd,
            LocalDate lastMonthStart,
            LocalDate lastMonthEnd) {
        if (scopedRmScIds == null || scopedRmScIds.isEmpty()) {
            return List.of();
        }

        // Split into 3 mutually exclusive indexed branches to eliminate full-table scans while
        // preserving exact ownership-fallback semantics (including EXACT rows where
        // converted_sales_person_id is NULL):
        //   1) EXACT + non-null converted_sales_person_id -> idx_leads_conv_sp_del_at covering range scan
        //   2) EXACT + NULL converted_sales_person_id     -> idx_leads_conv_sp_del_at IS NULL range scan + fallback owner
        //   3) LEGACY (converted_at IS NULL, CONVERTED)   -> idx_lead_status + latest conversion meeting lookup
        String latestConvMeetingJoin = "  LEFT JOIN meetings cm ON cm.id = ("
                + "    SELECT m2.id FROM meetings m2 "
                + "    WHERE m2.lead_id = l.id "
                + "      AND m2.is_deleted = 0 "
                + "      AND m2.lead_status IN ('CONVERTED_CLIENT', 'ALREADY_CLIENT') "
                + "    ORDER BY m2.meeting_date DESC, m2.id DESC "
                + "    LIMIT 1"
                + "  ) ";

        String sql = "WITH resolved AS ("
                + "  SELECT l.id AS lead_id, "
                + "         l.converted_sales_person_id AS owner_id, "
                + "         DATE(l.converted_at) AS eff_date, "
                + "         'EXACT' AS src_type "
                + "  FROM leads l "
                + "  WHERE l.converted_sales_person_id IN (:scopedIds) "
                + "    AND l.is_deleted = 0 "
                + "    AND l.converted_at IS NOT NULL "
                + "  UNION ALL "
                + "  SELECT l.id AS lead_id, "
                + "         COALESCE(cm.assigned_employee_id, l.assigned_sales_person_id) AS owner_id, "
                + "         DATE(l.converted_at) AS eff_date, "
                + "         'EXACT' AS src_type "
                + "  FROM leads l "
                + latestConvMeetingJoin
                + "  WHERE l.converted_sales_person_id IS NULL "
                + "    AND l.is_deleted = 0 "
                + "    AND l.converted_at IS NOT NULL "
                + "  UNION ALL "
                + "  SELECT l.id AS lead_id, "
                + "         COALESCE(l.converted_sales_person_id, cm.assigned_employee_id, l.assigned_sales_person_id) AS owner_id, "
                + "         CASE "
                + "           WHEN cm.meeting_date IS NOT NULL THEN cm.meeting_date "
                + "           WHEN l.updated_at IS NOT NULL THEN DATE(l.updated_at) "
                + "           ELSE NULL "
                + "         END AS eff_date, "
                + "         CASE "
                + "           WHEN cm.meeting_date IS NOT NULL THEN 'MEETING_DATE_FALLBACK' "
                + "           WHEN l.updated_at IS NOT NULL THEN 'LEAD_UPDATED_AT_FALLBACK' "
                + "           ELSE 'UNATTRIBUTED' "
                + "         END AS src_type "
                + "  FROM leads l "
                + latestConvMeetingJoin
                + "  WHERE l.lead_status = 'CONVERTED' "
                + "    AND l.is_deleted = 0 "
                + "    AND l.converted_at IS NULL"
                + ") "
                + "SELECT "
                + "  CASE WHEN r.eff_date BETWEEN :yearStart AND :yearEnd THEN DATE_FORMAT(r.eff_date, '%Y-%m') ELSE '__OUTSIDE__' END AS month_key, "
                + "  r.src_type, "
                + "  COUNT(DISTINCT CASE WHEN r.eff_date BETWEEN :yearStart AND :yearEnd THEN r.lead_id END) AS month_cnt, "
                + "  COUNT(DISTINCT CASE WHEN r.eff_date BETWEEN :weekStart AND :weekEnd THEN r.lead_id END) AS week_cnt, "
                + "  COUNT(DISTINCT CASE WHEN r.eff_date BETWEEN :thisMonthStart AND :thisMonthEnd THEN r.lead_id END) AS this_month_cnt, "
                + "  COUNT(DISTINCT CASE WHEN r.eff_date BETWEEN :lastMonthStart AND :lastMonthEnd THEN r.lead_id END) AS last_month_cnt, "
                + "  COUNT(DISTINCT CASE WHEN r.src_type = 'UNATTRIBUTED' THEN r.lead_id END) AS unattr_cnt "
                + "FROM resolved r "
                + "WHERE r.owner_id IN (:scopedIds) "
                + "GROUP BY month_key, r.src_type";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("scopedIds", scopedRmScIds);
        query.setParameter("yearStart", Date.valueOf(yearStart));
        query.setParameter("yearEnd", Date.valueOf(yearEnd));
        query.setParameter("weekStart", Date.valueOf(weekStart));
        query.setParameter("weekEnd", Date.valueOf(weekEnd));
        query.setParameter("thisMonthStart", Date.valueOf(thisMonthStart));
        query.setParameter("thisMonthEnd", Date.valueOf(thisMonthEnd));
        query.setParameter("lastMonthStart", Date.valueOf(lastMonthStart));
        query.setParameter("lastMonthEnd", Date.valueOf(lastMonthEnd));

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<ConvertedLeadBucketRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new ConvertedLeadBucketRow(
                    row[0].toString(),
                    row[1].toString(),
                    toLong(row[2]),
                    toLong(row[3]),
                    toLong(row[4]),
                    toLong(row[5]),
                    toLong(row[6])
            ));
        }
        return result;
    }

    /**
     * Source-aware monthly distinct conducted meetings across BOTH client_meetings and meetings.
     * Prefixes keys with 'CLIENT:' / 'LEAD:' so identical meeting_code values never collide.
     */
    public List<MonthlyMeetingConductedRow> aggregateConductedMeetingsMonthly(
            Set<Long> scopedRmScIds,
            LocalDate queryStart,
            LocalDate queryEnd,
            List<String> eligibleModes) {
        if (scopedRmScIds == null || scopedRmScIds.isEmpty() || queryEnd.isBefore(queryStart)) {
            return List.of();
        }

        // Explicitly normalize charset & collation across both UNION ALL branches so MySQL does not
        // throw Error 1271 when legacy `meetings` (e.g. utf8mb4_0900_ai_ci) and `client_meetings`
        // (utf8mb4_unicode_ci) differ in table/column collation on production.
        String sql = "SELECT u.month_key, "
                + "COUNT(DISTINCT CASE WHEN u.src = 'CLIENT' THEN u.src_key END) AS client_cnt, "
                + "COUNT(DISTINCT CASE WHEN u.src = 'LEAD' THEN u.src_key END) AS lead_cnt, "
                + "COUNT(DISTINCT u.src_key) AS combined_cnt "
                + "FROM ("
                + "  SELECT CONVERT(DATE_FORMAT(cm.meeting_date, '%Y-%m') USING utf8mb4) COLLATE utf8mb4_unicode_ci AS month_key, "
                + "         CONVERT('CLIENT' USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src, "
                + "         CONVERT(CONCAT('CLIENT:', COALESCE(NULLIF(TRIM(cm.meeting_code), ''), CONCAT('ID-', cm.id))) USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src_key "
                + "  FROM client_meetings cm "
                + "  WHERE cm.is_deleted = 0 "
                + "    AND cm.meeting_status = 'COMPLETED' "
                + "    AND cm.meeting_conducted = 'CONDUCTED' "
                + "    AND cm.meeting_mode IN (:eligibleModes) "
                + "    AND cm.assigned_employee_id IN (:scopedIds) "
                + "    AND cm.meeting_date BETWEEN :qStart AND :qEnd "
                + "  UNION ALL "
                + "  SELECT CONVERT(DATE_FORMAT(m.meeting_date, '%Y-%m') USING utf8mb4) COLLATE utf8mb4_unicode_ci AS month_key, "
                + "         CONVERT('LEAD' USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src, "
                + "         CONVERT(CONCAT('LEAD:', COALESCE(NULLIF(TRIM(m.meeting_code), ''), CONCAT('ID-', m.id))) USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src_key "
                + "  FROM meetings m "
                + "  WHERE m.is_deleted = 0 "
                + "    AND m.status = 'ACTIVE' "
                + "    AND m.meeting_status = 'COMPLETED' "
                + "    AND m.meeting_conducted = 'CONDUCTED' "
                + "    AND m.meeting_mode IN (:eligibleModes) "
                + "    AND m.assigned_employee_id IN (:scopedIds) "
                + "    AND m.meeting_date BETWEEN :qStart AND :qEnd"
                + ") u "
                + "GROUP BY u.month_key "
                + "ORDER BY u.month_key ASC";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("scopedIds", scopedRmScIds);
        query.setParameter("eligibleModes", eligibleModes);
        query.setParameter("qStart", Date.valueOf(queryStart));
        query.setParameter("qEnd", Date.valueOf(queryEnd));

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<MonthlyMeetingConductedRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new MonthlyMeetingConductedRow(
                    row[0].toString(),
                    toLong(row[1]),
                    toLong(row[2]),
                    toLong(row[3])
            ));
        }
        return result;
    }

    private void bind(Query query, Map<String, Object> params) {
        for (Map.Entry<String, Object> e : params.entrySet()) {
            query.setParameter(e.getKey(), e.getValue());
        }
    }

    /**
     * Resolves actual earliest client creation and verified business dates from the database.
     * Never returns hardcoded tracking start dates.
     */
    public DataAvailabilityBounds findDataAvailabilityBounds() {
        String sql = "SELECT "
                + "(SELECT MIN(DATE(c.created_at)) FROM clients c WHERE c.is_deleted = 0), "
                + "(SELECT MIN(cm.meeting_date) FROM client_meetings cm "
                + "  INNER JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "    SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "    WHERE cmv2.client_meeting_id = cm.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + "  ) "
                + "  WHERE cm.is_deleted = 0 AND cmv.verification_status = 'VERIFIED' "
                + "    AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES')";
        Query query = entityManager.createNativeQuery(sql);
        Object[] row = (Object[]) query.getSingleResult();
        return new DataAvailabilityBounds(toLocalDate(row[0]), toLocalDate(row[1]));
    }

    /**
     * Aggregates distinct clients created within [queryStart, queryEnd] using actual clients.created_at.
     * Historical ownership at creation time is resolved ONLY from:
     *   1) latest client_assignment_histories row on/before DATE(c.created_at)
     *   2) clients.created_by_sales_person_id
     * Clients where neither exists are counted in missingOwnershipCount (never fabricated from current sales_person_id).
     */
    public List<DynamicClientCreatedRow> aggregateClientCreatedByBucket(
            Set<Long> scopedRmScIds,
            LocalDate queryStart,
            LocalDate queryEnd,
            AnalyticsGranularity granularity) {
        if (scopedRmScIds == null || scopedRmScIds.isEmpty() || queryEnd.isBefore(queryStart)) {
            return List.of();
        }

        String bucketExpr = bucketKeySql("DATE(c.created_at)", granularity);
        String sql = "SELECT "
                + "  t.bucket_key, "
                + "  COUNT(DISTINCT CASE WHEN t.owner_id IN (:scopedIds) THEN t.client_id END) AS scoped_cnt, "
                + "  COUNT(DISTINCT CASE WHEN t.owner_id IS NULL THEN t.client_id END) AS missing_owner_cnt "
                + "FROM ("
                + "  SELECT "
                + "    " + bucketExpr + " AS bucket_key, "
                + "    c.id AS client_id, "
                + "    COALESCE(("
                + "      SELECT h.assigned_to_user_id FROM client_assignment_histories h "
                + "      WHERE h.client_id = c.id AND h.assignment_date <= DATE(c.created_at) "
                + "      ORDER BY h.assignment_date DESC, h.assigned_at DESC, h.id DESC "
                + "      LIMIT 1"
                + "    ), c.created_by_sales_person_id) AS owner_id "
                + "  FROM clients c "
                + "  WHERE c.is_deleted = 0 "
                + "    AND c.created_at >= :qStartTs "
                + "    AND c.created_at < :qEndExclTs"
                + ") t "
                + "GROUP BY t.bucket_key "
                + "ORDER BY t.bucket_key ASC";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("scopedIds", scopedRmScIds);
        query.setParameter("qStartTs", Timestamp.valueOf(queryStart.atStartOfDay()));
        query.setParameter("qEndExclTs", Timestamp.valueOf(queryEnd.plusDays(1).atStartOfDay()));

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<DynamicClientCreatedRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new DynamicClientCreatedRow(
                    row[0].toString(),
                    toLong(row[1]),
                    toLong(row[2])
            ));
        }
        return result;
    }

    /**
     * Dynamic bucketed verified business aggregation across all 5 categories plus unsplit legacy count.
     * No hardcoded start date or bucket count.
     */
    public List<DynamicBusinessBucketRow> aggregateBusinessByBucketAndCategory(
            Set<Long> scopedRmScIds,
            LocalDate queryStart,
            LocalDate queryEnd,
            AnalyticsGranularity granularity,
            List<String> eligibleModes) {
        if (scopedRmScIds == null || scopedRmScIds.isEmpty() || queryEnd.isBefore(queryStart)) {
            return List.of();
        }

        String bucketExpr = "CONVERT(" + bucketKeySql("cm.meeting_date", granularity) + " USING utf8mb4) COLLATE utf8mb4_unicode_ci";

        String itemBranch = "SELECT "
                + bucketExpr + " AS bucket_key, "
                + CANONICAL_BUSINESS_ITEM_CATEGORY_SQL + " AS category, "
                + "bi.amount AS amount "
                + "FROM client_meetings cm "
                + "INNER JOIN clients c ON c.id = cm.client_id "
                + "INNER JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "  SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "  WHERE cmv2.client_meeting_id = cm.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + ") "
                + "INNER JOIN client_meeting_verification_business_items bi "
                + "  ON bi.client_meeting_verification_id = cmv.id "
                + "WHERE cm.is_deleted = 0 AND c.is_deleted = 0 "
                + "  AND c.sales_person_id IN (:scopedIds) "
                + "  AND cmv.verification_status = 'VERIFIED' "
                + "  AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES' "
                + "  AND cm.meeting_mode IN (:eligibleModes) "
                + "  AND cm.meeting_date BETWEEN :qStart AND :qEnd";

        String legacySingleBranch = "SELECT "
                + bucketExpr + " AS bucket_key, "
                + CANONICAL_LEGACY_VERIF_CATEGORY_SQL + " AS category, "
                + "cmv.investment_amount AS amount "
                + "FROM client_meetings cm "
                + "INNER JOIN clients c ON c.id = cm.client_id "
                + "INNER JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "  SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "  WHERE cmv2.client_meeting_id = cm.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + ") "
                + "WHERE cm.is_deleted = 0 AND c.is_deleted = 0 "
                + "  AND c.sales_person_id IN (:scopedIds) "
                + "  AND cmv.verification_status = 'VERIFIED' "
                + "  AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES' "
                + "  AND cm.meeting_mode IN (:eligibleModes) "
                + "  AND cm.meeting_date BETWEEN :qStart AND :qEnd "
                + "  AND NOT EXISTS (SELECT 1 FROM client_meeting_verification_business_items bi_chk "
                + "                  WHERE bi_chk.client_meeting_verification_id = cmv.id) "
                + "  AND COALESCE(NULLIF(TRIM(cmv.business_types), ''), NULLIF(TRIM(cmv.investment_type), '')) IS NOT NULL "
                + "  AND LOCATE(',', COALESCE(NULLIF(TRIM(cmv.business_types), ''), NULLIF(TRIM(cmv.investment_type), ''))) = 0";

        String legacyUnsplitBranch = "SELECT "
                + bucketExpr + " AS bucket_key, "
                + "'" + UNSPLIT_LEGACY_CATEGORY + "' AS category, "
                + "CAST(NULL AS DECIMAL(15, 2)) AS amount "
                + "FROM client_meetings cm "
                + "INNER JOIN clients c ON c.id = cm.client_id "
                + "INNER JOIN client_meeting_verifications cmv ON cmv.id = ("
                + "  SELECT MAX(cmv2.id) FROM client_meeting_verifications cmv2 "
                + "  WHERE cmv2.client_meeting_id = cm.id AND cmv2.is_current = 1 AND cmv2.is_deleted = 0"
                + ") "
                + "WHERE cm.is_deleted = 0 AND c.is_deleted = 0 "
                + "  AND c.sales_person_id IN (:scopedIds) "
                + "  AND cmv.verification_status = 'VERIFIED' "
                + "  AND UPPER(COALESCE(cmv.business_generated, '')) = 'YES' "
                + "  AND cm.meeting_mode IN (:eligibleModes) "
                + "  AND cm.meeting_date BETWEEN :qStart AND :qEnd "
                + "  AND NOT EXISTS (SELECT 1 FROM client_meeting_verification_business_items bi_chk "
                + "                  WHERE bi_chk.client_meeting_verification_id = cmv.id) "
                + "  AND LOCATE(',', COALESCE(NULLIF(TRIM(cmv.business_types), ''), NULLIF(TRIM(cmv.investment_type), ''))) > 0";

        String sql = "SELECT u.bucket_key, u.category, "
                + "COUNT(*) AS item_cnt, "
                + "COALESCE(SUM(CASE WHEN u.amount IS NULL THEN 1 ELSE 0 END), 0) AS missing_cnt, "
                + "COALESCE(SUM(u.amount), 0) AS non_null_sum "
                + "FROM (" + itemBranch + " UNION ALL " + legacySingleBranch + " UNION ALL " + legacyUnsplitBranch + ") u "
                + "WHERE u.category IN ('SIP_START', 'SIP_STOP', 'LUMPSUM', 'CHANGE_OF_BROKER', 'REDEEM', '" + UNSPLIT_LEGACY_CATEGORY + "') "
                + "GROUP BY u.bucket_key, u.category "
                + "ORDER BY u.bucket_key ASC";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("scopedIds", scopedRmScIds);
        query.setParameter("eligibleModes", eligibleModes);
        query.setParameter("qStart", Date.valueOf(queryStart));
        query.setParameter("qEnd", Date.valueOf(queryEnd));

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<DynamicBusinessBucketRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new DynamicBusinessBucketRow(
                    row[0].toString(),
                    row[1].toString(),
                    toLong(row[2]),
                    toLong(row[3]),
                    toBigDecimal(row[4])
            ));
        }
        return result;
    }

    /**
     * Source-aware conducted meeting counts grouped by dynamic bucket (DAILY / WEEKLY / MONTHLY).
     * Uses explicit utf8mb4_unicode_ci collation normalization across UNION ALL branches (MySQL 1271 safe).
     */
    public List<MonthlyMeetingConductedRow> aggregateConductedMeetingsByBucket(
            Set<Long> scopedRmScIds,
            LocalDate queryStart,
            LocalDate queryEnd,
            AnalyticsGranularity granularity,
            List<String> eligibleModes) {
        if (scopedRmScIds == null || scopedRmScIds.isEmpty() || queryEnd.isBefore(queryStart)) {
            return List.of();
        }

        String cmBucket = "CONVERT(" + bucketKeySql("cm.meeting_date", granularity) + " USING utf8mb4) COLLATE utf8mb4_unicode_ci";
        String mBucket = "CONVERT(" + bucketKeySql("m.meeting_date", granularity) + " USING utf8mb4) COLLATE utf8mb4_unicode_ci";

        String sql = "SELECT u.bucket_key, "
                + "COUNT(DISTINCT CASE WHEN u.src = 'CLIENT' THEN u.src_key END) AS client_cnt, "
                + "COUNT(DISTINCT CASE WHEN u.src = 'LEAD' THEN u.src_key END) AS lead_cnt, "
                + "COUNT(DISTINCT u.src_key) AS combined_cnt "
                + "FROM ("
                + "  SELECT " + cmBucket + " AS bucket_key, "
                + "         CONVERT('CLIENT' USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src, "
                + "         CONVERT(CONCAT('CLIENT:', COALESCE(NULLIF(TRIM(cm.meeting_code), ''), CONCAT('ID-', cm.id))) USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src_key "
                + "  FROM client_meetings cm "
                + "  WHERE cm.is_deleted = 0 "
                + "    AND cm.meeting_status = 'COMPLETED' "
                + "    AND cm.meeting_conducted = 'CONDUCTED' "
                + "    AND cm.meeting_mode IN (:eligibleModes) "
                + "    AND cm.assigned_employee_id IN (:scopedIds) "
                + "    AND cm.meeting_date BETWEEN :qStart AND :qEnd "
                + "  UNION ALL "
                + "  SELECT " + mBucket + " AS bucket_key, "
                + "         CONVERT('LEAD' USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src, "
                + "         CONVERT(CONCAT('LEAD:', COALESCE(NULLIF(TRIM(m.meeting_code), ''), CONCAT('ID-', m.id))) USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src_key "
                + "  FROM meetings m "
                + "  WHERE m.is_deleted = 0 "
                + "    AND m.status = 'ACTIVE' "
                + "    AND m.meeting_status = 'COMPLETED' "
                + "    AND m.meeting_conducted = 'CONDUCTED' "
                + "    AND m.meeting_mode IN (:eligibleModes) "
                + "    AND m.assigned_employee_id IN (:scopedIds) "
                + "    AND m.meeting_date BETWEEN :qStart AND :qEnd"
                + ") u "
                + "GROUP BY u.bucket_key "
                + "ORDER BY u.bucket_key ASC";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("scopedIds", scopedRmScIds);
        query.setParameter("eligibleModes", eligibleModes);
        query.setParameter("qStart", Date.valueOf(queryStart));
        query.setParameter("qEnd", Date.valueOf(queryEnd));

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<MonthlyMeetingConductedRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new MonthlyMeetingConductedRow(
                    row[0].toString(),
                    toLong(row[1]),
                    toLong(row[2]),
                    toLong(row[3])
            ));
        }
        return result;
    }

    /**
     * Exact deduplicated conducted meeting totals across the entire [queryStart, queryEnd] range.
     * Prevents overcounting when the same meeting_code appears across multiple buckets.
     */
    public MonthlyMeetingConductedRow countConductedMeetingsTotal(
            Set<Long> scopedRmScIds,
            LocalDate queryStart,
            LocalDate queryEnd,
            List<String> eligibleModes) {
        if (scopedRmScIds == null || scopedRmScIds.isEmpty() || queryEnd.isBefore(queryStart)) {
            return new MonthlyMeetingConductedRow("TOTAL", 0L, 0L, 0L);
        }

        String sql = "SELECT "
                + "COUNT(DISTINCT CASE WHEN u.src = 'CLIENT' THEN u.src_key END) AS client_cnt, "
                + "COUNT(DISTINCT CASE WHEN u.src = 'LEAD' THEN u.src_key END) AS lead_cnt, "
                + "COUNT(DISTINCT u.src_key) AS combined_cnt "
                + "FROM ("
                + "  SELECT CONVERT('CLIENT' USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src, "
                + "         CONVERT(CONCAT('CLIENT:', COALESCE(NULLIF(TRIM(cm.meeting_code), ''), CONCAT('ID-', cm.id))) USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src_key "
                + "  FROM client_meetings cm "
                + "  WHERE cm.is_deleted = 0 "
                + "    AND cm.meeting_status = 'COMPLETED' "
                + "    AND cm.meeting_conducted = 'CONDUCTED' "
                + "    AND cm.meeting_mode IN (:eligibleModes) "
                + "    AND cm.assigned_employee_id IN (:scopedIds) "
                + "    AND cm.meeting_date BETWEEN :qStart AND :qEnd "
                + "  UNION ALL "
                + "  SELECT CONVERT('LEAD' USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src, "
                + "         CONVERT(CONCAT('LEAD:', COALESCE(NULLIF(TRIM(m.meeting_code), ''), CONCAT('ID-', m.id))) USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src_key "
                + "  FROM meetings m "
                + "  WHERE m.is_deleted = 0 "
                + "    AND m.status = 'ACTIVE' "
                + "    AND m.meeting_status = 'COMPLETED' "
                + "    AND m.meeting_conducted = 'CONDUCTED' "
                + "    AND m.meeting_mode IN (:eligibleModes) "
                + "    AND m.assigned_employee_id IN (:scopedIds) "
                + "    AND m.meeting_date BETWEEN :qStart AND :qEnd"
                + ") u";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("scopedIds", scopedRmScIds);
        query.setParameter("eligibleModes", eligibleModes);
        query.setParameter("qStart", Date.valueOf(queryStart));
        query.setParameter("qEnd", Date.valueOf(queryEnd));
        Object[] row = (Object[]) query.getSingleResult();
        return new MonthlyMeetingConductedRow("TOTAL", toLong(row[0]), toLong(row[1]), toLong(row[2]));
    }

    /**
     * Distinct converted leads grouped by dynamic bucket using the approved Decision B fallback chain
     * and the 3-branch indexed ownership-fallback CTE.
     */
    public List<DynamicConvertedLeadBucketRow> aggregateConvertedLeadsByBucket(
            Set<Long> scopedRmScIds,
            LocalDate queryStart,
            LocalDate queryEnd,
            AnalyticsGranularity granularity) {
        if (scopedRmScIds == null || scopedRmScIds.isEmpty() || queryEnd.isBefore(queryStart)) {
            return List.of();
        }

        String bucketExpr = bucketKeySql("r.eff_date", granularity);
        String latestConvMeetingJoin = "  LEFT JOIN meetings cm ON cm.id = ("
                + "    SELECT m2.id FROM meetings m2 "
                + "    WHERE m2.lead_id = l.id "
                + "      AND m2.is_deleted = 0 "
                + "      AND m2.lead_status IN ('CONVERTED_CLIENT', 'ALREADY_CLIENT') "
                + "    ORDER BY m2.meeting_date DESC, m2.id DESC "
                + "    LIMIT 1"
                + "  ) ";

        String sql = "WITH resolved AS ("
                + "  SELECT l.id AS lead_id, "
                + "         l.converted_sales_person_id AS owner_id, "
                + "         DATE(l.converted_at) AS eff_date, "
                + "         'EXACT' AS src_type "
                + "  FROM leads l "
                + "  WHERE l.converted_sales_person_id IN (:scopedIds) "
                + "    AND l.is_deleted = 0 "
                + "    AND l.converted_at IS NOT NULL "
                + "  UNION ALL "
                + "  SELECT l.id AS lead_id, "
                + "         COALESCE(cm.assigned_employee_id, l.assigned_sales_person_id) AS owner_id, "
                + "         DATE(l.converted_at) AS eff_date, "
                + "         'EXACT' AS src_type "
                + "  FROM leads l "
                + latestConvMeetingJoin
                + "  WHERE l.converted_sales_person_id IS NULL "
                + "    AND l.is_deleted = 0 "
                + "    AND l.converted_at IS NOT NULL "
                + "  UNION ALL "
                + "  SELECT l.id AS lead_id, "
                + "         COALESCE(l.converted_sales_person_id, cm.assigned_employee_id, l.assigned_sales_person_id) AS owner_id, "
                + "         CASE "
                + "           WHEN cm.meeting_date IS NOT NULL THEN cm.meeting_date "
                + "           WHEN l.updated_at IS NOT NULL THEN DATE(l.updated_at) "
                + "           ELSE NULL "
                + "         END AS eff_date, "
                + "         CASE "
                + "           WHEN cm.meeting_date IS NOT NULL THEN 'MEETING_DATE_FALLBACK' "
                + "           WHEN l.updated_at IS NOT NULL THEN 'LEAD_UPDATED_AT_FALLBACK' "
                + "           ELSE 'UNATTRIBUTED' "
                + "         END AS src_type "
                + "  FROM leads l "
                + latestConvMeetingJoin
                + "  WHERE l.lead_status = 'CONVERTED' "
                + "    AND l.is_deleted = 0 "
                + "    AND l.converted_at IS NULL"
                + ") "
                + "SELECT "
                + "  CASE WHEN r.eff_date BETWEEN :qStart AND :qEnd THEN " + bucketExpr + " ELSE '__OUTSIDE__' END AS bucket_key, "
                + "  r.src_type, "
                + "  COUNT(DISTINCT CASE WHEN r.eff_date BETWEEN :qStart AND :qEnd THEN r.lead_id END) AS bucket_cnt, "
                + "  COUNT(DISTINCT CASE WHEN r.src_type = 'UNATTRIBUTED' THEN r.lead_id END) AS unattr_cnt "
                + "FROM resolved r "
                + "WHERE r.owner_id IN (:scopedIds) "
                + "GROUP BY bucket_key, r.src_type";

        Query query = entityManager.createNativeQuery(sql);
        query.setParameter("scopedIds", scopedRmScIds);
        query.setParameter("qStart", Date.valueOf(queryStart));
        query.setParameter("qEnd", Date.valueOf(queryEnd));

        @SuppressWarnings("unchecked")
        List<Object[]> rows = query.getResultList();
        List<DynamicConvertedLeadBucketRow> result = new ArrayList<>(rows.size());
        for (Object[] row : rows) {
            result.add(new DynamicConvertedLeadBucketRow(
                    row[0].toString(),
                    row[1].toString(),
                    toLong(row[2]),
                    toLong(row[3])
            ));
        }
        return result;
    }

    private static String bucketKeySql(String dateExpr, AnalyticsGranularity granularity) {
        return switch (granularity) {
            case DAILY -> "DATE_FORMAT(" + dateExpr + ", '%Y-%m-%d')";
            case WEEKLY -> "DATE_FORMAT(DATE_SUB(" + dateExpr + ", INTERVAL WEEKDAY(" + dateExpr + ") DAY), '%Y-%m-%d')";
            case MONTHLY -> "DATE_FORMAT(" + dateExpr + ", '%Y-%m')";
        };
    }

    private long toLong(Object val) {
        return val == null ? 0L : ((Number) val).longValue();
    }

    private BigDecimal toBigDecimal(Object val) {
        if (val == null) {
            return BigDecimal.ZERO;
        }
        if (val instanceof BigDecimal bd) {
            return bd;
        }
        return new BigDecimal(val.toString());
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
        return LocalDate.parse(val.toString());
    }

    public record MonthWindow(String monthKey, YearMonth yearMonth, LocalDate startDate, LocalDate endDate) {
    }

    public record AssignmentHistoryBaselineStats(
            LocalDate earliestAssignmentHistoryDate,
            long totalActiveClients,
            long activeClientsWithHistory,
            long activeClientsWithoutHistory
    ) {
    }

    public record MonthlyContactCoverageRow(
            String monthKey,
            long missingBaselineClientCount,
            long eligibleClients,
            long contactedClients,
            long totalMeetings,
            long physicalUniqueClients,
            long phoneUniqueClients
    ) {
    }

    public record MonthlyBusinessCategoryRow(
            String monthKey,
            String category,
            long monthItemCount,
            long monthMissingCount,
            BigDecimal monthNonNullSum,
            long wtdItemCount,
            long wtdMissingCount,
            BigDecimal wtdNonNullSum,
            long ytdItemCount,
            long ytdMissingCount,
            BigDecimal ytdNonNullSum
    ) {
    }

    public record ConvertedLeadBucketRow(
            String monthKey,
            String sourceType,
            long monthCount,
            long weekCount,
            long thisMonthCount,
            long lastMonthCount,
            long unattributedCount
    ) {
    }

    public record MonthlyMeetingConductedRow(
            String monthKey,
            long distinctClientMeetings,
            long distinctLeadMeetings,
            long distinctCombinedMeetings
    ) {
    }

    public record DataAvailabilityBounds(
            LocalDate earliestClientCreatedDate,
            LocalDate earliestVerifiedBusinessDate
    ) {
    }

    public record DynamicClientCreatedRow(
            String bucketKey,
            long scopedClientCount,
            long missingOwnershipCount
    ) {
    }

    public record DynamicBusinessBucketRow(
            String bucketKey,
            String category,
            long itemCount,
            long missingCount,
            BigDecimal nonNullSum
    ) {
    }

    public record DynamicConvertedLeadBucketRow(
            String bucketKey,
            String sourceType,
            long count,
            long unattributedCount
    ) {
    }
}
