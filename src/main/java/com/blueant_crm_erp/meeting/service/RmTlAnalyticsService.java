package com.blueant_crm_erp.meeting.service;

import com.blueant_crm_erp.meeting.dto.request.RmTlAnalyticsRequest;
import com.blueant_crm_erp.meeting.dto.response.RmTlAnalyticsResponse;

public interface RmTlAnalyticsService {

    RmTlAnalyticsResponse getAnalytics(RmTlAnalyticsRequest request);
}
