package com.blueant_crm_erp.meeting.dto.request;

import com.blueant_crm_erp.client.enums.ClientStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Paginated filter, search, and sort request for RM_TL Client Drill-down
 * ({@code POST /api/v1/meetings/dashboard/clients}).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RmTlClientDrilldownRequest {

    @Min(value = 0, message = "Page number must be zero or positive.")
    @Builder.Default
    private Integer page = 0;

    @Min(value = 1, message = "Page size must be between 1 and 100.")
    @Max(value = 100, message = "Page size must be between 1 and 100.")
    @Builder.Default
    private Integer size = 20;

    @Size(max = 100, message = "Search keyword cannot exceed 100 characters.")
    private String search;

    private Long rmId;

    private Long scId;

    private ClientStatus clientStatus;

    private String sortBy;

    private String sortDirection;
}
