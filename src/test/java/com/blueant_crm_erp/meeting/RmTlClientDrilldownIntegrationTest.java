package com.blueant_crm_erp.meeting;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.lead.enums.DuplicateLeadStatus;
import com.blueant_crm_erp.lead.enums.LeadPriority;
import com.blueant_crm_erp.lead.enums.LeadSource;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.lead.enums.LeadType;
import com.blueant_crm_erp.lead.repository.LeadRepository;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.role.repository.RoleRepository;
import com.blueant_crm_erp.user.entity.Department;
import com.blueant_crm_erp.user.entity.Designation;
import com.blueant_crm_erp.user.entity.Team;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.DepartmentRepository;
import com.blueant_crm_erp.user.repository.DesignationRepository;
import com.blueant_crm_erp.user.repository.TeamRepository;
import com.blueant_crm_erp.user.repository.UserRepository;
import com.blueant_crm_erp.util.date.DateTimeUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@DisplayName("RM_TL Paginated Client Drill-down Integration Tests")
class RmTlClientDrilldownIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private Clock applicationClock;
    @Autowired private DataSource dataSource;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @PersistenceContext private EntityManager entityManager;

    @Autowired private UserDetailsService customUserDetailsService;
    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DesignationRepository designationRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private LeadRepository leadRepository;
    @Autowired private ClientRepository clientRepository;

    private String tag;
    private LocalDate today;
    private Department salesDept;
    private Team defaultTeam;

    private User rmTl1;
    private User rmTl2;
    private User rmTlEmpty;
    private User rm1;
    private User rm2;
    private User sc1;
    private User rm3;
    private User sc3;
    private User rmInactive;
    private User scDisabled;
    private User rmDeleted;
    private User smTl1;
    private User sm1;
    private User bhUser;

    private Client rm1ActiveCrm;
    private Client rm1InactiveConv;
    private Client rm2SuspendedCrm;
    private Client sc1ActiveCrmNullAssign;
    private Client sc1ActiveConv;

    private long seq = 0L;

    @BeforeEach
    void setUp() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            String catalog = conn.getCatalog();
            if (catalog == null || (!"blueant_crm_test".equalsIgnoreCase(catalog)
                    && !"blueant_crm_test_isolated".equalsIgnoreCase(catalog))) {
                throw new IllegalStateException("SAFETY ABORT: Expected blueant_crm_test* but connected to " + catalog);
            }
        }

        tag = "RMCD" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        today = DateTimeUtil.today(applicationClock);

        salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES).orElseThrow();
        defaultTeam = teamRepository.findByTeamCodeIgnoreCase(BootstrapConstants.TEAM_ST1)
                .orElseGet(() -> teamRepository.findAll().stream().findFirst().orElseThrow());

        Designation desigTl = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_TL).orElseThrow();
        Designation desigRm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_RM).orElseThrow();
        Designation desigSc = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SC).orElseThrow();
        Designation desigSm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SM).orElseThrow();
        Designation desigBh = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_BH).orElseThrow();

        Role rmTlRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RM_TL).orElseThrow();
        Role rmRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER).orElseThrow();
        Role scRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_COORDINATOR).orElseThrow();
        Role smRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_MANAGER).orElseThrow();
        Role smTlRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SM_TL).orElseThrow();
        Role bhRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_BUSINESS_HEAD).orElseThrow();

        bhUser = createUser("BH", bhRole, desigBh, null, Status.ACTIVE, true, false);
        rmTl1 = createUser("RMTL1", rmTlRole, desigTl, bhUser, Status.ACTIVE, true, false);
        rmTl2 = createUser("RMTL2", rmTlRole, desigTl, bhUser, Status.ACTIVE, true, false);
        rmTlEmpty = createUser("RMTLE", rmTlRole, desigTl, bhUser, Status.ACTIVE, true, false);

        rm1 = createUser("RM1", rmRole, desigRm, rmTl1, Status.ACTIVE, true, false);
        rm2 = createUser("RM2", rmRole, desigRm, rmTl1, Status.ACTIVE, true, false);
        sc1 = createUser("SC1", scRole, desigSc, rmTl1, Status.ACTIVE, true, false);

        rmInactive = createUser("RMINACT", rmRole, desigRm, rmTl1, Status.INACTIVE, true, false);
        scDisabled = createUser("SCDIS", scRole, desigSc, rmTl1, Status.ACTIVE, false, false);
        rmDeleted = createUser("RMDEL", rmRole, desigRm, rmTl1, Status.ACTIVE, true, true);

        rm3 = createUser("RM3", rmRole, desigRm, rmTl2, Status.ACTIVE, true, false);
        sc3 = createUser("SC3", scRole, desigSc, rmTl2, Status.ACTIVE, true, false);

        smTl1 = createUser("SMTL1", smTlRole, desigTl, null, Status.ACTIVE, true, false);
        sm1 = createUser("SM1", smRole, desigSm, smTl1, Status.ACTIVE, true, false);

        seedClients();
        entityManager.flush();
        entityManager.clear();
    }

    private User createUser(
            String prefix,
            Role role,
            Designation desig,
            User manager,
            Status status,
            boolean enabled,
            boolean deleted) {
        seq++;
        String empCode = prefix + "_" + tag;
        return userRepository.save(User.builder()
                .employeeCode(empCode)
                .firstName(prefix)
                .lastName("Tester" + seq)
                .email(empCode.toLowerCase() + "@test.local")
                .mobileNumber("8" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .password(passwordEncoder.encode("Test@1234"))
                .status(status)
                .accountEnabled(enabled)
                .accountLocked(false)
                .credentialsNonExpired(true)
                .failedLoginAttempts(0)
                .role(role)
                .designation(desig)
                .department(salesDept)
                .team(defaultTeam)
                .reportingManager(manager)
                .gender(Gender.MALE)
                .deleted(deleted)
                .build());
    }

    private Lead createConvertedLead(User owner) {
        seq++;
        return leadRepository.save(Lead.builder()
                .leadCode("LDRCD-" + tag + "-" + seq)
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName("Lead_" + tag + "_" + seq)
                .mobileNumber("7" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .location("Mumbai")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(LeadStatus.CONVERTED)
                .leadStage(LeadStage.CLIENT_ONBOARDED)
                .assignedSalesPerson(owner)
                .assignmentDate(today.minusDays(10))
                .assignedAt(today.minusDays(10).atTime(9, 0))
                .convertedAt(today.minusDays(5).atTime(14, 0))
                .convertedSalesPerson(owner)
                .build());
    }

    private Client createClient(
            String codeSuffix,
            String clientName,
            Lead lead,
            User ownerSalesPerson,
            User bogusRelationshipManager,
            ClientStatus status,
            LocalDate assignmentDate,
            boolean deleted) {
        seq++;
        return clientRepository.save(Client.builder()
                .clientCode("CLNCD-" + tag + "-" + codeSuffix)
                .clientName(clientName)
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .email("cd" + seq + "@test.local")
                .location("Pune")
                .lead(lead)
                .clientStatus(status)
                .salesPerson(ownerSalesPerson)
                .createdBySalesPerson(ownerSalesPerson)
                .relationshipManager(bogusRelationshipManager)
                .assignmentDate(assignmentDate)
                .assignedAt(assignmentDate != null ? assignmentDate.atTime(10, 0) : null)
                .clientSince(today)
                .deleted(deleted)
                .build());
    }

    private void seedClients() {
        // 5 authorized RM + SC clients under rmTl1 (mix of NULL lead_id & converted, RM & SC owners, nullable assignmentDate):
        rm1ActiveCrm = createClient("A1", "Alpha_One_" + tag, null, rm1, rmTl1,
                ClientStatus.ACTIVE, today.minusDays(3), false);
        rm1InactiveConv = createClient("B2", "Beta_Two_" + tag, createConvertedLead(sm1), rm1, rm3,
                ClientStatus.INACTIVE, today.minusDays(1), false);
        rm2SuspendedCrm = createClient("C3", "Charlie_Three_" + tag, null, rm2, null,
                ClientStatus.SUSPENDED, today.minusDays(5), false);
        sc1ActiveCrmNullAssign = createClient("D4", "Delta_Four_" + tag, null, sc1, null,
                ClientStatus.ACTIVE, null, false);
        sc1ActiveConv = createClient("E5", "Echo_Five_" + tag, createConvertedLead(sc1), sc1, null,
                ClientStatus.ACTIVE, today, false);

        // Exclusions:
        // 1. RM_TL personal client
        createClient("OWN_EXCL", "RmTl_Own_" + tag, null, rmTl1, null, ClientStatus.ACTIVE, today, false);
        // 2. Soft-deleted client under in-scope RM1
        createClient("DEL_EXCL", "Deleted_Client_" + tag, null, rm1, null, ClientStatus.ACTIVE, today, true);
        // 3. Cross-hierarchy client under rmTl2 -> rm3 & sc3
        createClient("OTHER_RM3", "Other_Rm3_" + tag, null, rm3, null, ClientStatus.ACTIVE, today, false);
        createClient("OTHER_SC3", "Other_Sc3_" + tag, null, sc3, null, ClientStatus.ACTIVE, today, false);
        // 4. Inactive, disabled, and deleted reps under rmTl1
        createClient("INACT_REP", "Inact_Rep_" + tag, null, rmInactive, null, ClientStatus.ACTIVE, today, false);
        createClient("DIS_REP", "Dis_Rep_" + tag, null, scDisabled, null, ClientStatus.ACTIVE, today, false);
        createClient("DEL_REP", "Del_Rep_" + tag, null, rmDeleted, null, ClientStatus.ACTIVE, today, false);
    }

    private UserDetails principal(User u) {
        return customUserDetailsService.loadUserByUsername(u.getEmployeeCode());
    }

    @Test
    @DisplayName("1. RM_TL client listing returns only authorized RM+SC clients (including NULL lead_id), excludes RM_TL personal & soft-deleted clients, and reconciles with /summary")
    void test01_authorizedListingExclusionsAndSummaryReconciliation() throws Exception {
        MvcResult summaryRes = mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.totalClients").value(5))
                .andReturn();
        long summaryTotalClients = objectMapper.readTree(summaryRes.getResponse().getContentAsString())
                .path("data").path("executiveSummary").path("totalClients").asLong();

        MvcResult res = mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(summaryTotalClients))
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.totalPages").value(1))
                .andExpect(jsonPath("$.data.pageNumber").value(0))
                .andExpect(jsonPath("$.data.pageSize").value(20))
                .andExpect(jsonPath("$.data.first").value(true))
                .andExpect(jsonPath("$.data.last").value(true))
                .andExpect(jsonPath("$.data.content.length()").value(5))
                .andReturn();

        JsonNode content = objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("content");
        Set<Long> returnedIds = new LinkedHashSet<>();
        for (JsonNode item : content) {
            long cid = item.path("clientId").asLong();
            returnedIds.add(cid);
            if (cid == rm1ActiveCrm.getId()) {
                assertThat(item.path("clientName").asText()).isEqualTo(rm1ActiveCrm.getClientName());
                assertThat(item.path("clientStatus").asText()).isEqualTo("ACTIVE");
                assertThat(item.path("currentRmId").asLong()).isEqualTo(rm1.getId());
                assertThat(item.path("currentRmName").asText()).isEqualTo(rm1.getFullName());
                assertThat(item.path("currentScId").isNull()).isTrue();
                assertThat(item.path("currentScName").isNull()).isTrue();
                assertThat(item.path("assignmentDate").asText()).isEqualTo(today.minusDays(3).toString());
            } else if (cid == sc1ActiveCrmNullAssign.getId()) {
                assertThat(item.path("currentRmId").isNull()).isTrue();
                assertThat(item.path("currentRmName").isNull()).isTrue();
                assertThat(item.path("currentScId").asLong()).isEqualTo(sc1.getId());
                assertThat(item.path("currentScName").asText()).isEqualTo(sc1.getFullName());
                assertThat(item.path("assignmentDate").isNull()).isTrue();
            }
        }
        assertThat(returnedIds).containsExactlyInAnyOrder(
                rm1ActiveCrm.getId(),
                rm1InactiveConv.getId(),
                rm2SuspendedCrm.getId(),
                sc1ActiveCrmNullAssign.getId(),
                sc1ActiveConv.getId()
        );
    }

    @Test
    @DisplayName("2. RM filter, SC filter, combined RM+SC filter, clientStatus filter, and search by clientId/clientCode/clientName")
    void test02_filtersAndSearch() throws Exception {
        // RM1 filter -> 2 clients owned by rm1
        RmTlClientDrilldownRequest rm1Only = RmTlClientDrilldownRequest.builder().rmId(rm1.getId()).build();
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rm1Only)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].currentRmId").value(rm1.getId()))
                .andExpect(jsonPath("$.data.content[1].currentRmId").value(rm1.getId()));

        // SC1 filter -> 2 clients owned by sc1
        RmTlClientDrilldownRequest sc1Only = RmTlClientDrilldownRequest.builder().scId(sc1.getId()).build();
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sc1Only)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].currentScId").value(sc1.getId()))
                .andExpect(jsonPath("$.data.content[1].currentScId").value(sc1.getId()));

        // Combined RM2 + SC1 filter -> 3 clients (1 under rm2 + 2 under sc1)
        RmTlClientDrilldownRequest rm2AndSc1 = RmTlClientDrilldownRequest.builder()
                .rmId(rm2.getId()).scId(sc1.getId()).build();
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rm2AndSc1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3));

        // clientStatus = SUSPENDED -> rm2SuspendedCrm only
        RmTlClientDrilldownRequest statusFilter = RmTlClientDrilldownRequest.builder()
                .clientStatus(ClientStatus.SUSPENDED).build();
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusFilter)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].clientId").value(rm2SuspendedCrm.getId()));

        // Search by numeric clientId
        RmTlClientDrilldownRequest byNumericId = RmTlClientDrilldownRequest.builder()
                .search(rm2SuspendedCrm.getId().toString()).build();
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(byNumericId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].clientId").value(rm2SuspendedCrm.getId()));

        // Search by business clientCode
        RmTlClientDrilldownRequest byClientCode = RmTlClientDrilldownRequest.builder()
                .search("CLNCD-" + tag + "-D4").build();
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(byClientCode)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].clientId").value(sc1ActiveCrmNullAssign.getId()));

        // Search by case-insensitive clientName substring
        RmTlClientDrilldownRequest byName = RmTlClientDrilldownRequest.builder()
                .search("alpha_one").build();
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(byName)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].clientId").value(rm1ActiveCrm.getId()));
    }

    @Test
    @DisplayName("3. Pagination total accuracy across pages, stable sorting, and input validation")
    void test03_paginationSortingAndValidation() throws Exception {
        List<Long> pagedIds = new ArrayList<>();

        // Page 0 of size 2 sorted by clientName ASC -> Alpha, Beta
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":0,\"size\":2,\"sortBy\":\"clientName\",\"sortDirection\":\"ASC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.pageNumber").value(0))
                .andExpect(jsonPath("$.data.pageSize").value(2))
                .andExpect(jsonPath("$.data.first").value(true))
                .andExpect(jsonPath("$.data.last").value(false))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andExpect(jsonPath("$.data.content[0].clientId").value(rm1ActiveCrm.getId()))
                .andExpect(jsonPath("$.data.content[1].clientId").value(rm1InactiveConv.getId()))
                .andDo(r -> {
                    for (JsonNode n : objectMapper.readTree(r.getResponse().getContentAsString()).path("data").path("content")) {
                        pagedIds.add(n.path("clientId").asLong());
                    }
                });

        // Page 1 of size 2 sorted by clientName ASC -> Charlie, Delta
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":1,\"size\":2,\"sortBy\":\"clientName\",\"sortDirection\":\"ASC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.pageNumber").value(1))
                .andExpect(jsonPath("$.data.first").value(false))
                .andExpect(jsonPath("$.data.last").value(false))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andExpect(jsonPath("$.data.content[0].clientId").value(rm2SuspendedCrm.getId()))
                .andExpect(jsonPath("$.data.content[1].clientId").value(sc1ActiveCrmNullAssign.getId()))
                .andDo(r -> {
                    for (JsonNode n : objectMapper.readTree(r.getResponse().getContentAsString()).path("data").path("content")) {
                        pagedIds.add(n.path("clientId").asLong());
                    }
                });

        // Page 2 of size 2 sorted by clientName ASC -> Echo (1 item, last = true)
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":2,\"size\":2,\"sortBy\":\"clientName\",\"sortDirection\":\"ASC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.pageNumber").value(2))
                .andExpect(jsonPath("$.data.first").value(false))
                .andExpect(jsonPath("$.data.last").value(true))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].clientId").value(sc1ActiveConv.getId()))
                .andDo(r -> {
                    for (JsonNode n : objectMapper.readTree(r.getResponse().getContentAsString()).path("data").path("content")) {
                        pagedIds.add(n.path("clientId").asLong());
                    }
                });

        assertThat(pagedIds).hasSize(5);
        assertThat(new LinkedHashSet<>(pagedIds)).hasSize(5);

        // Sort by assignmentDate ASC places oldest non-null first and NULL assignmentDate last
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":0,\"size\":5,\"sortBy\":\"assignmentDate\",\"sortDirection\":\"ASC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].clientId").value(rm2SuspendedCrm.getId()))
                .andExpect(jsonPath("$.data.content[4].clientId").value(sc1ActiveCrmNullAssign.getId()));

        // Invalid sortBy, sortDirection, page, and size rejected with 400 Bad Request
        for (String invalidBody : List.of(
                "{\"sortBy\":\"id; DROP TABLE clients\"}",
                "{\"sortBy\":\"salesPerson.id\"}",
                "{\"sortDirection\":\"SIDEWAYS\"}",
                "{\"page\":-1}",
                "{\"size\":0}",
                "{\"size\":101}",
                "{\"clientStatus\":\"UNKNOWN\"}"
        )) {
            mockMvc.perform(post("/v1/meetings/dashboard/clients")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidBody))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("4. Strict authorization: only RM_TL allowed; cross-hierarchy rmId/scId rejected; empty results handled cleanly; bounded SQL queries")
    void test04_authorizationEmptyResultsAndQueryCount() throws Exception {
        // Non-RM_TL roles MUST get 403 Forbidden
        for (User nonRmTl : List.of(rm1, sc1, sm1, smTl1, bhUser)) {
            mockMvc.perform(post("/v1/meetings/dashboard/clients")
                            .with(user(principal(nonRmTl)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isForbidden());
        }

        // Cross-hierarchy and role-mismatched RM/SC filters rejected with 403 Forbidden
        for (RmTlClientDrilldownRequest forbidden : List.of(
                RmTlClientDrilldownRequest.builder().rmId(rm3.getId()).build(),
                RmTlClientDrilldownRequest.builder().scId(sc3.getId()).build(),
                RmTlClientDrilldownRequest.builder().rmId(sc1.getId()).build(),
                RmTlClientDrilldownRequest.builder().scId(rm1.getId()).build(),
                RmTlClientDrilldownRequest.builder().rmId(rmInactive.getId()).build(),
                RmTlClientDrilldownRequest.builder().scId(scDisabled.getId()).build(),
                RmTlClientDrilldownRequest.builder().rmId(rmDeleted.getId()).build()
        )) {
            mockMvc.perform(post("/v1/meetings/dashboard/clients")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(forbidden)))
                    .andExpect(status().isForbidden());
        }

        // Empty result for non-matching search
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"search\":\"NO_MATCH_99999\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.totalPages").value(0))
                .andExpect(jsonPath("$.data.empty").value(true))
                .andExpect(jsonPath("$.data.first").value(true))
                .andExpect(jsonPath("$.data.last").value(true))
                .andExpect(jsonPath("$.data.content").isEmpty());

        // Empty result for RM_TL with 0 direct RM/SC reportees
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTlEmpty)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.content").isEmpty());

        // Query count verification (zero N+1 / zero collection fetch)
        UserDetails tlPrincipal = principal(rmTl1);
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(tlPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":0,\"size\":2}"))
                .andExpect(status().isOk());
        assertThat(stats.getCollectionFetchCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(5L);
    }

    @Test
    @DisplayName("5. SC-owned clients, role-specific currentRmName/currentScName sorting, null body, SQL wildcard escaping, and boundary checks")
    void test05_scOwnedClientsRoleSpecificRmScNameSortingWildcardAndBounds() throws Exception {
        Role rmRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER).orElseThrow();
        Role scRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_COORDINATOR).orElseThrow();
        Designation desigRm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_RM).orElseThrow();
        Designation desigSc = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SC).orElseThrow();

        User aaronSc = userRepository.save(User.builder()
                .employeeCode("AARONSC_" + tag)
                .firstName("Aaron")
                .lastName("ScUser")
                .email(("aaronsc_" + tag + "@test.local").toLowerCase())
                .mobileNumber("8" + String.format("%09d", (System.nanoTime() + 91) % 1000000000L))
                .password(passwordEncoder.encode("Test@1234"))
                .status(Status.ACTIVE)
                .accountEnabled(true)
                .accountLocked(false)
                .credentialsNonExpired(true)
                .failedLoginAttempts(0)
                .role(scRole)
                .designation(desigSc)
                .department(salesDept)
                .team(defaultTeam)
                .reportingManager(rmTl1)
                .gender(Gender.MALE)
                .deleted(false)
                .build());

        User zetaRm = userRepository.save(User.builder()
                .employeeCode("ZETARM_" + tag)
                .firstName("Zeta")
                .lastName("RmUser")
                .email(("zetarm_" + tag + "@test.local").toLowerCase())
                .mobileNumber("8" + String.format("%09d", (System.nanoTime() + 92) % 1000000000L))
                .password(passwordEncoder.encode("Test@1234"))
                .status(Status.ACTIVE)
                .accountEnabled(true)
                .accountLocked(false)
                .credentialsNonExpired(true)
                .failedLoginAttempts(0)
                .role(rmRole)
                .designation(desigRm)
                .department(salesDept)
                .team(defaultTeam)
                .reportingManager(rmTl1)
                .gender(Gender.MALE)
                .deleted(false)
                .build());

        Client aaronScClient = createClient(
                "SC_W1", "Wild_100%_Name_" + tag, null, aaronSc, rm1, ClientStatus.ACTIVE, today, false);
        Client zetaRmClient = createClient(
                "RM_Z1", "Normal_Zeta_" + tag, null, zetaRm, null, ClientStatus.ACTIVE, today, false);
        entityManager.flush();
        entityManager.clear();

        // 1. Completely empty HTTP body (null request) works with defaults
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(7));

        // 2. Role-specific currentRmName ASC puts all 4 RM clients (RM1..Zeta) before SC clients (null currentRmName last)
        MvcResult rmAscRes = mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":0,\"size\":10,\"sortBy\":\"currentRmName\",\"sortDirection\":\"ASC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(7))
                .andReturn();
        JsonNode rmAsc = objectMapper.readTree(rmAscRes.getResponse().getContentAsString()).path("data").path("content");
        for (int i = 0; i < 4; i++) {
            assertThat(rmAsc.get(i).path("currentRmName").isNull()).isFalse();
            assertThat(rmAsc.get(i).path("currentScName").isNull()).isTrue();
        }
        assertThat(rmAsc.get(3).path("clientId").asLong()).isEqualTo(zetaRmClient.getId());
        assertThat(rmAsc.get(3).path("currentRmName").asText()).isEqualTo("Zeta RmUser");
        for (int i = 4; i < 7; i++) {
            assertThat(rmAsc.get(i).path("currentRmName").isNull()).isTrue();
            assertThat(rmAsc.get(i).path("currentScName").isNull()).isFalse();
        }

        // 3. Role-specific currentRmName DESC puts Zeta RmUser first, SC clients still last (nulls last)
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":0,\"size\":10,\"sortBy\":\"currentRmName\",\"sortDirection\":\"DESC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].clientId").value(zetaRmClient.getId()))
                .andExpect(jsonPath("$.data.content[0].currentRmName").value("Zeta RmUser"))
                .andExpect(jsonPath("$.data.content[4].currentRmName").doesNotExist());

        // 4. Role-specific currentScName ASC puts all 3 SC clients (Aaron before SC1) before RM clients (null currentScName last)
        MvcResult scAscRes = mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":0,\"size\":10,\"sortBy\":\"currentScName\",\"sortDirection\":\"ASC\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode scAsc = objectMapper.readTree(scAscRes.getResponse().getContentAsString()).path("data").path("content");
        assertThat(scAsc.get(0).path("clientId").asLong()).isEqualTo(aaronScClient.getId());
        assertThat(scAsc.get(0).path("currentScId").asLong()).isEqualTo(aaronSc.getId());
        assertThat(scAsc.get(0).path("currentScName").asText()).isEqualTo("Aaron ScUser");
        assertThat(scAsc.get(0).path("currentRmId").isNull()).isTrue();
        assertThat(scAsc.get(0).path("currentRmName").isNull()).isTrue();
        for (int i = 0; i < 3; i++) {
            assertThat(scAsc.get(i).path("currentScName").isNull()).isFalse();
        }
        for (int i = 3; i < 7; i++) {
            assertThat(scAsc.get(i).path("currentScName").isNull()).isTrue();
        }

        // 5. Role-specific currentScName DESC puts SC1 before Aaron, RM clients still last
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":0,\"size\":10,\"sortBy\":\"currentScName\",\"sortDirection\":\"DESC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[2].clientId").value(aaronScClient.getId()))
                .andExpect(jsonPath("$.data.content[3].currentScName").doesNotExist());

        // 6. SQL wildcard escaping: % and _ in search match literal characters only
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"search\":\"100%_name\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].clientId").value(aaronScClient.getId()));

        // 7. Out-of-range page returns empty content with accurate totalElements & totalPages
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":5,\"size\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(7))
                .andExpect(jsonPath("$.data.totalPages").value(4))
                .andExpect(jsonPath("$.data.empty").value(true))
                .andExpect(jsonPath("$.data.last").value(true))
                .andExpect(jsonPath("$.data.content").isEmpty());

        // 8. Additional validation limits: search > 100 chars, non-positive rmId/scId, offset overflow
        String overMaxSearch = "a".repeat(101);
        for (String invalidBody : List.of(
                "{\"search\":\"" + overMaxSearch + "\"}",
                "{\"rmId\":0}",
                "{\"scId\":-5}",
                "{\"page\":30000000,\"size\":100}"
        )) {
            mockMvc.perform(post("/v1/meetings/dashboard/clients")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidBody))
                    .andExpect(status().isBadRequest());
        }
    }
}
