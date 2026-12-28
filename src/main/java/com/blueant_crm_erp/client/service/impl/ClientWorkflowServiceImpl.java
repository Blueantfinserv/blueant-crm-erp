package com.blueant_crm_erp.client.service.impl;

import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientAssignmentHistory;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.event.ClientCreatedEvent;
import com.blueant_crm_erp.client.repository.ClientAssignmentHistoryRepository;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.client.service.ClientWorkflowService;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.UserRepository;
import com.blueant_crm_erp.util.date.DateTimeUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class ClientWorkflowServiceImpl implements ClientWorkflowService {

    private final ClientRepository clientRepository;
    private final ClientAssignmentHistoryRepository clientAssignmentHistoryRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock applicationClock;

    @Override
    public Client createClientFromLead(Lead lead, String panNumber, String currentUserEmail) {
        log.info("Creating client from lead: {}, by: {}", lead.getLeadCode(), currentUserEmail);

        if (clientRepository.findByLeadId(lead.getId()).isPresent()) {
            log.warn("Client already exists for lead: {}", lead.getLeadCode());
            return clientRepository.findByLeadId(lead.getId()).get();
        }

        User initialOwner = lead.getAssignedSalesPerson();
        LocalDate todayIst = DateTimeUtil.today(applicationClock);
        LocalDateTime nowIst = DateTimeUtil.now(applicationClock);

        Client client = Client.builder()
                .lead(lead)
                .clientCode("CLN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .clientStatus(ClientStatus.ACTIVE)
                .clientName(lead.getClientName())
                .mobileNumber(lead.getMobileNumber())
                .email(lead.getEmail())
                .panNumber(panNumber)
                .salesPerson(initialOwner)
                .clientSince(todayIst)
                .nextFollowupDate(todayIst.plusMonths(3))
                .build();

        Client savedClient = clientRepository.save(client);

        if (initialOwner != null) {
            User actor = resolveActorOrNull(currentUserEmail);
            ClientAssignmentHistory history = ClientAssignmentHistory.builder()
                    .client(savedClient)
                    .assignedFromUser(null)
                    .assignedToUser(initialOwner)
                    .assignedByUser(actor != null ? actor : initialOwner)
                    .assignmentDate(todayIst)
                    .assignedAt(nowIst)
                    .reason("LEAD_CONVERSION_INITIAL_ASSIGNMENT")
                    .build();
            clientAssignmentHistoryRepository.save(history);
        }

        eventPublisher.publishEvent(new ClientCreatedEvent(this, savedClient, "Client onboarded automatically.", currentUserEmail));

        return savedClient;
    }

    private User resolveActorOrNull(String identifier) {
        if (identifier == null || identifier.isBlank() || "system".equalsIgnoreCase(identifier.trim())) {
            return null;
        }
        String clean = identifier.trim();
        return userRepository.findByEmailIgnoreCaseAndDeletedFalse(clean)
                .orElseGet(() -> userRepository.findByEmployeeCodeIgnoreCaseAndDeletedFalse(clean).orElse(null));
    }
}
