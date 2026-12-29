package com.blueant_crm_erp.meeting;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientAssignmentHistory;
import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.client.entity.ClientMeetingVerificationBusinessItem;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.repository.ClientAssignmentHistoryRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingVerificationBusinessItemRepository;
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
import com.blueant_crm_erp.meeting.dto.request.RmTlAnalyticsRequest;
import com.blueant_crm_erp.meeting.enums.AnalyticsGranularity;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingLeadStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.MeetingType;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@DisplayName("RM_TL Calendar-Year Dashboard Analytics Integration Tests")
class RmTlAnalyticsIntegrationTest {

    private static final String ANALYTICS_URL = "/v1/meetings/dashboard/rm-tl/analytics";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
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
    @Autowired private ClientAssignmentHistoryRepository assignmentHistoryRepository;
    @Autowired private ClientMeetingRepository clientMeetingRepository;
    @Autowired private ClientMeetingVerificationRepository clientMeetingVerificationRepository;
    @Autowired private ClientMeetingVerificationBusinessItemRepository businessItemRepository;

    private String tag;
    private long seq = 0L;
    private Department salesDept;
    private Team defaultTeam;
    private Designation desigTl;
    private Designation desigRm;
    private Designation desigSc;
    private Designation desigSm;

    private User rmTl;
    private User rm1;
    private User sc1;
    private User otherRm;
    private User smUser;

    @BeforeEach
    void setUp() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            String catalog = conn.getCatalog();
            if (catalog == null || (!"blueant_crm_test".equalsIgnoreCase(catalog)
                    && !"blueant_crm_test_isolated".equalsIgnoreCase(catalog))) {
                throw new IllegalStateException("SAFETY ABORT: Expected blueant_crm_test* but got " + catalog);
            }
        }
        tag = "ANL" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();

        salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES).orElseThrow();
        defaultTeam = teamRepository.findByTeamCodeIgnoreCase(BootstrapConstants.TEAM_ST1)
                .orElseGet(() -> teamRepository.findAll().stream().findFirst().orElseThrow());
        desigTl = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_TL).orElseThrow();
        desigRm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_RM).orElseThrow();
        desigSc = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SC).orElseThrow();
        desigSm = designationRepository.findByCodeIgnoreCase(BootstrapConstants.DESIG_SM).orElseThrow();

        Role rmTlRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RM_TL).orElseThrow();
        Role rmRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_RELATIONSHIP_MANAGER).orElseThrow();
        Role scRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_COORDINATOR).orElseThrow();
        Role smRole = roleRepository.findByCodeIgnoreCase(BootstrapConstants.ROLE_SALES_MANAGER).orElseThrow();

        rmTl = createUser("RMTL", rmTlRole, desigTl, null, Status.ACTIVE);
        User otherTl = createUser("RMTLO", rmTlRole, desigTl, null, Status.ACTIVE);
        rm1 = createUser("RM1", rmRole, desigRm, rmTl, Status.ACTIVE);
        sc1 = createUser("SC1", scRole, desigSc, rmTl, Status.ACTIVE);
        otherRm = createUser("RMO", rmRole, desigRm, otherTl, Status.ACTIVE);
        smUser = createUser("SM", smRole, desigSm, null, Status.ACTIVE);
    }

    private User createUser(String prefix, Role role, Designation desig, User manager, Status status) {
        seq++;
        String empCode = prefix + "_" + tag;
        return userRepository.save(User.builder()
                .employeeCode(empCode)
                .firstName(prefix)
                .lastName("Test" + seq)
                .email(empCode.toLowerCase() + "@test.local")
                .mobileNumber("8" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .password(passwordEncoder.encode("Test@1234"))
                .status(status)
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

    private Client createClient(User owner, LocalDate clientSince) {
        seq++;
        return clientRepository.save(Client.builder()
                .clientCode("CLN-" + tag + "-" + seq)
                .clientName("Client " + tag + " " + seq)
                .mobileNumber("9" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .clientStatus(ClientStatus.ACTIVE)
                .salesPerson(owner)
                .createdBySalesPerson(owner)
                .clientSince(clientSince)
                .panNumber(randomPan())
                .investwellId("IW-" + tag + "-" + seq)
                .build());
    }

    private String randomPan() {
        String letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        long n = System.nanoTime() + (++seq) * 31L;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            sb.append(letters.charAt((int) Math.abs((n >> (i * 3)) % 26)));
        }
        sb.append(String.format("%04d", Math.abs(n % 10000)));
        sb.append(letters.charAt((int) Math.abs((n >> 17) % 26)));
        return sb.toString();
    }

    private ClientMeeting createClientMeeting(Client client, User owner, String code, LocalDate date) {
        seq++;
        return clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode(code)
                .meetingNumber((int) seq)
                .client(client)
                .assignedEmployee(owner)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(date)
                .meetingTime(LocalTime.of(10, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .businessGenerated("YES")
                .verifiedByPc(true)
                .build());
    }

    private ClientMeetingVerification createVerification(
            ClientMeeting cm, int attempt, boolean current, VerificationStatus status,
            String businessGenerated, BigDecimal investmentAmount, String businessTypes) {
        return clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(cm)
                .attemptNumber(attempt)
                .isCurrent(current)
                .verificationStatus(status)
                .businessGenerated(businessGenerated)
                .investmentAmount(investmentAmount)
                .businessTypes(businessTypes)
                .investmentType(businessTypes)
                .verifiedBy("pc@test.local")
                .verifiedAt(cm.getMeetingDate().atTime(15, 0))
                .build());
    }

    private void addItem(ClientMeetingVerification verif, String type, BigDecimal amount) {
        businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                .verification(verif)
                .businessType(type)
                .amount(amount)
                .createdAt(LocalDateTime.now())
                .createdBy("pc@test.local")
                .build());
    }

    private Lead createLead(User owner, LeadStatus status, LocalDateTime convertedAt, User convertedBy) {
        seq++;
        return leadRepository.save(Lead.builder()
                .leadCode("LD-" + tag + "-" + seq)
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName("Lead " + tag + " " + seq)
                .mobileNumber("7" + String.format("%09d", (System.nanoTime() + seq) % 1000000000L))
                .location("Delhi")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(status)
                .leadStage(status == LeadStatus.CONVERTED ? LeadStage.CLIENT_ONBOARDED : LeadStage.FOLLOW_UP)
                .assignedSalesPerson(owner)
                .assignmentDate(LocalDate.of(2026, 1, 1))
                .assignedAt(LocalDateTime.of(2026, 1, 1, 9, 0))
                .convertedAt(convertedAt)
                .convertedSalesPerson(convertedBy)
                .build());
    }

    private Meeting createLeadMeeting(Lead lead, User owner, String code, LocalDate date, MeetingLeadStatus outcome) {
        seq++;
        return meetingRepository.save(Meeting.builder()
                .meetingCode(code)
                .meetingNumber((int) seq)
                .meetingType(MeetingType.INTRO)
                .lead(lead)
                .assignedEmployee(owner)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(date)
                .meetingTime(LocalTime.of(11, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .leadStatus(outcome)
                .status(Status.ACTIVE)
                .build());
    }

    private JsonNode postAnalytics(User caller, RmTlAnalyticsRequest req) throws Exception {
        UserDetails ud = customUserDetailsService.loadUserByUsername(caller.getEmployeeCode());
        MvcResult result = mockMvc.perform(post(ANALYTICS_URL)
                        .with(user(ud))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    @Test
    @DisplayName("Entire team, selected RM, selected SC, cross-team & wrong-role authorization")
    void authorizationAndScoping() throws Exception {
        Client cRm = createClient(rm1, LocalDate.of(2026, 11, 28));
        Client cSc = createClient(sc1, LocalDate.of(2026, 11, 28));
        Client cOther = createClient(otherRm, LocalDate.of(2026, 11, 28));

        ClientMeeting cmRm = createClientMeeting(cRm, rm1, "CM-RM-" + tag, LocalDate.of(2026, 12, 10));
        ClientMeetingVerification vRm = createVerification(cmRm, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("10000"), "SIP STP Start");
        addItem(vRm, "SIP STP Start", new BigDecimal("10000"));

        ClientMeeting cmSc = createClientMeeting(cSc, sc1, "CM-SC-" + tag, LocalDate.of(2026, 12, 12));
        ClientMeetingVerification vSc = createVerification(cmSc, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("5000"), "REDEEM");
        addItem(vSc, "REDEEM", new BigDecimal("5000"));

        ClientMeeting cmOther = createClientMeeting(cOther, otherRm, "CM-O-" + tag, LocalDate.of(2026, 12, 12));
        ClientMeetingVerification vOther = createVerification(cmOther, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("999999"), "REDEEM");
        addItem(vOther, "REDEEM", new BigDecimal("999999"));

        entityManager.flush();
        entityManager.clear();

        RmTlAnalyticsRequest teamReq = RmTlAnalyticsRequest.builder()
                .year(2026)
                .anchorDate(LocalDate.of(2026, 12, 20))
                .build();
        JsonNode team = postAnalytics(rmTl, teamReq);
        assertThat(team.path("scope").path("scopeMode").asText()).isEqualTo("ENTIRE_TEAM");
        assertThat(team.path("businessGenerated").path("ytd").path("sipStart").path("amount").decimalValue())
                .isEqualByComparingTo("10000.00");
        assertThat(team.path("businessGenerated").path("ytd").path("redeem").path("amount").decimalValue())
                .isEqualByComparingTo("5000.00"); // Other TL's 999999 strictly excluded

        // Selected RM only
        JsonNode rmOnly = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .year(2026).anchorDate(LocalDate.of(2026, 12, 20)).rmEmployeeId(rm1.getId()).build());
        assertThat(rmOnly.path("scope").path("scopeMode").asText()).isEqualTo("SELECTED_RM");
        assertThat(rmOnly.path("businessGenerated").path("ytd").path("sipStart").path("amount").decimalValue())
                .isEqualByComparingTo("10000.00");
        assertThat(rmOnly.path("businessGenerated").path("ytd").path("redeem").path("amount").decimalValue())
                .isEqualByComparingTo("0.00");

        // Selected SC only
        JsonNode scOnly = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .year(2026).anchorDate(LocalDate.of(2026, 12, 20)).scEmployeeId(sc1.getId()).build());
        assertThat(scOnly.path("scope").path("scopeMode").asText()).isEqualTo("SELECTED_SC");
        assertThat(scOnly.path("businessGenerated").path("ytd").path("sipStart").path("amount").decimalValue())
                .isEqualByComparingTo("0.00");
        assertThat(scOnly.path("businessGenerated").path("ytd").path("redeem").path("amount").decimalValue())
                .isEqualByComparingTo("5000.00");

        // Unauthorized cross-team RM rejected with 403
        UserDetails tlUd = customUserDetailsService.loadUserByUsername(rmTl.getEmployeeCode());
        mockMvc.perform(post(ANALYTICS_URL)
                        .with(user(tlUd))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                RmTlAnalyticsRequest.builder().rmEmployeeId(otherRm.getId()).build())))
                .andExpect(status().isForbidden());

        // Non-RM_TL roles rejected with 403
        for (User nonTl : new User[]{rm1, sc1, smUser}) {
            UserDetails ud = customUserDetailsService.loadUserByUsername(nonTl.getEmployeeCode());
            mockMvc.perform(post(ANALYTICS_URL)
                            .with(user(ud))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("All 5 categories, legacy aliases, Change of Broker monetary, NULL/partial amounts, duplicate attempts & 2026-11-28 cutoff")
    void businessCategoriesNullSemanticsAndDeduplication() throws Exception {
        Client c = createClient(rm1, LocalDate.of(2026, 11, 1));

        // Before 2026-11-28 cutoff -> must be excluded from business aggregates!
        ClientMeeting cmBefore = createClientMeeting(c, rm1, "CM-PRE-" + tag, LocalDate.of(2026, 11, 27));
        ClientMeetingVerification vBefore = createVerification(cmBefore, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("77777"), "SIP_STP_START");
        addItem(vBefore, "SIP_STP_START", new BigDecimal("77777"));

        // On 2026-11-28 -> included in Nov & YTD
        ClientMeeting cmStart = createClientMeeting(c, rm1, "CM-NOV-" + tag, LocalDate.of(2026, 11, 28));
        // Old rejected attempt (isCurrent = false) with huge amount must NOT be counted
        ClientMeetingVerification vOld = createVerification(cmStart, 1, false, VerificationStatus.VERIFIED, "YES", new BigDecimal("555555"), "REDEEM");
        addItem(vOld, "REDEEM", new BigDecimal("555555"));
        // Current verified attempt with display name 'SIP STP Start' + legacy 'LUMP_SUM' + 'CHANGE_OF_BROKER'
        ClientMeetingVerification vCurr = createVerification(cmStart, 2, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("999999"), "Multiple");
        addItem(vCurr, "SIP STP Start", new BigDecimal("1000.00"));
        addItem(vCurr, "LUMP_SUM", new BigDecimal("2500.00"));
        addItem(vCurr, "CHANGE_OF_BROKER", new BigDecimal("15000.00")); // Decision C: monetary!

        // Dec WTD meeting (anchor = 2026-12-09 Wednesday, Monday = 2026-12-07):
        // Partial missing SIP_START (one 3000 + one NULL), ALL NULL SIP_STOP, zero REDEEM
        ClientMeeting cmDec = createClientMeeting(c, rm1, "CM-DEC-" + tag, LocalDate.of(2026, 12, 8));
        ClientMeetingVerification vDec = createVerification(cmDec, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("3000"), "SIP");
        addItem(vDec, "SIP", new BigDecimal("3000.00"));
        addItem(vDec, "SIP_STP_STOP", null); // all null -> amount = null, isComplete = false

        ClientMeeting cmDec2 = createClientMeeting(c, rm1, "CM-DEC2-" + tag, LocalDate.of(2026, 12, 9));
        ClientMeetingVerification vDec2 = createVerification(cmDec2, 1, true, VerificationStatus.VERIFIED, "YES", null, "SIP_STP_START");
        addItem(vDec2, "SIP_STP_START", null); // partial missing in Dec

        // Unsplit multi-category legacy verification without business_items rows
        ClientMeeting cmLegacyMulti = createClientMeeting(c, rm1, "CM-LM-" + tag, LocalDate.of(2026, 12, 9));
        createVerification(cmLegacyMulti, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("4000"), "SIP STP Start, Redeem");

        entityManager.flush();
        entityManager.clear();

        JsonNode data = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .year(2026)
                .anchorDate(LocalDate.of(2026, 12, 9))
                .build());

        JsonNode ytd = data.path("businessGenerated").path("ytd");
        // No hardcoded 2026-11-28 cutoff: Nov 27 (77777) + Nov 28 (1000) + Dec (3000 + NULL) -> sum=81777, itemCount=4, missing=1, isComplete=false
        assertThat(ytd.path("sipStart").path("amount").decimalValue()).isEqualByComparingTo("81777.00");
        assertThat(ytd.path("sipStart").path("itemCount").asLong()).isEqualTo(4L);
        assertThat(ytd.path("sipStart").path("missingAmountCount").asLong()).isEqualTo(1L);
        assertThat(ytd.path("sipStart").path("isComplete").asBoolean()).isFalse();
        assertThat(ytd.path("total").path("amount").decimalValue()).isEqualByComparingTo("99277.00");
        assertThat(ytd.path("total").path("isComplete").asBoolean()).isFalse();

        // SIP Stop YTD: 1 item, all NULL -> amount=null, isComplete=false
        assertThat(ytd.path("sipStop").path("amount").isNull()).isTrue();
        assertThat(ytd.path("sipStop").path("itemCount").asLong()).isEqualTo(1L);
        assertThat(ytd.path("sipStop").path("missingAmountCount").asLong()).isEqualTo(1L);
        assertThat(ytd.path("sipStop").path("isComplete").asBoolean()).isFalse();

        // Lumpsum YTD: legacy LUMP_SUM -> 2500.00 complete
        assertThat(ytd.path("lumpsum").path("amount").decimalValue()).isEqualByComparingTo("2500.00");
        assertThat(ytd.path("lumpsum").path("isComplete").asBoolean()).isTrue();

        // Change of Broker YTD: 15000.00 complete (Decision C!)
        assertThat(ytd.path("changeOfBroker").path("amount").decimalValue()).isEqualByComparingTo("15000.00");
        assertThat(ytd.path("changeOfBroker").path("isComplete").asBoolean()).isTrue();

        // Redeem YTD: 0 items -> 0.00 complete (old attempt 555555 excluded!)
        assertThat(ytd.path("redeem").path("amount").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(ytd.path("redeem").path("itemCount").asLong()).isEqualTo(0L);
        assertThat(ytd.path("redeem").path("isComplete").asBoolean()).isTrue();

        // Unsplit multi-category legacy verification flagged
        assertThat(data.path("dataCoverage").path("unsplitMultiCategoryLegacyVerifications").asLong()).isEqualTo(1L);
        assertThat(data.path("dataCoverage").path("businessDataComplete").asBoolean()).isFalse();
        assertThat(data.path("warnings").toString()).contains("INCOMPLETE_BUSINESS_AMOUNTS");
        assertThat(data.path("warnings").toString()).contains("UNSPLIT_LEGACY_MULTI_CATEGORY_VERIFICATIONS");

        // WTD (Mon 2026-12-07 .. Wed 2026-12-09): Lumpsum 0, SIP Start 3000 (missing 1)
        JsonNode wtd = data.path("businessGenerated").path("wtd");
        assertThat(wtd.path("lumpsum").path("amount").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(wtd.path("sipStart").path("amount").decimalValue()).isEqualByComparingTo("3000.00");
        assertThat(wtd.path("sipStart").path("missingAmountCount").asLong()).isEqualTo(1L);

        // Save real serialized JSON with business amounts, NULL, partial, zero, and future/incomplete states
        java.nio.file.Files.writeString(
                java.nio.file.Path.of("target/rm-tl-analytics-sample-biz.json"),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(data)
        );
    }

    @Test
    @DisplayName("Decision B legacy conversion fallback, Decision D source-aware meeting dedup, future months & query count")
    void conversionFallbackMeetingDedupFutureMonthsAndQueryCount() throws Exception {
        // 1. Exact converted_at in Dec 2026 (week of 2026-12-14..2026-12-20)
        createLead(rm1, LeadStatus.CONVERTED, LocalDateTime.of(2026, 12, 16, 12, 0), rm1);

        // 2. Legacy CONVERTED lead without converted_at, WITH CONVERTED_CLIENT meeting on 2026-11-10 -> MEETING_DATE_FALLBACK
        Lead lMeetingFb = createLead(rm1, LeadStatus.CONVERTED, null, null);
        createLeadMeeting(lMeetingFb, rm1, "SHARED-" + tag, LocalDate.of(2026, 11, 10), MeetingLeadStatus.CONVERTED_CLIENT);

        // 3. Legacy CONVERTED lead without converted_at or conversion meeting -> LEAD_UPDATED_AT_FALLBACK
        Lead lUpdatedFb = createLead(sc1, LeadStatus.CONVERTED, null, null);
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE leads SET updated_at = '2026-10-05 10:00:00' WHERE id = :id")
                .setParameter("id", lUpdatedFb.getId())
                .executeUpdate();

        // 4. Client meeting with the EXACT SAME meeting_code as the Lead meeting above -> must NOT collide!
        Client c = createClient(rm1, LocalDate.of(2026, 10, 1));
        createClientMeeting(c, rm1, "SHARED-" + tag, LocalDate.of(2026, 11, 12));

        entityManager.flush();
        entityManager.clear();

        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        UserDetails tlUd = customUserDetailsService.loadUserByUsername(rmTl.getEmployeeCode());
        stats.clear();

        // Anchor = 2026-11-20 -> Dec 2026 must be isFuture=true with NULL metrics
        MvcResult novRes = mockMvc.perform(post(ANALYTICS_URL)
                        .with(user(tlUd))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RmTlAnalyticsRequest.builder()
                                .year(2026)
                                .anchorDate(LocalDate.of(2026, 11, 20))
                                .build())))
                .andExpect(status().isOk())
                .andReturn();
        long preparedStatements = stats.getPrepareStatementCount();
        System.out.println("RM_TL analytics preparedStatements (excluding UserDetails load) = " + preparedStatements);
        assertThat(preparedStatements).isLessThanOrEqualTo(12L); // Bounded aggregate queries, zero N+1!
        JsonNode dataNov = objectMapper.readTree(novRes.getResponse().getContentAsString()).path("data");

        JsonNode conv = dataNov.path("convertedLeads");
        assertThat(conv.path("meetingDateFallbackCount").asLong()).isGreaterThanOrEqualTo(1L);
        assertThat(conv.path("leadUpdatedAtFallbackCount").asLong()).isGreaterThanOrEqualTo(1L);
        assertThat(dataNov.path("warnings").toString()).contains("LEGACY_CONVERSION_DATE_FALLBACK_USED");

        // Nov 2026 (index 10): 1 Client meeting + 1 Lead meeting with identical code -> combined = 2!
        JsonNode novMeetings = dataNov.path("meetingConductedTrendMonthly").get(10);
        assertThat(novMeetings.path("month").asText()).isEqualTo("2026-11");
        assertThat(novMeetings.path("isFuture").asBoolean()).isFalse();
        assertThat(novMeetings.path("distinctClientMeetings").asLong()).isEqualTo(1L);
        assertThat(novMeetings.path("distinctLeadMeetings").asLong()).isEqualTo(1L);
        assertThat(novMeetings.path("distinctCombinedMeetings").asLong()).isEqualTo(2L);

        // Dec 2026 (index 11) is future relative to anchor 2026-11-20 -> all NULL
        JsonNode decMeetings = dataNov.path("meetingConductedTrendMonthly").get(11);
        assertThat(decMeetings.path("month").asText()).isEqualTo("2026-12");
        assertThat(decMeetings.path("isFuture").asBoolean()).isTrue();
        assertThat(decMeetings.path("distinctCombinedMeetings").isNull()).isTrue();

        JsonNode decSip = dataNov.path("sipTrendMonthly").get(11);
        assertThat(decSip.path("isFuture").asBoolean()).isTrue();
        assertThat(decSip.path("sipStart").isNull()).isTrue();

        // Nov 2026: convertedLeads.monthlyTrend matches clientTrendMonthly 1:1 without inflation
        JsonNode monthlyTrend = conv.path("monthlyTrend");
        assertThat(monthlyTrend).hasSize(12);
        assertThat(monthlyTrend.get(10).path("month").asText()).isEqualTo("2026-11");
        assertThat(monthlyTrend.get(10).path("count").asLong())
                .isEqualTo(dataNov.path("clientTrendMonthly").get(10).path("distinctConvertedLeads").asLong());
        assertThat(monthlyTrend.get(11).path("isFuture").asBoolean()).isTrue();
        assertThat(monthlyTrend.get(11).path("count").isNull()).isTrue();

        // Contact coverage in 2026 must flag INCOMPLETE_HISTORY with ALL 5 fields null (never misleading zeros)
        JsonNode novCov = dataNov.path("contactCoverageMonthly").get(10);
        assertThat(novCov.path("coverageComplete").asBoolean()).isFalse();
        assertThat(novCov.path("dataStatus").asText()).isEqualTo("INCOMPLETE_HISTORY");
        assertThat(novCov.path("totalMeetings").isNull()).isTrue();
        assertThat(novCov.path("uniqueClientsMet").isNull()).isTrue();
        assertThat(novCov.path("clientsNotMet").isNull()).isTrue();
        assertThat(novCov.path("physicalUniqueClients").isNull()).isTrue();
        assertThat(novCov.path("phoneUniqueClients").isNull()).isTrue();
        assertThat(novCov.path("coveragePercent").isNull()).isTrue();
        assertThat(dataNov.path("warnings").toString()).contains("INCOMPLETE_ASSIGNMENT_HISTORY");

        // Persist real serialized Jackson JSON output to target/ for contract verification
        java.nio.file.Files.writeString(
                java.nio.file.Path.of("target/rm-tl-analytics-sample.json"),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(
                        objectMapper.readTree(novRes.getResponse().getContentAsString()))
        );
    }

    @Test
    @DisplayName("Point-in-time historical assignment contact coverage reconstructs month-end owner accurately when baseline exists")
    void historicalContactCoverageMonthEndReconstruction() throws Exception {
        // Use year 2001 (strictly before any pre-existing legacy clients in blueant_crm_test)
        // Client starts owned by rm1 on 2001-01-10, contacted in 2001-02, reassigned to sc1 on 2001-03-05
        Client c = createClient(sc1, LocalDate.of(2001, 1, 10));
        assignmentHistoryRepository.save(ClientAssignmentHistory.builder()
                .client(c)
                .assignedFromUser(null)
                .assignedToUser(rm1)
                .assignedByUser(rmTl)
                .assignmentDate(LocalDate.of(2001, 1, 10))
                .assignedAt(LocalDateTime.of(2001, 1, 10, 9, 0))
                .reason("TEST_INIT")
                .build());
        assignmentHistoryRepository.save(ClientAssignmentHistory.builder()
                .client(c)
                .assignedFromUser(rm1)
                .assignedToUser(sc1)
                .assignedByUser(rmTl)
                .assignmentDate(LocalDate.of(2001, 3, 5))
                .assignedAt(LocalDateTime.of(2001, 3, 5, 10, 0))
                .reason("TEST_REASSIGN")
                .build());
        createClientMeeting(c, rm1, "HIST-FEB-" + tag, LocalDate.of(2001, 2, 15));
        // Second meeting in Feb 2001 (PHONE) on the same client -> totalMeetings=2, uniqueClientsMet=1, physical=1, phone=1
        seq++;
        clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("HIST-PH-" + tag)
                .meetingNumber((int) seq)
                .client(c)
                .assignedEmployee(rm1)
                .meetingMode(MeetingMode.PHONE)
                .meetingDate(LocalDate.of(2001, 2, 20))
                .meetingTime(LocalTime.of(14, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .businessGenerated("NO")
                .verifiedByPc(true)
                .build());
        // Second uncontacted client assigned to rm1 -> eligible=2, uniqueClientsMet=1, clientsNotMet=1, pct=50.00
        Client c2 = createClient(rm1, LocalDate.of(2001, 1, 12));
        assignmentHistoryRepository.save(ClientAssignmentHistory.builder()
                .client(c2)
                .assignedFromUser(null)
                .assignedToUser(rm1)
                .assignedByUser(rmTl)
                .assignmentDate(LocalDate.of(2001, 1, 12))
                .assignedAt(LocalDateTime.of(2001, 1, 12, 9, 0))
                .reason("TEST_INIT_2")
                .build());

        entityManager.flush();
        entityManager.clear();

        // Filter to rm1: Feb 2001 month-end owner = rm1 (eligible=2, met=1, notMet=1, totalMeetings=2, physical=1, phone=1, 50%)
        // Mar 2001 month-end owner: c reassigned to sc1, c2 remains rm1 (eligible=1, met=0, notMet=1)
        JsonNode rmData = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .year(2001)
                .anchorDate(LocalDate.of(2001, 4, 30))
                .rmEmployeeId(rm1.getId())
                .build());

        JsonNode feb = rmData.path("contactCoverageMonthly").get(1);
        assertThat(feb.path("month").asText()).isEqualTo("2001-02");
        assertThat(feb.path("coverageComplete").asBoolean()).isTrue();
        assertThat(feb.path("dataStatus").asText()).isEqualTo("COMPLETE");
        assertThat(feb.path("eligibleClients").asLong()).isEqualTo(2L);
        assertThat(feb.path("contactedClients").asLong()).isEqualTo(1L);
        assertThat(feb.path("uniqueClientsMet").asLong()).isEqualTo(1L);
        assertThat(feb.path("clientsNotMet").asLong()).isEqualTo(1L);
        assertThat(feb.path("totalMeetings").asLong()).isEqualTo(2L);
        assertThat(feb.path("physicalUniqueClients").asLong()).isEqualTo(1L);
        assertThat(feb.path("phoneUniqueClients").asLong()).isEqualTo(1L);
        assertThat(feb.path("coveragePercent").decimalValue()).isEqualByComparingTo("50.00");

        JsonNode mar = rmData.path("contactCoverageMonthly").get(2);
        assertThat(mar.path("month").asText()).isEqualTo("2001-03");
        assertThat(mar.path("coverageComplete").asBoolean()).isTrue();
        assertThat(mar.path("eligibleClients").asLong()).isEqualTo(1L);
        assertThat(mar.path("uniqueClientsMet").asLong()).isEqualTo(0L);
        assertThat(mar.path("clientsNotMet").asLong()).isEqualTo(1L);
        assertThat(mar.path("totalMeetings").asLong()).isEqualTo(0L);
        assertThat(mar.path("physicalUniqueClients").asLong()).isEqualTo(0L);
        assertThat(mar.path("phoneUniqueClients").asLong()).isEqualTo(0L);

        // May 2001 is future relative to anchor 2001-04-30 -> all fields null
        JsonNode may = rmData.path("contactCoverageMonthly").get(4);
        assertThat(may.path("isFuture").asBoolean()).isTrue();
        assertThat(may.path("dataStatus").asText()).isEqualTo("FUTURE");
        assertThat(may.path("totalMeetings").isNull()).isTrue();
        assertThat(may.path("uniqueClientsMet").isNull()).isTrue();
        assertThat(may.path("clientsNotMet").isNull()).isTrue();
        assertThat(may.path("physicalUniqueClients").isNull()).isTrue();
        assertThat(may.path("phoneUniqueClients").isNull()).isTrue();
        assertThat(may.path("coveragePercent").isNull()).isTrue();
    }

    @Test
    @DisplayName("No hardcoded 2026-11-28 cutoff: legacy mode queries full requested year/WTD/YTD directly from database")
    void businessStartDateBoundaryRanges() throws Exception {
        Client c = createClient(rm1, LocalDate.of(2026, 11, 1));

        ClientMeeting cmPre = createClientMeeting(c, rm1, "CM-BPRE-" + tag, LocalDate.of(2026, 11, 19));
        ClientMeetingVerification vPre = createVerification(cmPre, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("50000"), "SIP_STP_START");
        addItem(vPre, "SIP_STP_START", new BigDecimal("50000.00"));

        ClientMeeting cmPre2 = createClientMeeting(c, rm1, "CM-BPRE2-" + tag, LocalDate.of(2026, 11, 27));
        ClientMeetingVerification vPre2 = createVerification(cmPre2, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("60000"), "REDEEM");
        addItem(vPre2, "REDEEM", new BigDecimal("60000.00"));

        ClientMeeting cmStart = createClientMeeting(c, rm1, "CM-BSTART-" + tag, LocalDate.of(2026, 11, 28));
        ClientMeetingVerification vStart = createVerification(cmStart, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("1000"), "SIP_STP_START");
        addItem(vStart, "SIP_STP_START", new BigDecimal("1000.00"));

        ClientMeeting cmDec28 = createClientMeeting(c, rm1, "CM-BDEC28-" + tag, LocalDate.of(2026, 12, 28));
        ClientMeetingVerification vDec28 = createVerification(cmDec28, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("2500"), "REDEEM");
        addItem(vDec28, "REDEEM", new BigDecimal("2500.00"));

        entityManager.flush();
        entityManager.clear();

        // 1. anchorDate = 2026-11-20 -> includes 2026-11-19 (50000) with NO hardcoded businessDataStartDate!
        JsonNode nov20 = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .year(2026).anchorDate(LocalDate.of(2026, 11, 20)).build());
        assertThat(nov20.path("scope").path("requestMode").asText()).isEqualTo("LEGACY");
        assertThat(nov20.path("scope").path("businessDataStartDate").isNull()).isTrue();
        assertThat(nov20.path("scope").path("wtdFromDate").asText()).isEqualTo("2026-11-16");
        assertThat(nov20.path("scope").path("wtdToDate").asText()).isEqualTo("2026-11-20");
        assertThat(nov20.path("scope").path("ytdFromDate").asText()).isEqualTo("2026-01-01");
        assertThat(nov20.path("scope").path("ytdToDate").asText()).isEqualTo("2026-11-20");
        assertThat(nov20.path("businessGenerated").path("wtd").path("sipStart").path("amount").decimalValue())
                .isEqualByComparingTo("50000.00");
        assertThat(nov20.path("businessGenerated").path("ytd").path("sipStart").path("amount").decimalValue())
                .isEqualByComparingTo("50000.00");
        assertThat(nov20.path("warnings").toString()).doesNotContain("BUSINESS_PERIOD_NOT_STARTED");
        assertThat(nov20.path("warnings").toString()).doesNotContain("BUSINESS_DATA_START_DATE_APPLIED");

        // 2. anchorDate = 2026-12-28 -> full year records included (51000 SIP Start, 62500 Redeem)
        JsonNode dec28 = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .year(2026).anchorDate(LocalDate.of(2026, 12, 28)).build());
        assertThat(dec28.path("businessGenerated").path("wtd").path("redeem").path("amount").decimalValue())
                .isEqualByComparingTo("2500.00");
        assertThat(dec28.path("businessGenerated").path("ytd").path("sipStart").path("amount").decimalValue())
                .isEqualByComparingTo("51000.00");
        assertThat(dec28.path("businessGenerated").path("ytd").path("redeem").path("amount").decimalValue())
                .isEqualByComparingTo("62500.00");
        assertThat(dec28.path("businessGenerated").path("ytd").path("total").path("amount").decimalValue())
                .isEqualByComparingTo("113500.00");

        java.nio.file.Files.writeString(
                java.nio.file.Path.of("target/rm-tl-analytics-sample-prestart.json"),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(nov20)
        );
    }

    @Test
    @DisplayName("Dynamic mode: DAILY (15d), WEEKLY (26w/52w/43d partial), MONTHLY (2y), Client Created ownership attribution, no fixed WTD/YTD")
    void dynamicAnalyticsEndToEnd() throws Exception {
        // Client 1: created on 2026-11-10 with immutable assignment history to rm1 -> attributable!
        Client c1 = createClient(rm1, LocalDate.of(2026, 11, 10));
        // Client 2: created on 2026-11-12 with NO history and NO created_by_sales_person_id -> missingOwnershipCount!
        Client c2 = createClient(rm1, LocalDate.of(2026, 11, 12));
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE clients SET created_at = '2026-11-10 10:00:00' WHERE id = :id")
                .setParameter("id", c1.getId()).executeUpdate();
        entityManager.createNativeQuery("UPDATE clients SET created_at = '2026-11-12 10:00:00', created_by_sales_person_id = NULL WHERE id = :id")
                .setParameter("id", c2.getId()).executeUpdate();

        assignmentHistoryRepository.save(ClientAssignmentHistory.builder()
                .client(c1)
                .assignedFromUser(null)
                .assignedToUser(rm1)
                .assignedByUser(rmTl)
                .assignmentDate(LocalDate.of(2026, 11, 10))
                .assignedAt(LocalDateTime.of(2026, 11, 10, 9, 0))
                .reason("DYN_INIT")
                .build());

        // Meetings & business before old 2026-11-28 cutoff MUST be included dynamically!
        ClientMeeting cm1 = createClientMeeting(c1, rm1, "DYN-SHARED-" + tag, LocalDate.of(2026, 11, 10));
        ClientMeetingVerification v1 = createVerification(cm1, 1, true, VerificationStatus.VERIFIED, "YES", new BigDecimal("7000"), "SIP_STP_START");
        addItem(v1, "SIP_STP_START", new BigDecimal("4000.00"));
        addItem(v1, "CHANGE_OF_BROKER", new BigDecimal("3000.00"));

        ClientMeeting cm2 = createClientMeeting(c1, rm1, "DYN-LUMP-" + tag, LocalDate.of(2026, 11, 14));
        ClientMeetingVerification v2 = createVerification(cm2, 1, true, VerificationStatus.VERIFIED, "YES", null, "LUMP_SUM");
        addItem(v2, "LUMP_SUM", null); // missing amount

        Lead l = createLead(sc1, LeadStatus.CONTACTED, null, null);
        createLeadMeeting(l, sc1, "DYN-SHARED-" + tag, LocalDate.of(2026, 11, 11), MeetingLeadStatus.WORK_IN_PROGRESS);

        entityManager.flush();
        entityManager.clear();

        // 1. 15-day DAILY request (2026-11-05..2026-11-19) -> 15 buckets, NO WTD/YTD
        JsonNode daily15 = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .fromDate(LocalDate.of(2026, 11, 5))
                .toDate(LocalDate.of(2026, 11, 19))
                .granularity(AnalyticsGranularity.DAILY)
                .build());
        assertThat(daily15.path("scope").path("requestMode").asText()).isEqualTo("DYNAMIC");
        assertThat(daily15.path("scope").path("wtdFromDate").isNull()).isTrue();
        assertThat(daily15.path("scope").path("ytdFromDate").isNull()).isTrue();
        assertThat(daily15.path("businessGenerated").path("wtd").isNull()).isTrue();
        assertThat(daily15.path("businessGenerated").path("ytd").isNull()).isTrue();
        assertThat(daily15.path("buckets")).hasSize(15);

        JsonNode summary = daily15.path("rangeSummary");
        assertThat(summary.path("clientCreated").path("count").asLong()).isEqualTo(1L);
        assertThat(summary.path("clientCreated").path("missingOwnershipCount").asLong()).isGreaterThanOrEqualTo(1L);
        assertThat(summary.path("clientCreated").path("isComplete").asBoolean()).isFalse();
        assertThat(summary.path("meetingsConducted").path("clientMeetingsConducted").asLong()).isEqualTo(2L);
        assertThat(summary.path("meetingsConducted").path("leadMeetingsConducted").asLong()).isEqualTo(1L);
        assertThat(summary.path("meetingsConducted").path("combinedMeetingsConducted").asLong()).isEqualTo(3L);
        assertThat(summary.path("sipStart").path("amount").decimalValue()).isEqualByComparingTo("4000.00");
        assertThat(summary.path("sipStart").path("amountsComplete").asBoolean()).isTrue();
        assertThat(summary.path("sipStart").path("historicalCoverageStatus").asText()).isEqualTo("UNVERIFIED");
        assertThat(summary.path("sipStart").path("isComplete").asBoolean()).isFalse();
        assertThat(summary.path("sipStart").path("dataStatus").asText()).isEqualTo("HISTORICAL_COVERAGE_UNVERIFIED");
        assertThat(summary.path("sipStop").path("amount").isNull()).isTrue();
        assertThat(summary.path("sipStop").path("itemCount").asLong()).isEqualTo(0L);
        assertThat(summary.path("sipStop").path("amountsComplete").asBoolean()).isTrue();
        assertThat(summary.path("sipStop").path("historicalCoverageStatus").asText()).isEqualTo("UNVERIFIED");
        assertThat(summary.path("sipStop").path("isComplete").asBoolean()).isFalse();
        assertThat(summary.path("sipStop").path("dataStatus").asText()).isEqualTo("HISTORICAL_COVERAGE_UNVERIFIED");
        assertThat(summary.path("changeOfBroker").path("amount").decimalValue()).isEqualByComparingTo("3000.00");
        assertThat(summary.path("lumpsum").path("amount").isNull()).isTrue();
        assertThat(summary.path("lumpsum").path("amountsComplete").asBoolean()).isFalse();
        assertThat(summary.path("lumpsum").path("historicalCoverageStatus").asText()).isEqualTo("UNVERIFIED");
        assertThat(summary.path("lumpsum").path("isComplete").asBoolean()).isFalse();
        assertThat(summary.path("lumpsum").path("dataStatus").asText()).isEqualTo("INCOMPLETE_AMOUNTS_AND_UNVERIFIED_HISTORY");
        assertThat(summary.path("businessGeneratedTotal").path("amount").decimalValue()).isEqualByComparingTo("7000.00");
        assertThat(summary.path("businessGeneratedTotal").path("missingAmountCount").asLong()).isEqualTo(1L);
        assertThat(summary.path("businessGeneratedTotal").path("amountsComplete").asBoolean()).isFalse();
        assertThat(summary.path("businessGeneratedTotal").path("historicalCoverageStatus").asText()).isEqualTo("UNVERIFIED");
        assertThat(summary.path("businessGeneratedTotal").path("isComplete").asBoolean()).isFalse();
        assertThat(summary.path("businessGeneratedTotal").path("dataStatus").asText()).isEqualTo("INCOMPLETE_AMOUNTS_AND_UNVERIFIED_HISTORY");
        assertThat(daily15.path("dataCoverage").path("historicalBusinessCoverageComplete").asBoolean()).isFalse();
        assertThat(daily15.path("dataCoverage").path("historicalBusinessCoverageStatus").asText()).isEqualTo("UNVERIFIED");
        assertThat(daily15.path("warnings").toString()).contains("HISTORICAL_BUSINESS_COVERAGE_UNVERIFIED");

        // Bucket 2026-11-05 (before earliest observed record 2026-11-10): NOT zero+complete!
        JsonNode nov05 = daily15.path("buckets").get(0);
        assertThat(nov05.path("bucketKey").asText()).isEqualTo("2026-11-05");
        assertThat(nov05.path("sipStart").path("amount").isNull()).isTrue();
        assertThat(nov05.path("sipStart").path("amountsComplete").asBoolean()).isTrue();
        assertThat(nov05.path("sipStart").path("historicalCoverageStatus").asText()).isEqualTo("UNVERIFIED");
        assertThat(nov05.path("sipStart").path("isComplete").asBoolean()).isFalse();
        assertThat(nov05.path("sipStart").path("dataStatus").asText()).isEqualTo("HISTORICAL_COVERAGE_UNVERIFIED");
        assertThat(nov05.path("businessGeneratedTotal").path("amount").isNull()).isTrue();
        assertThat(nov05.path("businessGeneratedTotal").path("isComplete").asBoolean()).isFalse();

        // Bucket 2026-11-10 (on earliest observed record): preserves real verified amount, still UNVERIFIED history!
        JsonNode nov10 = daily15.path("buckets").get(5);
        assertThat(nov10.path("bucketKey").asText()).isEqualTo("2026-11-10");
        assertThat(nov10.path("sipStart").path("amount").decimalValue()).isEqualByComparingTo("4000.00");
        assertThat(nov10.path("sipStart").path("amountsComplete").asBoolean()).isTrue();
        assertThat(nov10.path("sipStart").path("historicalCoverageStatus").asText()).isEqualTo("UNVERIFIED");
        assertThat(nov10.path("sipStart").path("isComplete").asBoolean()).isFalse();
        assertThat(nov10.path("sipStart").path("dataStatus").asText()).isEqualTo("HISTORICAL_COVERAGE_UNVERIFIED");

        // Bucket 2026-11-11 (after earliest observed record, zero observed rows): NEVER falsely claimed as 0.00/COMPLETE!
        JsonNode nov11 = daily15.path("buckets").get(6);
        assertThat(nov11.path("bucketKey").asText()).isEqualTo("2026-11-11");
        assertThat(nov11.path("sipStart").path("amount").isNull()).isTrue();
        assertThat(nov11.path("sipStart").path("amountsComplete").asBoolean()).isTrue();
        assertThat(nov11.path("sipStart").path("historicalCoverageStatus").asText()).isEqualTo("UNVERIFIED");
        assertThat(nov11.path("sipStart").path("isComplete").asBoolean()).isFalse();
        assertThat(nov11.path("sipStart").path("dataStatus").asText()).isEqualTo("HISTORICAL_COVERAGE_UNVERIFIED");

        // Bucket 2026-11-14 (both missing amount AND unverified history): non-masking combined status!
        JsonNode nov14 = daily15.path("buckets").get(9);
        assertThat(nov14.path("bucketKey").asText()).isEqualTo("2026-11-14");
        assertThat(nov14.path("lumpsum").path("amount").isNull()).isTrue();
        assertThat(nov14.path("lumpsum").path("amountsComplete").asBoolean()).isFalse();
        assertThat(nov14.path("lumpsum").path("historicalCoverageStatus").asText()).isEqualTo("UNVERIFIED");
        assertThat(nov14.path("lumpsum").path("dataStatus").asText()).isEqualTo("INCOMPLETE_AMOUNTS_AND_UNVERIFIED_HISTORY");

        // Reconcile every bucket against rangeSummary
        long sumItems = 0L;
        long sumMissing = 0L;
        BigDecimal sumAmt = BigDecimal.ZERO;
        for (JsonNode b : daily15.path("buckets")) {
            JsonNode tot = b.path("businessGeneratedTotal");
            sumItems += tot.path("itemCount").asLong();
            sumMissing += tot.path("missingAmountCount").asLong();
            if (!tot.path("amount").isNull()) {
                sumAmt = sumAmt.add(tot.path("amount").decimalValue());
            }
        }
        assertThat(sumItems).isEqualTo(summary.path("businessGeneratedTotal").path("itemCount").asLong());
        assertThat(sumMissing).isEqualTo(summary.path("businessGeneratedTotal").path("missingAmountCount").asLong());
        assertThat(sumAmt).isEqualByComparingTo(summary.path("businessGeneratedTotal").path("amount").decimalValue());

        // 2. 43-day WEEKLY request (partial first/last weeks) -> 7 buckets
        JsonNode weekly43 = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .fromDate(LocalDate.of(2026, 11, 4))
                .toDate(LocalDate.of(2026, 12, 16))
                .granularity(AnalyticsGranularity.WEEKLY)
                .build());
        assertThat(weekly43.path("buckets")).hasSize(7);
        assertThat(weekly43.path("buckets").get(0).path("isPartial").asBoolean()).isTrue();
        assertThat(weekly43.path("buckets").get(6).path("isPartial").asBoolean()).isTrue();

        // 3. 26-week WEEKLY & 52-week WEEKLY & 2-year MONTHLY
        JsonNode weekly26 = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .fromDate(LocalDate.of(2026, 6, 1))
                .toDate(LocalDate.of(2026, 11, 29))
                .granularity(AnalyticsGranularity.WEEKLY)
                .build());
        assertThat(weekly26.path("buckets")).hasSize(26);

        JsonNode weekly52 = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .fromDate(LocalDate.of(2025, 12, 29))
                .toDate(LocalDate.of(2026, 12, 27))
                .granularity(AnalyticsGranularity.WEEKLY)
                .build());
        assertThat(weekly52.path("buckets")).hasSize(52);

        JsonNode monthly2y = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .fromDate(LocalDate.of(2025, 1, 1))
                .toDate(LocalDate.of(2026, 12, 31))
                .granularity(AnalyticsGranularity.MONTHLY)
                .build());
        assertThat(monthly2y.path("buckets")).hasSize(24);

        // 4. Scoped RM / SC filtering + cross-team 403
        JsonNode scScoped = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .fromDate(LocalDate.of(2026, 11, 5))
                .toDate(LocalDate.of(2026, 11, 19))
                .granularity(AnalyticsGranularity.WEEKLY)
                .scEmployeeIds(java.util.List.of(sc1.getId()))
                .build());
        assertThat(scScoped.path("scope").path("scopeMode").asText()).isEqualTo("SELECTED_SC");
        assertThat(scScoped.path("rangeSummary").path("meetingsConducted").path("clientMeetingsConducted").asLong()).isEqualTo(0L);
        assertThat(scScoped.path("rangeSummary").path("meetingsConducted").path("leadMeetingsConducted").asLong()).isEqualTo(1L);

        UserDetails tlUd = customUserDetailsService.loadUserByUsername(rmTl.getEmployeeCode());
        mockMvc.perform(post(ANALYTICS_URL)
                        .with(user(tlUd))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(RmTlAnalyticsRequest.builder()
                                .fromDate(LocalDate.of(2026, 11, 5))
                                .toDate(LocalDate.of(2026, 11, 19))
                                .granularity(AnalyticsGranularity.DAILY)
                                .rmEmployeeId(otherRm.getId())
                                .build())))
                .andExpect(status().isForbidden());

        // Save actual serialized dynamic response sample
        java.nio.file.Files.writeString(
                java.nio.file.Path.of("target/rm-tl-analytics-dynamic-sample.json"),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(daily15)
        );
    }

    @Test
    @DisplayName("Regression (MySQL 1271): mixed collations across client_meetings & meetings UNION ALL preserve monthly source-aware distinct counts")
    void conductedMeetingsMixedCollationAndMonthlyGrouping() throws Exception {
        Client c = createClient(rm1, LocalDate.of(2026, 9, 1));
        Lead l = createLead(rm1, LeadStatus.CONTACTED, null, null);
        Lead lSc = createLead(sc1, LeadStatus.CONTACTED, null, null);

        // Oct 2026: 1 client meeting + 1 lead meeting (distinct codes)
        createClientMeeting(c, rm1, "OCT-CM-" + tag, LocalDate.of(2026, 10, 5));
        createLeadMeeting(l, rm1, "OCT-LM-" + tag, LocalDate.of(2026, 10, 12), MeetingLeadStatus.WORK_IN_PROGRESS);

        // Nov 2026: shared code across client & lead (must NOT collide), plus 1 extra lead meeting on SC
        createClientMeeting(c, rm1, "MIX-" + tag, LocalDate.of(2026, 11, 8));
        createLeadMeeting(l, rm1, "MIX-" + tag, LocalDate.of(2026, 11, 9), MeetingLeadStatus.WORK_IN_PROGRESS);
        createLeadMeeting(lSc, sc1, "NOV-SC-" + tag, LocalDate.of(2026, 11, 15), MeetingLeadStatus.WORK_IN_PROGRESS);

        // Excluded meetings: NOT_CONDUCTED client meeting & INACTIVE lead meeting
        seq++;
        clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("EXCL-CM-" + tag)
                .meetingNumber((int) seq)
                .client(c)
                .assignedEmployee(rm1)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(LocalDate.of(2026, 11, 10))
                .meetingTime(LocalTime.of(10, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.NOT_CONDUCTED)
                .businessGenerated("NO")
                .verifiedByPc(false)
                .build());
        seq++;
        meetingRepository.save(Meeting.builder()
                .meetingCode("EXCL-LM-" + tag)
                .meetingNumber((int) seq)
                .meetingType(MeetingType.INTRO)
                .lead(l)
                .assignedEmployee(rm1)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(LocalDate.of(2026, 11, 11))
                .meetingTime(LocalTime.of(11, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .leadStatus(MeetingLeadStatus.WORK_IN_PROGRESS)
                .status(Status.INACTIVE)
                .build());

        // Excluded out-of-scope meeting
        Client cOther = createClient(otherRm, LocalDate.of(2026, 9, 1));
        createClientMeeting(cOther, otherRm, "OTHER-" + tag, LocalDate.of(2026, 11, 14));

        entityManager.flush();
        entityManager.clear();

        // 1. End-to-end API verification across both RM and SC (same payload shape as frontend)
        JsonNode data = postAnalytics(rmTl, RmTlAnalyticsRequest.builder()
                .year(2026)
                .anchorDate(LocalDate.of(2026, 12, 28))
                .rmEmployeeIds(java.util.List.of(rm1.getId()))
                .scEmployeeIds(java.util.List.of(sc1.getId()))
                .build());

        JsonNode oct = data.path("meetingConductedTrendMonthly").get(9);
        assertThat(oct.path("month").asText()).isEqualTo("2026-10");
        assertThat(oct.path("distinctClientMeetings").asLong()).isEqualTo(1L);
        assertThat(oct.path("distinctLeadMeetings").asLong()).isEqualTo(1L);
        assertThat(oct.path("distinctCombinedMeetings").asLong()).isEqualTo(2L);

        JsonNode nov = data.path("meetingConductedTrendMonthly").get(10);
        assertThat(nov.path("month").asText()).isEqualTo("2026-11");
        assertThat(nov.path("distinctClientMeetings").asLong()).isEqualTo(1L);
        assertThat(nov.path("distinctLeadMeetings").asLong()).isEqualTo(2L);
        assertThat(nov.path("distinctCombinedMeetings").asLong()).isEqualTo(3L);

        // 2. Direct MySQL execution forcing opposite collations (utf8mb4_unicode_ci vs utf8mb4_0900_ai_ci)
        //    to reproduce production's V48 vs V6 collation mismatch and prove Error 1271 cannot occur.
        @SuppressWarnings("unchecked")
        java.util.List<Object[]> mixedRows = entityManager.createNativeQuery(
                        "SELECT u.month_key, "
                                + "COUNT(DISTINCT CASE WHEN u.src = 'CLIENT' THEN u.src_key END) AS client_cnt, "
                                + "COUNT(DISTINCT CASE WHEN u.src = 'LEAD' THEN u.src_key END) AS lead_cnt, "
                                + "COUNT(DISTINCT u.src_key) AS combined_cnt "
                                + "FROM ("
                                + "  SELECT CONVERT(DATE_FORMAT(cm.meeting_date, '%Y-%m') USING utf8mb4) COLLATE utf8mb4_unicode_ci AS month_key, "
                                + "         CONVERT('CLIENT' USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src, "
                                + "         CONVERT(CONCAT('CLIENT:', COALESCE(NULLIF(TRIM(cm.meeting_code COLLATE utf8mb4_unicode_ci), ''), CONCAT('ID-', cm.id))) USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src_key "
                                + "  FROM client_meetings cm "
                                + "  WHERE cm.is_deleted = 0 AND cm.meeting_status = 'COMPLETED' AND cm.meeting_conducted = 'CONDUCTED' "
                                + "    AND cm.meeting_mode IN ('PHYSICAL','ONLINE','PHONE') "
                                + "    AND cm.assigned_employee_id IN (:rmId, :scId) "
                                + "    AND cm.meeting_date BETWEEN '2026-01-01' AND '2026-12-28' "
                                + "  UNION ALL "
                                + "  SELECT CONVERT(DATE_FORMAT(m.meeting_date, '%Y-%m') USING utf8mb4) COLLATE utf8mb4_unicode_ci AS month_key, "
                                + "         CONVERT('LEAD' USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src, "
                                + "         CONVERT(CONCAT('LEAD:', COALESCE(NULLIF(TRIM(m.meeting_code COLLATE utf8mb4_0900_ai_ci), ''), CONCAT('ID-', m.id))) USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src_key "
                                + "  FROM meetings m "
                                + "  WHERE m.is_deleted = 0 AND m.status = 'ACTIVE' AND m.meeting_status = 'COMPLETED' AND m.meeting_conducted = 'CONDUCTED' "
                                + "    AND m.meeting_mode IN ('PHYSICAL','ONLINE','PHONE') "
                                + "    AND m.assigned_employee_id IN (:rmId, :scId) "
                                + "    AND m.meeting_date BETWEEN '2026-01-01' AND '2026-12-28'"
                                + ") u "
                                + "GROUP BY u.month_key "
                                + "ORDER BY u.month_key ASC")
                .setParameter("rmId", rm1.getId())
                .setParameter("scId", sc1.getId())
                .getResultList();

        assertThat(mixedRows).hasSize(2);
        assertThat(mixedRows.get(0)[0].toString()).isEqualTo("2026-10");
        assertThat(((Number) mixedRows.get(0)[1]).longValue()).isEqualTo(1L);
        assertThat(((Number) mixedRows.get(0)[2]).longValue()).isEqualTo(1L);
        assertThat(((Number) mixedRows.get(0)[3]).longValue()).isEqualTo(2L);
        assertThat(mixedRows.get(1)[0].toString()).isEqualTo("2026-11");
        assertThat(((Number) mixedRows.get(1)[1]).longValue()).isEqualTo(1L);
        assertThat(((Number) mixedRows.get(1)[2]).longValue()).isEqualTo(2L);
        assertThat(((Number) mixedRows.get(1)[3]).longValue()).isEqualTo(3L);
    }
}
