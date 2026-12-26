package com.blueant_crm_erp.client.dto.request;

import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CrmClientAssignRequest {

    private Long salesPersonId;

    private String salesPersonCode;

    private String salesPersonIdentifier;

    @Size(max = 20, message = "PAN number cannot exceed 20 characters.")
    private String panNumber;

    @Size(max = 100, message = "Investwell ID cannot exceed 100 characters.")
    private String investwellId;

    @Size(max = 1000, message = "Remarks cannot exceed 1000 characters.")
    private String remarks;
}
