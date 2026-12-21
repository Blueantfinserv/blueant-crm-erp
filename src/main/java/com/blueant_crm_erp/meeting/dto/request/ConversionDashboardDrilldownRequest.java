package com.blueant_crm_erp.meeting.dto.request;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

/**
 * Filter request for Clients Made (Lead -> CONVERTED) drill-down list.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversionDashboardDrilldownRequest {

    @Size(max = 100, message = "Search keyword cannot exceed 100 characters.")
    private String keyword;

    private LocalDate fromDate;
    private LocalDate toDate;

    private Long smEmployeeId;

    @Size(max = 50, message = "SM employee IDs filter cannot exceed 50 items.")
    private List<Long> smEmployeeIds;

    private Long smTlEmployeeId;

    @Size(max = 50, message = "SM TL employee IDs filter cannot exceed 50 items.")
    private List<Long> smTlEmployeeIds;

    private Long rmEmployeeId;

    @Size(max = 50, message = "RM employee IDs filter cannot exceed 50 items.")
    private List<Long> rmEmployeeIds;

    private Long scEmployeeId;

    @Size(max = 50, message = "SC employee IDs filter cannot exceed 50 items.")
    private List<Long> scEmployeeIds;

    /**
     * Defaults to true for TL/Head team drill-down parity (SM-only attribution).
     * Set false to include caller's own conversions.
     */
    @Builder.Default
    private Boolean smOnly = Boolean.TRUE;
}
