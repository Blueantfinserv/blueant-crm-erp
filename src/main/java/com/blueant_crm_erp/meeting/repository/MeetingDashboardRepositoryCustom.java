package com.blueant_crm_erp.meeting.repository;

import com.blueant_crm_erp.meeting.dto.projection.EmployeeMeetingAggregateProjection;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;

import java.util.List;
import java.util.Set;

/**
 * Custom repository fragment for single-query grouped Prospect Meeting dashboard aggregations.
 */
public interface MeetingDashboardRepositoryCustom {

    List<EmployeeMeetingAggregateProjection> aggregateDashboardMetricsByEmployee(
            Set<Long> scopedEmployeeIds,
            MeetingDashboardRequest request
    );
}
