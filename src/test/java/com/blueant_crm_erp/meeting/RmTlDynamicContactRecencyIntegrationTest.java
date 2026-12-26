package com.blueant_crm_erp.meeting;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.repository.ClientMeetingRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingVerificationRepository;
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
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest.ClientOriginFilter;
import com.blueant_crm_erp.meeting.dto.request.RmTlClientDrilldownRequest.ContactRecencyFilter;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.specification.SalesDashboardDateUtil;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.role.repository.RoleRepository;
import com.blueant_crm_erp.servicerequest.enums.VerificationStatus;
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
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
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
@DisplayName("RM_TL Dynamic Client Contact Recency Integration Tests")
class RmTlDynamicContactRecencyIntegrationTest {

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
    @Autowired private MeetingRepository meetingRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private ClientMeetingRepository clientMeetingRepository;
    @Autowired private ClientMeetingVerificationRepository clientMeetingVerificationRepository;

    private String tag;
    private LocalDate today;
    private Department salesDept;
    private Team defaultTeam;

    private User rmTl1;
    private User rmTl2;
    private User rm1;
    private User sc1;
    private User rm2;
    private User smTl1;
    private User sm1;

    private Client cNeverMet;
    private Client cMetTodayPhysical;
    private Client cMet4wBoundaryOnline;
    private Client cMetOutside4wInside8w;
    private Client cMetOutside8wInside12wPhone;
    private Client cMetOutside12wInside16w;
    private Client cMetOutside16wInside20w;
    private Client cMetPrevWeekPhysical;
    private Client cOnlyNonConductedAndDeleted;
    private Client cInactiveNeverMet;
    private Client cSuspendedMetToday;
    private Client cDeletedClient;
    private Client cOtherTeam;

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

        tag = "DYNC" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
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

        User bhUser = createUser("BH", bhRole, desigBh, null);
        rmTl1 = createUser("RMTL1", rmTlRole, desigTl, bhUser);
        rmTl2 = createUser("RMTL2", rmTlRole, desigTl, bhUser);
        rm1 = createUser("RM1", rmRole, desigRm, rmTl1);
        sc1 = createUser("SC1", scRole, desigSc, rmTl1);
        rm2 = createUser("RM2", rmRole, desigRm, rmTl2);
        smTl1 = createUser("SMTL1", smTlRole, desigTl, null);
        sm1 = createUser("SM1", smRole, desigSm, smTl1);

        seedClientsAndMeetings();
        entityManager.flush();
        entityManager.clear();
    }

    private User createUser(String prefix, Role role, Designation desig, User manager) {
        seq++;
        String empCode = prefix + "_" + tag;
        return userRepository.save(User.builder()
                .employeeCode(empCode)
                .firstName(prefix)
                .lastName("Recency" + seq)
                .email(empCode.toLowerCase() + "@test.local")
                .mobileNumber("8" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .password(passwordEncoder.encode("Test@1234"))
                .status(Status.ACTIVE)
                .accountEnabled(true)
                .accountLocked(false)
                .credentialsNonExpired(true)
                .failedLoginAttempts(0)
                .role(role)
                .designation(desig)
                .department(salesDept)
                .team(defaultTeam)
                .reportingManager(manager)
                .gender(Gender.MALE)
                .deleted(false)
                .build());
    }

    private Lead createConvertedLead(User ownerAndConverter, LocalDateTime convertedAt) {
        seq++;
        return leadRepository.save(Lead.builder()
                .leadCode("LDYN-" + tag + "-" + seq)
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName("LeadDyn " + tag + " " + seq)
                .mobileNumber("7" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .location("Mumbai")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(LeadStatus.CONVERTED)
                .leadStage(LeadStage.CLIENT_ONBOARDED)
                .assignedSalesPerson(ownerAndConverter)
                .assignmentDate(convertedAt.toLocalDate())
                .assignedAt(convertedAt)
                .convertedAt(convertedAt)
                .convertedSalesPerson(ownerAndConverter)
                .build());
    }

    private Client createClient(
            String label,
            Lead lead,
            User owner,
            ClientStatus status,
            LocalDate clientSince,
            boolean deleted) {
        seq++;
        return clientRepository.save(Client.builder()
                .clientCode("CLDYN-" + tag + "-" + String.format("%02d", seq))
                .clientName(label + "_" + tag)
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .email("clientdyn" + seq + "@test.local")
                .location("Pune")
                .lead(lead)
                .clientStatus(status)
                .salesPerson(owner)
                .createdBySalesPerson(owner)
                .assignmentDate(clientSince)
                .assignedAt(clientSince.atTime(9, 0))
                .clientSince(clientSince)
                .nextFollowupDate(today.plusDays(3))
                .deleted(deleted)
                .build());
    }

    private ClientMeeting createClientMeeting(
            Client client,
            User assignee,
            int number,
            LocalDate meetingDate,
            MeetingStatus mStatus,
            MeetingConductStatus conductStatus,
            MeetingMode mode,
            boolean deleted) {
        seq++;
        return clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("CM-DYN-" + tag + "-" + seq)
                .meetingNumber(number)
                .client(client)
                .assignedEmployee(assignee)
                .meetingMode(mode)
                .meetingDate(meetingDate)
                .meetingTime(LocalTime.of(11, 0))
                .meetingStatus(mStatus)
                .meetingConducted(conductStatus)
                .verifiedByPc(false)
                .deleted(deleted)
                .build());
    }

    private void addVerifiedBusiness(ClientMeeting cm, BigDecimal amount) {
        clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(cm)
                .attemptNumber(1)
                .isCurrent(true)
                .verificationStatus(VerificationStatus.VERIFIED)
                .businessGenerated("YES")
                .investmentAmount(amount)
                .verifiedBy("PC_TEST")
                .verifiedAt(today.atTime(15, 0))
                .build());
    }

    private void seedClientsAndMeetings() {
        LocalDate lastMonthDay = today.minusMonths(1).withDayOfMonth(10);
        LocalDate prevWeekWed = SalesDashboardDateUtil.previousWeekMonday(today).plusDays(2);
        LocalDate boundary4w = SalesDashboardDateUtil.notMetFromDate(today, 4); // today - 27
        LocalDate outside4w = boundary4w.minusDays(1); // today - 28 (inside 8w)

        // RM_TL own client + meeting today MUST NEVER affect portfolio or recency metrics
        Client rmTlOwn = createClient("RMTL_OWN", null, rmTl1, ClientStatus.ACTIVE, today, false);
        createClientMeeting(rmTlOwn, rmTl1, 1, today,
                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, MeetingMode.PHYSICAL, false);

        // 1. RM1 Never Met (CRM newly registered THIS month) + Lead Prospect with a Lead Meeting (must NOT count as Client Meeting)
        cNeverMet = createClient("C01_NEVER_MET", null, rm1, ClientStatus.ACTIVE, today, false);
        Lead unconvProspect = leadRepository.save(Lead.builder()
                .leadCode("LPROS-" + tag)
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName("ProspectOnly " + tag)
                .mobileNumber("6999999999")
                .location("Delhi")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(LeadStatus.MEETING_COMPLETED)
                .leadStage(LeadStage.FOLLOW_UP)
                .assignedSalesPerson(rm1)
                .assignmentDate(today)
                .assignedAt(today.atTime(9, 0))
                .build());
        meetingRepository.save(Meeting.builder()
                .meetingCode("LM-DYN-" + tag)
                .meetingNumber(1)
                .meetingType(MeetingType.INTRO)
                .meetingTitle("Lead Meeting Only")
                .lead(unconvProspect)
                .assignedEmployee(rm1)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(today)
                .meetingTime(LocalTime.of(10, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .status(Status.ACTIVE)
                .aloneWith("SELF")
                .build());

        // 2. RM1 Met Today (PHYSICAL, verified Rs 10,000, CRM newly registered LAST month)
        cMetTodayPhysical = createClient("C02_MET_TODAY", null, rm1, ClientStatus.ACTIVE, lastMonthDay, false);
        ClientMeeting cmToday = createClientMeeting(cMetTodayPhysical, rm1, 1, today,
                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, MeetingMode.PHYSICAL, false);
        addVerifiedBusiness(cmToday, BigDecimal.valueOf(10000));

        // 3. SC1 Met on exact 4w inclusive startDate (today - 27, ONLINE, Lead converted LAST month)
        Lead convLastMonth = createConvertedLead(sc1, lastMonthDay.atTime(14, 0));
        cMet4wBoundaryOnline = createClient("C03_MET_4W_START", convLastMonth, sc1, ClientStatus.ACTIVE, lastMonthDay, false);
        createClientMeeting(cMet4wBoundaryOnline, sc1, 1, boundary4w,
                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, MeetingMode.ONLINE, false);

        // 4. RM1 Met 1 day BEFORE 4w boundary (today - 28 -> NOT_MET @ 4w, MET @ 8w/12w/16w, Lead converted THIS month)
        Lead convThisMonth = createConvertedLead(rm1, today.atTime(11, 0));
        cMetOutside4wInside8w = createClient("C04_OUT4_IN8", convThisMonth, rm1, ClientStatus.ACTIVE, today, false);
        createClientMeeting(cMetOutside4wInside8w, rm1, 1, outside4w,
                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, MeetingMode.PHYSICAL, false);

        // 5. SC1 Met at today - 60 days (PHONE -> NOT_MET @ 4w & 8w, MET @ 12w & 16w)
        cMetOutside8wInside12wPhone = createClient("C05_OUT8_IN12", null, sc1, ClientStatus.ACTIVE, lastMonthDay, false);
        createClientMeeting(cMetOutside8wInside12wPhone, sc1, 1, today.minusDays(60),
                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, MeetingMode.PHONE, false);

        // 6. RM1 Met at today - 90 days (PHYSICAL -> NOT_MET @ 4w, 8w, 12w; MET @ 16w)
        cMetOutside12wInside16w = createClient("C06_OUT12_IN16", null, rm1, ClientStatus.ACTIVE, lastMonthDay, false);
        createClientMeeting(cMetOutside12wInside16w, rm1, 1, today.minusDays(90),
                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, MeetingMode.PHYSICAL, false);

        // 7. SC1 Met at today - 120 days (ONLINE -> NOT_MET @ 4w, 8w, 12w, 16w; MET @ 20w)
        cMetOutside16wInside20w = createClient("C07_OUT16_IN20", null, sc1, ClientStatus.ACTIVE, lastMonthDay, false);
        createClientMeeting(cMetOutside16wInside20w, sc1, 1, today.minusDays(120),
                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, MeetingMode.ONLINE, false);

        // 8. RM1 Met in previous calendar week (PHYSICAL -> counts in clientsMetLastWeek & all >=4w & Last 2 Months)
        cMetPrevWeekPhysical = createClient("C08_MET_PREVWEEK", null, rm1, ClientStatus.ACTIVE, lastMonthDay, false);
        createClientMeeting(cMetPrevWeekPhysical, rm1, 1, prevWeekWed,
                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, MeetingMode.PHYSICAL, false);

        // 9. SC1 Non-conducted/scheduled/cancelled/deleted meetings only -> counts as NOT_MET everywhere, increments L2M status buckets
        cOnlyNonConductedAndDeleted = createClient("C09_NON_CONDUCTED", null, sc1, ClientStatus.ACTIVE, lastMonthDay, false);
        createClientMeeting(cOnlyNonConductedAndDeleted, sc1, 1, today,
                MeetingStatus.SCHEDULED, MeetingConductStatus.NOT_CONDUCTED, MeetingMode.PHYSICAL, false);
        createClientMeeting(cOnlyNonConductedAndDeleted, sc1, 2, today.minusDays(1),
                MeetingStatus.CANCELLED, MeetingConductStatus.NOT_CONDUCTED, MeetingMode.ONLINE, false);
        createClientMeeting(cOnlyNonConductedAndDeleted, sc1, 3, today.minusDays(2),
                MeetingStatus.COMPLETED, MeetingConductStatus.NOT_CONDUCTED, MeetingMode.PHONE, false);
        createClientMeeting(cOnlyNonConductedAndDeleted, sc1, 4, today,
                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, MeetingMode.PHYSICAL, true); // deleted!

        // 10. Inactive (never met) + Suspended (met today) -> counted in totalClients (11), excluded from ACTIVE recency (9)
        cInactiveNeverMet = createClient("C10_INACTIVE", null, rm1, ClientStatus.INACTIVE, lastMonthDay, false);
        cSuspendedMetToday = createClient("C11_SUSPENDED", null, sc1, ClientStatus.SUSPENDED, lastMonthDay, false);
        createClientMeeting(cSuspendedMetToday, sc1, 1, today,
                MeetingStatus.COMPLETED, MeetingConductStatus.CONDUCTED, MeetingMode.PHYSICAL, false);

        // 11. Deleted client -> excluded from everything
        cDeletedClient = createClient("C12_DELETED", null, rm1, ClientStatus.ACTIVE, today, true);

        // 12. Other RM_TL's client -> excluded from rmTl1
        cOtherTeam = createClient("C13_OTHER_TEAM", null, rm2, ClientStatus.ACTIVE, today, false);
    }

    private UserDetails principal(User u) {
        return customUserDetailsService.loadUserByUsername(u.getEmail());
    }

    @Test
    @DisplayName("1. Dynamic notMetWeeks summary & directory counts reconcile identically across 4w, 8w, 12w, 16w, 20w")
    void test01_dynamicNotMetWeeksAcross4_8_12_16_20_andDirectoryParity() throws Exception {
        // Active non-deleted clients = 9 (C01..C09); Total non-deleted = 11 (9 ACTIVE + 1 INACTIVE + 1 SUSPENDED)
        // Expected Not Met among C01..C09:
        // - 4w  (today-27..today): C01, C04, C05, C06, C07, C09 = 6 (Met = 3: C02, C03, C08)
        // - 8w  (today-55..today): C01, C05, C06, C07, C09      = 5 (Met = 4: C02, C03, C04, C08)
        // - 12w (today-83..today): C01, C06, C07, C09           = 4 (Met = 5)
        // - 16w (today-111..today): C01, C07, C09               = 3 (Met = 6)
        // - 20w (today-139..today): C01, C09                    = 2 (Met = 7)
        int[][] cases = {
                {4, 6, 3},
                {8, 5, 4},
                {12, 4, 5},
                {16, 3, 6},
                {20, 2, 7}
        };

        for (int[] c : cases) {
            int weeks = c[0];
            long expectedNotMet = c[1];
            long expectedMet = c[2];
            LocalDate expectedFrom = SalesDashboardDateUtil.notMetFromDate(today, weeks);

            MeetingDashboardRequest summaryReq = MeetingDashboardRequest.builder().notMetWeeks(weeks).build();
            MvcResult sumRes = mockMvc.perform(post("/v1/meetings/dashboard/summary")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(summaryReq)))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode exec = objectMapper.readTree(sumRes.getResponse().getContentAsString())
                    .path("data").path("executiveSummary");
            JsonNode recency = exec.path("contactRecency");

            assertThat(exec.path("totalClients").asLong()).isEqualTo(11L);
            assertThat(exec.path("activeClients").asLong()).isEqualTo(9L);
            assertThat(recency.path("notMetWeeks").asInt()).isEqualTo(weeks);
            assertThat(recency.path("fromDate").asText()).isEqualTo(expectedFrom.toString());
            assertThat(recency.path("toDate").asText()).isEqualTo(today.toString());
            assertThat(recency.path("eligibleContactClients").asLong()).isEqualTo(9L);
            assertThat(recency.path("clientsNotMet").asLong()).isEqualTo(expectedNotMet);
            assertThat(recency.path("clientsMet").asLong()).isEqualTo(expectedMet);

            // Exact parity on POST /v1/meetings/dashboard/clients?size=2 (multi-page totalElements == summary)
            RmTlClientDrilldownRequest dirReq = RmTlClientDrilldownRequest.builder()
                    .page(0).size(2).notMetWeeks(weeks).build();
            MvcResult dirRes = mockMvc.perform(post("/v1/meetings/dashboard/clients")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(dirReq)))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode dirData = objectMapper.readTree(dirRes.getResponse().getContentAsString()).path("data");
            assertThat(dirData.path("totalElements").asLong()).isEqualTo(expectedNotMet);
            assertThat(dirData.path("metadata").path("notMetWeeks").asInt()).isEqualTo(weeks);
            assertThat(dirData.path("metadata").path("fromDate").asText()).isEqualTo(expectedFrom.toString());
            assertThat(dirData.path("metadata").path("eligibleContactClients").asLong()).isEqualTo(9L);
            assertThat(dirData.path("metadata").path("matchingClients").asLong()).isEqualTo(expectedNotMet);
        }

        // Verify omitted notMetWeeks defaults cleanly to 8 weeks on /summary and returns all 11 on /clients
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.contactRecency.notMetWeeks").value(8))
                .andExpect(jsonPath("$.data.executiveSummary.contactRecency.clientsNotMet").value(5));

        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":0,\"size\":50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(11))
                .andExpect(jsonPath("$.data.metadata").doesNotExist());
    }

    @Test
    @DisplayName("2. INACTIVE/SUSPENDED exclusion, Never-Met inclusion, and page-by-page exact ID membership for 4w vs 8w vs 16w")
    void test02_eligibilityRulesNeverMetInclusionAndExactMembership() throws Exception {
        // Gather all NOT_MET IDs @ 8w across pages of size=2
        List<Long> actualNotMet8w = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            MvcResult res = mockMvc.perform(post("/v1/meetings/dashboard/clients")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(RmTlClientDrilldownRequest.builder()
                                    .page(page).size(2).notMetWeeks(8).build())))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode content = objectMapper.readTree(res.getResponse().getContentAsString())
                    .path("data").path("content");
            content.forEach(item -> actualNotMet8w.add(item.path("clientId").asLong()));
        }

        assertThat(actualNotMet8w).containsExactlyInAnyOrder(
                cNeverMet.getId(),
                cMetOutside8wInside12wPhone.getId(),
                cMetOutside12wInside16w.getId(),
                cMetOutside16wInside20w.getId(),
                cOnlyNonConductedAndDeleted.getId()
        );
        assertThat(actualNotMet8w).doesNotContain(
                cInactiveNeverMet.getId(),
                cSuspendedMetToday.getId(),
                cDeletedClient.getId(),
                cOtherTeam.getId(),
                cMetOutside4wInside8w.getId()
        );

        // Requesting contactFilter=NOT_MET with clientStatus=INACTIVE must yield 0 (ACTIVE-only eligibility)
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RmTlClientDrilldownRequest.builder()
                                .notMetWeeks(8).clientStatus(ClientStatus.INACTIVE).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        // Verify additive item fields (neverMet, clientOrigin, verifiedBusinessAmount)
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RmTlClientDrilldownRequest.builder()
                                .search(cMetTodayPhysical.getClientCode()).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].clientOrigin").value("CRM_ASSIGNED"))
                .andExpect(jsonPath("$.data.content[0].neverMet").value(false))
                .andExpect(jsonPath("$.data.content[0].verifiedBusinessAmount").value(10000));
    }

    @Test
    @DisplayName("3. MeetingModes filter (PHYSICAL, ONLINE, combined) and Calendar Windows (Met Last Week & Last 2 Months)")
    void test03_meetingModesAndCalendarWindowsMetLastWeekAndLast2Months() throws Exception {
        // With meetingModes = [ONLINE], at 16w:
        // Only C03 (ONLINE @ today-27) and C07 (ONLINE @ today-120, outside 16w) have ONLINE meetings!
        // So at 16w ONLINE-only: met = 1 (C03), notMet = 8 (9 - 1)
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(MeetingDashboardRequest.builder()
                                .notMetWeeks(16).meetingModes(List.of(MeetingMode.ONLINE)).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.contactRecency.clientsMet").value(1))
                .andExpect(jsonPath("$.data.executiveSummary.contactRecency.clientsNotMet").value(8));

        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RmTlClientDrilldownRequest.builder()
                                .notMetWeeks(16).meetingModes(List.of(MeetingMode.ONLINE)).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(8));

        // Combined [PHYSICAL, ONLINE] @ 12w excludes C05 (PHONE @ -60d) -> met = 4 (C02, C03, C04, C08), notMet = 5
        mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(MeetingDashboardRequest.builder()
                                .notMetWeeks(12).meetingModes(List.of(MeetingMode.PHYSICAL, MeetingMode.ONLINE)).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.executiveSummary.contactRecency.clientsMet").value(4))
                .andExpect(jsonPath("$.data.executiveSummary.contactRecency.clientsNotMet").value(5));

        // Calendar window checks: Met Last Week -> C08 ONLY (1 client)
        MvcResult fullSum = mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode recency = objectMapper.readTree(fullSum.getResponse().getContentAsString())
                .path("data").path("executiveSummary").path("contactRecency");
        assertThat(recency.path("lastWeekFromDate").asText())
                .isEqualTo(SalesDashboardDateUtil.previousWeekMonday(today).toString());
        assertThat(recency.path("lastWeekToDate").asText())
                .isEqualTo(SalesDashboardDateUtil.previousWeekSunday(today).toString());
        assertThat(recency.path("clientsMetLastWeek").asLong()).isEqualTo(1L);

        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RmTlClientDrilldownRequest.builder()
                                .contactFilter(ContactRecencyFilter.MET_LAST_WEEK).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].clientId").value(cMetPrevWeekPhysical.getId()));

        // Last 2 Months window matches [first day of prev month .. today]
        LocalDate l2mStart = SalesDashboardDateUtil.last2MonthsStartDate(today);
        assertThat(recency.path("last2MonthsFromDate").asText()).isEqualTo(l2mStart.toString());
        assertThat(recency.path("last2MonthsToDate").asText()).isEqualTo(today.toString());
        // Verify clientsMetLast2Months + clientsNotMetLast2Months == 9
        long metL2m = recency.path("clientsMetLast2Months").asLong();
        long notMetL2m = recency.path("clientsNotMetLast2Months").asLong();
        assertThat(metL2m + notMetL2m).isEqualTo(9L);
        assertThat(metL2m).isGreaterThanOrEqualTo(4L); // C02, C03, C04, C08 are all within ~28d inside L2M

        JsonNode l2mStatus = recency.path("last2MonthsMeetingStatus");
        assertThat(l2mStatus.path("scheduledOrRescheduled").asLong()).isEqualTo(1L);
        assertThat(l2mStatus.path("notConductedOrCancelledOrNoShow").asLong()).isEqualTo(2L);
        assertThat(l2mStatus.path("completedConducted").asLong()
                + l2mStatus.path("scheduledOrRescheduled").asLong()
                + l2mStatus.path("notConductedOrCancelledOrNoShow").asLong())
                .isEqualTo(l2mStatus.path("totalMeetings").asLong());
    }

    @Test
    @DisplayName("4. Separate Newly Registered Clients vs Lead-to-Client Conversions + RBAC + validation + bounded SQL query count")
    void test04_separatedRegistrationsVsConversionsRbacValidationAndQueryBudget() throws Exception {
        // Separated CRM Newly Registered vs Lead Conversions:
        // Newly Registered CRM clients (lead_id IS NULL): C01, C02, C05, C06, C07, C08, C09, C10, C11 = 9 total (1 this month: C01; 8 last month)
        // Lead Conversions: convThisMonth (1) + convLastMonth (1) = 2 lifetime total
        MvcResult res = mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode exec = objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("executiveSummary");
        assertThat(exec.path("newlyRegisteredClientsTotal").asLong()).isEqualTo(9L);
        assertThat(exec.path("newlyRegisteredClientsThisMonth").asLong()).isEqualTo(1L);
        assertThat(exec.path("newlyRegisteredClientsLastMonth").asLong()).isEqualTo(8L);
        assertThat(exec.path("leadConvertedClients").asLong()).isEqualTo(2L);
        assertThat(exec.path("totalLeadConversions").asLong()).isEqualTo(2L);
        assertThat(exec.path("leadConversionsThisMonth").asLong()).isEqualTo(1L);
        assertThat(exec.path("leadConversionsLastMonth").asLong()).isEqualTo(1L);

        // Origin filter on /clients
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RmTlClientDrilldownRequest.builder()
                                .clientOrigin(ClientOriginFilter.CRM_ASSIGNED).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(9));

        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RmTlClientDrilldownRequest.builder()
                                .clientOrigin(ClientOriginFilter.LEAD_CONVERTED).build())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // Validation bounds: 0, -1, 105 weeks & invalid date ranges rejected with 400 Bad Request
        for (String invalidJson : List.of(
                "{\"notMetWeeks\":0}",
                "{\"notMetWeeks\":-4}",
                "{\"notMetWeeks\":105}"
        )) {
            mockMvc.perform(post("/v1/meetings/dashboard/summary")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(post("/v1/meetings/dashboard/clients")
                            .with(user(principal(rmTl1)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(invalidJson))
                    .andExpect(status().isBadRequest());
        }

        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registeredFromDate\":\"" + today + "\",\"registeredToDate\":\"" + today.minusDays(1) + "\"}"))
                .andExpect(status().isBadRequest());

        // Cross-team & role RBAC: SM cannot access /clients (403); RM_TL1 cannot filter by rm2 (rmTl2's RM -> 403)
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(sm1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(principal(rmTl1)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rmId\":" + rm2.getId() + ",\"notMetWeeks\":8}"))
                .andExpect(status().isForbidden());

        // Query count verification (zero N+1)
        UserDetails tlPrincipal = principal(rmTl1);
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();
        mockMvc.perform(post("/v1/meetings/dashboard/clients")
                        .with(user(tlPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":0,\"size\":5,\"notMetWeeks\":12}"))
                .andExpect(status().isOk());
        assertThat(stats.getCollectionFetchCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(6L);
    }
}
