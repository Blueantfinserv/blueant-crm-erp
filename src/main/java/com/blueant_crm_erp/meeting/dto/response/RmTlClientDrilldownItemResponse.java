package com.blueant_crm_erp.meeting.dto.response;

import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest.ContactRecencyFilter;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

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
    private String clientOrigin;

    private Long currentRmId;
    private String currentRmName;

    private Long currentScId;
    private String currentScName;

    private LocalDate clientSince;
    private LocalDate assignmentDate;
    private LocalDate lastConductedMeetingDate;
    private LocalDate nextFollowupDate;
    private Boolean neverMet;
    private BigDecimal verifiedBusinessAmount;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DirectoryMetadata {
        private ContactRecencyFilter appliedContactFilter;
        private Integer notMetWeeks;
        private LocalDate fromDate;
        private LocalDate toDate;
        private long eligibleContactClients;
        private long matchingClients;
        private List<MeetingMode> appliedMeetingModes;
    }
}
