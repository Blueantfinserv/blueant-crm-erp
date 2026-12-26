package com.blueant_crm_erp.meeting.dto.request;

import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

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

    @Schema(description = "Optional client origin filter separating newly registered CRM clients "
            + "(lead_id IS NULL) from lead-converted clients (lead_id IS NOT NULL).")
    private ClientOriginFilter clientOrigin;

    @Schema(description = "Optional contact-recency filter. When notMetWeeks is supplied without "
            + "contactFilter, defaults to NOT_MET.")
    private ContactRecencyFilter contactFilter;

    @Schema(description = "Configurable rolling contact-recency threshold in weeks (1..104, e.g. 4, 8, 12, 16). "
            + "When provided without contactFilter, filters ACTIVE clients not met within [today - ((weeks * 7) - 1) .. today].",
            example = "8")
    @Min(value = 1, message = "Not-met weeks threshold must be at least 1.")
    @Max(value = 104, message = "Not-met weeks threshold cannot exceed 104.")
    private Integer notMetWeeks;

    @Size(max = 10, message = "Meeting modes filter cannot exceed 10 items.")
    @Schema(description = "Optional Client Meeting mode filter applied to contact-recency evaluations "
            + "(PHYSICAL, ONLINE, PHONE). Empty/null includes all conducted meeting modes.")
    private List<MeetingMode> meetingModes;

    @Schema(description = "Optional inclusive start date for client registration/onboarding date "
            + "(COALESCE(client_since, assignment_date, DATE(created_at))).")
    private LocalDate registeredFromDate;

    @Schema(description = "Optional inclusive end date for client registration/onboarding date "
            + "(COALESCE(client_since, assignment_date, DATE(created_at))).")
    private LocalDate registeredToDate;

    private String sortBy;

    private String sortDirection;

    public enum ClientOriginFilter {
        ALL,
        CRM_ASSIGNED,
        LEAD_CONVERTED
    }

    public enum ContactRecencyFilter {
        ALL,
        NOT_MET,
        MET_LAST_WEEK,
        MET_LAST_2M,
        NOT_MET_LAST_2M
    }
}
