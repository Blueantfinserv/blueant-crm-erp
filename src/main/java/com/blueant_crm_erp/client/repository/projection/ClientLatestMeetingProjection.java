package com.blueant_crm_erp.client.repository.projection;

import java.time.LocalDate;

public interface ClientLatestMeetingProjection {
    Long getClientId();
    LocalDate getMeetingDate();
    String getRemarks();
    LocalDate getNextPlanDate();
}
