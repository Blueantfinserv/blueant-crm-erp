package com.blueant_crm_erp.client.workflow;

import com.blueant_crm_erp.client.dto.request.CrmClientAssignRequest;
import com.blueant_crm_erp.client.dto.response.ClientResponse;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.client.service.CrmService;
import com.blueant_crm_erp.exception.client.ClientAlreadyExistsException;
import com.blueant_crm_erp.exception.common.BadRequestException;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class CrmClientAssignIdentityIntegrationTest {

    @Autowired
    private CrmService crmService;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private UserRepository userRepository;

    private User getAnyActiveUser() {
        return userRepository.findAll().stream()
                .filter(u -> !Boolean.TRUE.equals(u.getDeleted()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No active user found in test DB"));
    }

    private User getSecondActiveUser(Long firstUserId) {
        return userRepository.findAll().stream()
                .filter(u -> !Boolean.TRUE.equals(u.getDeleted()) && !u.getId().equals(firstUserId))
                .findFirst()
                .orElseGet(() -> userRepository.findById(firstUserId).orElseThrow());
    }

    private Client createUnassignedClient(String suffix, String pan, String investwellId) {
        Client client = Client.builder()
                .clientCode("TEST-ID-" + suffix)
                .clientStatus(ClientStatus.ACTIVE)
                .clientName("Identity Audit Client " + suffix)
                .mobileNumber("9876543210")
                .email("shared.identity@example.com")
                .dateOfBirth(LocalDate.of(1990, 5, 15))
                .panNumber(pan)
                .investwellId(investwellId)
                .salesPerson(null)
                .build();
        return clientRepository.saveAndFlush(client);
    }

    private String randomTag() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }

    private String randomPan() {
        String digits = String.format("%04d", (int) (Math.random() * 10000));
        char last = (char) ('A' + (int) (Math.random() * 26));
        return "ABCDE" + digits + last;
    }

    @Test
    @DisplayName("Initial assignment rejects missing PAN")
    void initialAssignmentRejectsMissingPan() {
        User rm = getAnyActiveUser();
        Client client = createUnassignedClient(randomTag(), null, null);

        CrmClientAssignRequest req = CrmClientAssignRequest.builder()
                .salesPersonId(rm.getId())
                .investwellId("IW-" + randomTag())
                .build();

        assertThatThrownBy(() -> crmService.assignClient(client.getClientCode(), req, "crm@test.com"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("PAN");
    }

    @Test
    @DisplayName("Initial assignment rejects blank PAN and invalid PAN format")
    void initialAssignmentRejectsBlankAndInvalidPan() {
        User rm = getAnyActiveUser();
        Client client = createUnassignedClient(randomTag(), null, null);

        CrmClientAssignRequest blankReq = CrmClientAssignRequest.builder()
                .salesPersonId(rm.getId())
                .panNumber("   ")
                .investwellId("IW-" + randomTag())
                .build();

        assertThatThrownBy(() -> crmService.assignClient(client.getClientCode(), blankReq, "crm@test.com"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("blank");

        CrmClientAssignRequest invalidReq = CrmClientAssignRequest.builder()
                .salesPersonId(rm.getId())
                .panNumber("NOT-A-PAN")
                .investwellId("IW-" + randomTag())
                .build();

        assertThatThrownBy(() -> crmService.assignClient(client.getClientCode(), invalidReq, "crm@test.com"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid PAN");
    }

    @Test
    @DisplayName("Initial assignment rejects missing and blank Investwell ID")
    void initialAssignmentRejectsMissingAndBlankInvestwellId() {
        User rm = getAnyActiveUser();
        Client client = createUnassignedClient(randomTag(), null, null);

        CrmClientAssignRequest missingReq = CrmClientAssignRequest.builder()
                .salesPersonId(rm.getId())
                .panNumber(randomPan())
                .build();

        assertThatThrownBy(() -> crmService.assignClient(client.getClientCode(), missingReq, "crm@test.com"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Investwell");

        CrmClientAssignRequest blankReq = CrmClientAssignRequest.builder()
                .salesPersonId(rm.getId())
                .panNumber(randomPan())
                .investwellId("   ")
                .build();

        assertThatThrownBy(() -> crmService.assignClient(client.getClientCode(), blankReq, "crm@test.com"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("blank");
    }

    @Test
    @DisplayName("Initial assignment rejects duplicate PAN (case-insensitive) with masked message")
    void initialAssignmentRejectsDuplicatePan() {
        User rm = getAnyActiveUser();
        String pan = randomPan();
        createUnassignedClient(randomTag(), pan, "IW-" + randomTag());
        Client target = createUnassignedClient(randomTag(), null, null);

        CrmClientAssignRequest req = CrmClientAssignRequest.builder()
                .salesPersonId(rm.getId())
                .panNumber("  " + pan.toLowerCase() + "  ")
                .investwellId("IW-" + randomTag())
                .build();

        assertThatThrownBy(() -> crmService.assignClient(target.getClientCode(), req, "crm@test.com"))
                .isInstanceOf(ClientAlreadyExistsException.class)
                .hasMessageNotContaining(pan);
    }

    @Test
    @DisplayName("Initial assignment rejects duplicate Investwell ID (case-insensitive)")
    void initialAssignmentRejectsDuplicateInvestwellId() {
        User rm = getAnyActiveUser();
        String iw = "IW-" + randomTag();
        createUnassignedClient(randomTag(), randomPan(), iw);
        Client target = createUnassignedClient(randomTag(), null, null);

        CrmClientAssignRequest req = CrmClientAssignRequest.builder()
                .salesPersonId(rm.getId())
                .panNumber(randomPan())
                .investwellId("  " + iw.toLowerCase() + "  ")
                .build();

        assertThatThrownBy(() -> crmService.assignClient(target.getClientCode(), req, "crm@test.com"))
                .isInstanceOf(ClientAlreadyExistsException.class)
                .hasMessageContaining("Investwell");
    }

    @Test
    @DisplayName("Initial assignment accepts valid unique normalized identifiers and preserves id & clientCode")
    void initialAssignmentAcceptsValidNormalizedUniqueIdentifiers() {
        User rm = getAnyActiveUser();
        Client client = createUnassignedClient(randomTag(), null, null);
        Long originalId = client.getId();
        String originalCode = client.getClientCode();
        String pan = randomPan();
        String iw = "IW-" + randomTag();

        CrmClientAssignRequest req = CrmClientAssignRequest.builder()
                .salesPersonId(rm.getId())
                .panNumber("  " + pan.toLowerCase() + " ")
                .investwellId("  " + iw.toLowerCase() + "  ")
                .build();

        ClientResponse response = crmService.assignClient(originalCode, req, "crm@test.com");

        assertThat(response.getId()).isEqualTo(originalId);
        assertThat(response.getClientCode()).isEqualTo(originalCode);
        assertThat(response.getSalesPersonId()).isEqualTo(rm.getId());
        assertThat(response.getPanNumber()).isEqualTo(pan);
        assertThat(response.getInvestwellId()).isEqualTo(iw);

        Client reloaded = clientRepository.findById(originalId).orElseThrow();
        assertThat(reloaded.getPanNumber()).isEqualTo(pan);
        assertThat(reloaded.getInvestwellId()).isEqualTo(iw);
    }

    @Test
    @DisplayName("Initial assignment accepts same Client's unchanged identifiers (both omitted and re-sent)")
    void initialAssignmentAcceptsSameClientUnchangedIdentifiers() {
        User rm = getAnyActiveUser();
        String pan = randomPan();
        String iw = "IW-" + randomTag();
        Client client = createUnassignedClient(randomTag(), pan, iw);

        // Omit both fields -> reuses persisted identifiers
        CrmClientAssignRequest omitReq = CrmClientAssignRequest.builder()
                .salesPersonId(rm.getId())
                .build();

        ClientResponse resp = crmService.assignClient(client.getClientCode(), omitReq, "crm@test.com");
        assertThat(resp.getId()).isEqualTo(client.getId());
        assertThat(resp.getClientCode()).isEqualTo(client.getClientCode());
        assertThat(resp.getPanNumber()).isEqualTo(pan);
        assertThat(resp.getInvestwellId()).isEqualTo(iw);
        assertThat(resp.getSalesPersonId()).isEqualTo(rm.getId());

        // Second unassigned client re-sending its own existing identifiers in lowercase
        String pan2 = randomPan();
        String iw2 = "IW-" + randomTag();
        Client client2 = createUnassignedClient(randomTag(), pan2, iw2);
        CrmClientAssignRequest resendReq = CrmClientAssignRequest.builder()
                .salesPersonId(rm.getId())
                .panNumber(pan2.toLowerCase())
                .investwellId(iw2.toLowerCase())
                .build();

        ClientResponse resp2 = crmService.assignClient(client2.getClientCode(), resendReq, "crm@test.com");
        assertThat(resp2.getPanNumber()).isEqualTo(pan2);
        assertThat(resp2.getInvestwellId()).isEqualTo(iw2);
    }

    @Test
    @DisplayName("Reassignment succeeds without re-entering PAN/Investwell and preserves identity fields")
    void reassignmentWorksWithoutIdentifiersAndPreservesIdentity() {
        User rm1 = getAnyActiveUser();
        User rm2 = getSecondActiveUser(rm1.getId());
        String pan = randomPan();
        String iw = "IW-" + randomTag();
        Client client = createUnassignedClient(randomTag(), pan, iw);
        client.setSalesPerson(rm1);
        client.setCreatedBySalesPerson(rm1);
        clientRepository.saveAndFlush(client);

        CrmClientAssignRequest reassignReq = CrmClientAssignRequest.builder()
                .salesPersonId(rm2.getId())
                .remarks("Ordinary reassignment")
                .build();

        ClientResponse resp = crmService.assignClient(client.getClientCode(), reassignReq, "crm@test.com");
        assertThat(resp.getId()).isEqualTo(client.getId());
        assertThat(resp.getClientCode()).isEqualTo(client.getClientCode());
        assertThat(resp.getPanNumber()).isEqualTo(pan);
        assertThat(resp.getInvestwellId()).isEqualTo(iw);
        assertThat(resp.getSalesPersonId()).isEqualTo(rm2.getId());
        assertThat(resp.getCreatedBySalesPersonId()).isEqualTo(rm1.getId());
    }

    @Test
    @DisplayName("Legacy pre-assigned Client with NULL identifiers remains reassignable without errors")
    void legacyPreAssignedClientWithNullIdentifiersReassignable() {
        User rm1 = getAnyActiveUser();
        User rm2 = getSecondActiveUser(rm1.getId());
        Client legacy = createUnassignedClient(randomTag(), null, null);
        legacy.setSalesPerson(rm1);
        clientRepository.saveAndFlush(legacy);

        CrmClientAssignRequest reassignReq = CrmClientAssignRequest.builder()
                .salesPersonId(rm2.getId())
                .build();

        ClientResponse resp = crmService.assignClient(legacy.getClientCode(), reassignReq, "crm@test.com");
        assertThat(resp.getId()).isEqualTo(legacy.getId());
        assertThat(resp.getClientCode()).isEqualTo(legacy.getClientCode());
        assertThat(resp.getPanNumber()).isNull();
        assertThat(resp.getInvestwellId()).isNull();
        assertThat(resp.getSalesPersonId()).isEqualTo(rm2.getId());
    }

    @Test
    @DisplayName("Database UNIQUE constraints block direct duplicate PAN/Investwell while allowing multiple NULLs and duplicate mobile/email/DOB")
    void databaseConstraintsEnforceUniquenessAndAllowNullsAndNonUniqueFields() {
        // Multiple NULLs + duplicate mobile/email/name/DOB allowed
        Client cNull1 = createUnassignedClient(randomTag(), null, null);
        Client cNull2 = createUnassignedClient(randomTag(), null, null);
        assertThat(cNull1.getId()).isNotEqualTo(cNull2.getId());

        // Duplicate PAN rejected by DB constraint even bypassing service
        String pan = randomPan();
        createUnassignedClient(randomTag(), pan, null);
        assertThatThrownBy(() -> createUnassignedClient(randomTag(), pan, null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Database UNIQUE constraint blocks direct duplicate Investwell ID")
    void databaseConstraintBlocksDuplicateInvestwellId() {
        String iw = "IW-" + randomTag();
        createUnassignedClient(randomTag(), null, iw);
        assertThatThrownBy(() -> createUnassignedClient(randomTag(), null, iw))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
