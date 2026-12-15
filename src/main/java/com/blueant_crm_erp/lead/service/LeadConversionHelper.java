package com.blueant_crm_erp.lead.service;

import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.util.date.DateTimeUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;

/**
 * Shared, idempotent helper for capturing the first Lead -> CONVERTED
 * transition timestamp (Asia/Kolkata) and Sales Manager attribution without
 * overwriting existing or legacy conversion metadata.
 */
@Component
@RequiredArgsConstructor
public class LeadConversionHelper {

    private final Clock applicationClock;

    /**
     * Transitions the supplied locked {@link Lead} to {@link LeadStatus#CONVERTED}
     * (and optionally updates stage/remarks). Captures {@code convertedAt} and
     * {@code convertedSalesPerson} strictly on the FIRST transition into CONVERTED.
     */
    public void markConvertedIfFirstTransition(Lead lead, LeadStage nextStage, String remarks) {
        if (lead == null) {
            return;
        }
        boolean isFirstTransition = lead.getLeadStatus() != LeadStatus.CONVERTED && lead.getConvertedAt() == null;
        if (isFirstTransition) {
            lead.setConvertedAt(DateTimeUtil.now(applicationClock));
            lead.setConvertedSalesPerson(lead.getAssignedSalesPerson());
        }
        lead.setLeadStatus(LeadStatus.CONVERTED);
        if (nextStage != null) {
            lead.setLeadStage(nextStage);
        }
        if (remarks != null) {
            lead.setRemarks(remarks);
        }
    }
}
