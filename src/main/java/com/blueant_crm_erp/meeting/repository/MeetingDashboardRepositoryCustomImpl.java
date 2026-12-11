package com.blueant_crm_erp.meeting.repository;

import com.blueant_crm_erp.meeting.dto.projection.EmployeeMeetingAggregateProjection;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.specification.MeetingSearchSpecification;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
import com.blueant_crm_erp.util.meeting.MeetingSearchCriteriaHelper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;

/**
 * Executes a single grouped SQL aggregation across Prospect Meetings and optional
 * 1-to-1 MeetingVerification rows to compute dashboard metrics without N+1 queries.
 */
@Repository
public class MeetingDashboardRepositoryCustomImpl implements MeetingDashboardRepositoryCustom {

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

    private Expression<Long> sumWhen(CriteriaBuilder cb, Predicate condition) {
        return cb.coalesce(
                cb.sum(cb.<Long>selectCase().when(condition, 1L).otherwise(0L)),
                0L
        );
    }
}
