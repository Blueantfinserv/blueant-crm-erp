package com.blueant_crm_erp.meeting.dto.response;

import com.blueant_crm_erp.client.enums.ClientStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Read-only paginated client drill-down record for an RM_TL's authorized RM + SC hierarchy.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RmTlClientDrilldownItemResponse {

    private Long clientId;
    private String clientCode;
    private String clientName;
    private ClientStatus clientStatus;

    private Long currentRmId;
    private String currentRmName;

    private Long currentScId;
    private String currentScName;

    private LocalDate assignmentDate;
}
