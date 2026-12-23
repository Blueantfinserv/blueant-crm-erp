package com.blueant_crm_erp.meeting.dto.response;

import com.blueant_crm_erp.client.enums.ClientStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Client-wise verified business generated breakdown for RM_TL team performance.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ClientBusinessDetailItem {

    private Long clientId;
    private String clientCode;
    private String clientName;
    private String clientOrigin;
    private ClientStatus clientStatus;

    private Long assignedSalesPersonId;
    private String assignedSalesPersonCode;
    private String assignedSalesPersonName;
    private String assignedSalesPersonRole;

    private long verifiedBusinessMeetingsCount;
    private BigDecimal totalBusinessGenerated;
    private LocalDate lastBusinessDate;
}
