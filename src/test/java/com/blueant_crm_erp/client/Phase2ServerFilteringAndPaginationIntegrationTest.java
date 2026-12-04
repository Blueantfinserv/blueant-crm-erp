package com.blueant_crm_erp.client;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.dto.request.ClientMeetingVerificationSearchRequest;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.client.entity.ClientMeetingVerificationBusinessItem;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.repository.ClientMeetingRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingVerificationBusinessItemRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingVerificationRepository;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.lead.enums.*;
import com.blueant_crm_erp.lead.repository.LeadRepository;
import com.blueant_crm_erp.meeting.dto.request.MeetingSearchRequest;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.enums.*;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.repository.MeetingVerificationRepository;
import com.blueant_crm_erp.permission.entity.Permission;
import com.blueant_crm_erp.permission.repository.PermissionRepository;
import com.blueant_crm_erp.role.entity.Role;
import com.blueant_crm_erp.role.entity.RolePermission;
import com.blueant_crm_erp.role.repository.RolePermissionRepository;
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
import jakarta.persistence.EntityManagerFactory;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.SQL=DEBUG"
})
public class Phase2ServerFilteringAndPaginationIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private DataSource dataSource;
    @Autowired private UserDetailsService customUserDetailsService;

    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private RolePermissionRepository rolePermissionRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private DesignationRepository designationRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private PermissionRepository permissionRepository;
    @Autowired private LeadRepository leadRepository;
    @Autowired private MeetingRepository meetingRepository;
    @Autowired private MeetingVerificationRepository meetingVerificationRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private ClientMeetingRepository clientMeetingRepository;
    @Autowired private ClientMeetingVerificationRepository clientMeetingVerificationRepository;
    @Autowired private ClientMeetingVerificationBusinessItemRepository businessItemRepository;

    private String batchTag;
    private Team defaultTeam;
    private User pcUser;
    private User adminUser;
    private User rm1User;
    private User rm2User;
    private User scUser;
    private User smUser;
    private UserDetails pcPrincipal;
    private UserDetails adminPrincipal;
    private UserDetails rm1Principal;
    private UserDetails scPrincipal;

    private LocalDate baseDate;
    private LocalDate boundaryDate;

    @BeforeEach
    void setUp() throws Exception {
        try (Connection conn = dataSource.getConnection()) {
            String catalog = conn.getCatalog();
            if (!"blueant_crm_test".equalsIgnoreCase(catalog)) {
                throw new IllegalStateException("SAFETY ABORT: Expected blueant_crm_test but connected to " + catalog);
            }
        }

        batchTag = "P2F_" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        baseDate = LocalDate.of(2026, 11, 10);
        boundaryDate = LocalDate.of(2026, 11, 15);

        Department salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES)
                .orElseGet(() -> departmentRepository.save(Department.builder()
                        .code(BootstrapConstants.DEPT_SALES).name("Sales").status(Status.ACTIVE).build()));
        Department crmDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_CRM)
                .orElseGet(() -> departmentRepository.save(Department.builder()
                        .code(BootstrapConstants.DEPT_CRM).name("CRM").status(Status.ACTIVE).build()));

        defaultTeam = teamRepository.findByTeamCodeIgnoreCase(BootstrapConstants.TEAM_ST1)
                .orElseGet(() -> teamRepository.save(Team.builder()
                        .teamCode("TEAM_P2_" + batchTag)
                        .teamName("Phase2 Team")
                        .department(salesDept)
                        .status(Status.ACTIVE)
                        .build()));

        pcUser = createTestUser("PC_" + batchTag, "PcFirst", "PcLast",
                BootstrapConstants.ROLE_PC_COORDINATOR, BootstrapConstants.DESIG_PC, crmDept, 4,
                "MEETING_VERIFY", "MEETING_READ");
        adminUser = createTestUser("ADM_" + batchTag, "AdmFirst", "AdmLast",
                BootstrapConstants.ROLE_ADMIN, BootstrapConstants.DESIG_BH, crmDept, 1,
                "MEETING_VERIFY", "MEETING_READ", "MEETING_UPDATE");
        rm1User = createTestUser("RM1_" + batchTag, "Aarav", "Sharma",
                BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, BootstrapConstants.DESIG_RM, salesDept, 4,
                "MEETING_UPDATE", "MEETING_READ");
        rm2User = createTestUser("RM2_" + batchTag, "Zoya", "Verma",
                BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, BootstrapConstants.DESIG_RM, salesDept, 4,
                "MEETING_UPDATE", "MEETING_READ");
        scUser = createTestUser("SC1_" + batchTag, "Karan", "Mehta",
                BootstrapConstants.ROLE_SALES_COORDINATOR, BootstrapConstants.DESIG_SC, salesDept, 4,
                "MEETING_UPDATE", "MEETING_READ");
        smUser = createTestUser("SM1_" + batchTag, "Vikram", "Kapoor",
                BootstrapConstants.ROLE_SALES_MANAGER, BootstrapConstants.DESIG_SM, salesDept, 2,
                "MEETING_UPDATE", "MEETING_READ");

        pcPrincipal = customUserDetailsService.loadUserByUsername(pcUser.getEmployeeCode());
        adminPrincipal = customUserDetailsService.loadUserByUsername(adminUser.getEmployeeCode());
        rm1Principal = customUserDetailsService.loadUserByUsername(rm1User.getEmployeeCode());
        scPrincipal = customUserDetailsService.loadUserByUsername(scUser.getEmployeeCode());

        seedProspectData();
        seedClientData();
    }

    private User createTestUser(
            String empCode, String firstName, String lastName,
            String roleCode, String desigCode, Department dept, int level, String... perms) {
        Role role = roleRepository.findByCodeIgnoreCase(roleCode)
                .orElseGet(() -> roleRepository.save(Role.builder()
                        .code(roleCode).name(roleCode).status(Status.ACTIVE).systemRole(true).defaultRole(false).build()));
        for (String permCode : perms) {
            Permission perm = permissionRepository.findByCodeIgnoreCase(permCode)
                    .orElseGet(() -> permissionRepository.save(Permission.builder()
                            .code(permCode).name(permCode).module("TEST").displayOrder(1).status(Status.ACTIVE).build()));
            if (!rolePermissionRepository.existsByRoleIdAndPermissionId(role.getId(), perm.getId())) {
                rolePermissionRepository.save(RolePermission.builder().role(role).permission(perm).build());
            }
        }
        Designation desig = designationRepository.findByCodeIgnoreCase(desigCode)
                .orElseGet(() -> designationRepository.save(Designation.builder()
                        .code(desigCode).name(desigCode).department(dept).hierarchyLevel(level).status(Status.ACTIVE).build()));
        String uniquePart = UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        return userRepository.save(User.builder()
                .employeeCode(empCode)
                .email((empCode + "_" + uniquePart + "@blueant.com").toLowerCase())
                .password("$2a$10$dummyHashedPasswordForTestEnvironment")
                .firstName(firstName)
                .lastName(lastName)
                .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                .status(Status.ACTIVE)
                .accountEnabled(true)
                .role(role)
                .designation(desig)
                .department(dept)
                .team(defaultTeam)
                .gender(Gender.MALE)
                .deleted(false)
                .build());
    }

    private Lead createLead(String suffix, String clientName, String mobile, String altMobile, User owner) {
        return leadRepository.save(Lead.builder()
                .leadCode("LD-" + batchTag + "-" + suffix)
                .uniqueLeadId(UUID.randomUUID().toString())
                .clientName(clientName)
                .mobileNumber(mobile)
                .alternateNumber(altMobile)
                .location("Delhi")
                .leadSource(LeadSource.FIELD_VISIT)
                .leadType(LeadType.MUTUAL_FUND)
                .priority(LeadPriority.MEDIUM)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .leadStatus(LeadStatus.WORK_IN_PROGRESS)
                .leadStage(LeadStage.FOLLOW_UP)
                .assignedSalesPerson(owner)
                .build());
    }

    private void seedProspectData() {
        // P1: RM1, INTRO, Title Alpha, COMPLETED, CONDUCTED, VERIFIED, verifiedAt=boundaryDate 23:59:59, meetingDate=baseDate+5, nextMeetingDate=baseDate+20, aloneWith=SOMEONE
        Meeting p1 = meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + batchTag + "-P1")
                .meetingNumber(1)
                .meetingType(MeetingType.INTRO)
                .meetingTitle(batchTag + " Portfolio Review")
                .lead(createLead("P1", batchTag + " Alpha%Tag Client 100", "9111111101", "8888888801", rm1User))
                .assignedEmployee(rm1User)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate.plusDays(5))
                .meetingTime(LocalTime.of(10, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .status(Status.ACTIVE)
                .aloneWith("SELF")
                .meetingRemarks("Sales RM remark P1")
                .verificationRemarks("PC verified remark P1")
                .nextMeetingDate(baseDate.plusDays(20))
                .build());
        meetingVerificationRepository.save(MeetingVerification.builder()
                .meeting(p1)
                .verificationStatus(VerificationStatus.VERIFIED)
                .verifiedBy(pcUser.getEmployeeCode())
                .verifiedAt(boundaryDate.atTime(23, 59, 59))
                .aloneWith("SOMEONE")
                .personName("Advisor Spouse")
                .position("Spouse")
                .build());

        // P2: RM2, FOLLOW_UP, Title Beta, NOT_CONDUCTED, NOT_CONDUCTED, PENDING, meetingDate=baseDate+1, nextMeetingDate=baseDate+10, aloneWith=SELF
        Meeting p2 = meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + batchTag + "-P2")
                .meetingNumber(2)
                .meetingType(MeetingType.FOLLOW_UP)
                .meetingTitle(batchTag + " SIP Discussion")
                .lead(createLead("P2", batchTag + " Beta_Client", "9111111102", null, rm2User))
                .assignedEmployee(rm2User)
                .meetingMode(MeetingMode.ONLINE)
                .meetingDate(baseDate.plusDays(1))
                .meetingStatus(MeetingStatus.NOT_CONDUCTED)
                .meetingConducted(MeetingConductStatus.NOT_CONDUCTED)
                .status(Status.ACTIVE)
                .aloneWith("SELF")
                .meetingRemarks("Sales RM remark P2")
                .nextMeetingDate(baseDate.plusDays(10))
                .build());
        meetingVerificationRepository.save(MeetingVerification.builder()
                .meeting(p2)
                .verificationStatus(VerificationStatus.PENDING)
                .aloneWith("SELF")
                .build());

        // P3: SC, FOLLOW_UP, COMPLETED, CONDUCTED, REJECTED, verifiedAt=boundaryDate+1 00:00:00 (outside <= boundaryDate!)
        Meeting p3 = meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + batchTag + "-P3")
                .meetingNumber(3)
                .meetingType(MeetingType.FOLLOW_UP)
                .meetingTitle(batchTag + " Closure Plan")
                .lead(createLead("P3", batchTag + " Gamma Zeta", "9111111103", null, scUser))
                .assignedEmployee(scUser)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate.plusDays(3))
                .meetingTime(LocalTime.of(15, 0))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .status(Status.ACTIVE)
                .aloneWith("SELF")
                .meetingRemarks("Sales SC remark P3")
                .verificationRemarks("REJECTED: Incomplete KYC")
                .nextMeetingDate(baseDate.plusDays(15))
                .build());
        meetingVerificationRepository.save(MeetingVerification.builder()
                .meeting(p3)
                .verificationStatus(VerificationStatus.REJECTED)
                .rejectionReason("Incomplete KYC")
                .verifiedBy(pcUser.getEmployeeCode())
                .verifiedAt(boundaryDate.plusDays(1).atStartOfDay())
                .aloneWith("SELF")
                .build());

        // P4: RM1, COMPLETED, verification == null (legacy/unverified row; tests LEFT JOIN when sorting by verifiedAt)
        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + batchTag + "-P4")
                .meetingNumber(4)
                .meetingType(MeetingType.INTRO)
                .meetingTitle(batchTag + " Unverified Completed")
                .lead(createLead("P4", batchTag + " Unverified Lead", "9111111104", null, rm1User))
                .assignedEmployee(rm1User)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate.plusDays(2))
                .meetingTime(LocalTime.of(11, 30))
                .meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .status(Status.ACTIVE)
                .aloneWith("SELF")
                .meetingRemarks("Sales RM remark P4")
                .nextMeetingDate(baseDate.plusDays(12))
                .build());

        // P5: RM1, SCHEDULED, verification == null (must NOT appear in COMPLETED date-only search!)
        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + batchTag + "-P5")
                .meetingNumber(5)
                .meetingType(MeetingType.INTRO)
                .meetingTitle(batchTag + " Scheduled Only")
                .lead(createLead("P5", batchTag + " Scheduled Lead", "9111111105", null, rm1User))
                .assignedEmployee(rm1User)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate.plusDays(5))
                .meetingTime(LocalTime.of(16, 0))
                .meetingStatus(MeetingStatus.SCHEDULED)
                .meetingConducted(MeetingConductStatus.NOT_CONDUCTED)
                .status(Status.ACTIVE)
                .nextMeetingDate(baseDate.plusDays(25))
                .build());
    }

    private void seedClientData() {
        // C1: RM1, clientCode="CLCODE_" + batchTag + "_1", COMPLETED, CONDUCTED, VERIFIED, verifiedAt=boundaryDate 00:00:00, aloneWith=SOMEONE
        Client c1 = clientRepository.save(Client.builder()
                .clientCode("CLCODE_" + batchTag + "_1")
                .clientName(batchTag + " Client One 100%")
                .mobileNumber("9222222201")
                .alternateMobileNumber("7777777701")
                .location("Delhi").clinicAddress("A1").clientStatus(ClientStatus.ACTIVE).salesPerson(rm1User).build());
        ClientMeeting cm1 = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("CLM-" + batchTag + "-C1").meetingNumber(1).client(c1).assignedEmployee(rm1User)
                .meetingMode(MeetingMode.PHYSICAL).meetingDate(baseDate.plusDays(4)).meetingTime(LocalTime.of(10, 0))
                .meetingStatus(MeetingStatus.COMPLETED).meetingConducted(MeetingConductStatus.CONDUCTED)
                .businessGenerated("YES").remarks("RM meeting remarks C1")
                .nextPlanDate(baseDate.plusDays(20)).nextPlanTime(LocalTime.of(11, 30)).verifiedByPc(true).build());
        // Attempt 1 historical (isCurrent=false)
        clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(cm1).attemptNumber(1).isCurrent(false).verificationStatus(VerificationStatus.REJECTED)
                .rejectionReason("Old rejected attempt").verifiedBy(pcUser.getEmployeeCode())
                .verifiedAt(boundaryDate.minusDays(2).atTime(12, 0)).build());
        // Attempt 2 current (isCurrent=true)
        ClientMeetingVerification v1 = clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(cm1).attemptNumber(2).isCurrent(true).verificationStatus(VerificationStatus.VERIFIED)
                .aloneWith("SOMEONE").personName("Director").position("DIRECTOR").businessGenerated("YES")
                .remarks("PC verification remark C1").verifiedBy(pcUser.getEmployeeCode())
                .verifiedAt(boundaryDate.atStartOfDay()).nextFollowupDate(cm1.getNextPlanDate()).build());
        businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                .verification(v1).businessType("SIP STP Start").amount(new BigDecimal("10000.00")).build());

        // C2: SC1, NOT_CONDUCTED, PENDING, aloneWith=SELF on ClientMeeting (cmv.aloneWith null), nextPlanDate=baseDate+10
        Client c2 = clientRepository.save(Client.builder()
                .clientCode("CLCODE_" + batchTag + "_2")
                .clientName(batchTag + " Client Two")
                .mobileNumber("9222222202").location("Mumbai").clinicAddress("A2").clientStatus(ClientStatus.ACTIVE).salesPerson(scUser).build());
        ClientMeeting cm2 = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("CLM-" + batchTag + "-C2").meetingNumber(1).client(c2).assignedEmployee(scUser)
                .meetingMode(MeetingMode.ONLINE).meetingDate(baseDate.plusDays(1))
                .meetingStatus(MeetingStatus.NOT_CONDUCTED).meetingConducted(MeetingConductStatus.NOT_CONDUCTED)
                .businessGenerated("NO").aloneWith("SELF").remarks("SC meeting remarks C2")
                .nextPlanDate(baseDate.plusDays(10)).verifiedByPc(false).build());
        clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(cm2).attemptNumber(1).isCurrent(true).verificationStatus(VerificationStatus.PENDING)
                .nextFollowupDate(cm2.getNextPlanDate()).build());

        // C3: RM2, CONDUCTED, REJECTED, verifiedAt=boundaryDate+1 00:00:00 (excluded when <= boundaryDate!), biz item = Term Plan
        Client c3 = clientRepository.save(Client.builder()
                .clientCode("CLCODE_" + batchTag + "_3")
                .clientName(batchTag + " Client Three")
                .mobileNumber("9222222203").location("Pune").clinicAddress("A3").clientStatus(ClientStatus.ACTIVE).salesPerson(rm2User).build());
        ClientMeeting cm3 = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("CLM-" + batchTag + "-C3").meetingNumber(1).client(c3).assignedEmployee(rm2User)
                .meetingMode(MeetingMode.PHYSICAL).meetingDate(baseDate.plusDays(2)).meetingTime(LocalTime.of(14, 0))
                .meetingStatus(MeetingStatus.COMPLETED).meetingConducted(MeetingConductStatus.CONDUCTED)
                .businessGenerated("YES").aloneWith("SELF").remarks("RM2 meeting remarks C3")
                .nextPlanDate(baseDate.plusDays(14)).verifiedByPc(false).build());
        ClientMeetingVerification v3 = clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(cm3).attemptNumber(1).isCurrent(true).verificationStatus(VerificationStatus.REJECTED)
                .rejectionReason("Missing proof").verifiedBy(pcUser.getEmployeeCode())
                .verifiedAt(boundaryDate.plusDays(1).atStartOfDay()).nextFollowupDate(cm3.getNextPlanDate()).build());
        businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                .verification(v3).businessType("Term Insurance").amount(new BigDecimal("50000.00")).build());

        // C4: Owned by PC_COORDINATOR (DESIG_PC) — must NEVER match employeeRoles=[SC]!
        Client c4 = clientRepository.save(Client.builder()
                .clientCode("CLCODE_" + batchTag + "_4")
                .clientName(batchTag + " PC Owned Client")
                .mobileNumber("9222222204").location("Delhi").clinicAddress("A4").clientStatus(ClientStatus.ACTIVE).salesPerson(pcUser).build());
        ClientMeeting cm4 = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("CLM-" + batchTag + "-C4").meetingNumber(1).client(c4).assignedEmployee(pcUser)
                .meetingMode(MeetingMode.PHYSICAL).meetingDate(baseDate.plusDays(3)).meetingTime(LocalTime.of(12, 0))
                .meetingStatus(MeetingStatus.COMPLETED).meetingConducted(MeetingConductStatus.CONDUCTED)
                .businessGenerated("NO").aloneWith("SELF").remarks("PC meeting remarks C4")
                .nextPlanDate(baseDate.plusDays(12)).verifiedByPc(true).build());
        clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(cm4).attemptNumber(1).isCurrent(true).verificationStatus(VerificationStatus.VERIFIED)
                .aloneWith("SELF").verifiedBy(adminUser.getEmployeeCode())
                .verifiedAt(boundaryDate.atTime(15, 0)).nextFollowupDate(cm4.getNextPlanDate()).build());
    }

    private Statistics resetStats() {
        SessionFactory sf = entityManagerFactory.unwrap(SessionFactory.class);
        Statistics stats = sf.getStatistics();
        stats.setStatisticsEnabled(true);
        stats.clear();
        return stats;
    }

    @Test
    @DisplayName("P2-01..P2-10: Prospect server-side filtering, unsorted ID tie-breaker, date-only defaults, DTOs, sorting & stats")
    void prospectSearchPhase2Suite() throws Exception {
        // P2-04a: Unsorted Prospect pagination -> id DESC only (no meetingDate default sort) & null verification preserved
        MeetingSearchRequest baseReq = MeetingSearchRequest.builder().keyword(batchTag).build();
        Statistics stats = resetStats();
        MvcResult defaultRes = mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "0").param("size", "10")
                        .with(user(adminPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(baseReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3)) // P1, P3, P4 (P2=NOT_CONDUCTED, P5=SCHEDULED excluded by default)
                .andExpect(jsonPath("$.data.sort").value("id: DESC"))
                .andReturn();
        assertThat(stats.getEntityFetchCount()).isZero();
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(2L);

        JsonNode defaultContent = objectMapper.readTree(defaultRes.getResponse().getContentAsString()).path("data").path("content");
        // Since unsorted = id DESC, P4 (inserted last of P1,P3,P4) comes before P3 before P1 (even though P1 has later meetingDate!)
        assertThat(defaultContent.get(0).path("meetingCode").asText()).isEqualTo("MTG-" + batchTag + "-P4");
        assertThat(defaultContent.get(1).path("meetingCode").asText()).isEqualTo("MTG-" + batchTag + "-P3");
        assertThat(defaultContent.get(2).path("meetingCode").asText()).isEqualTo("MTG-" + batchTag + "-P1");

        // P2-07: Check preserved assignedEmployeeName (firstName) + additive assignedEmployeeFullName + snapshot fields on P1
        JsonNode p1Dto = defaultContent.get(2);
        assertThat(p1Dto.path("assignedEmployeeName").asText()).isEqualTo("Aarav");
        assertThat(p1Dto.path("assignedEmployeeFullName").asText()).isEqualTo("Aarav Sharma");
        assertThat(p1Dto.path("mobileNumber").asText()).isEqualTo("9111111101");
        assertThat(p1Dto.path("employeeCode").asText()).isEqualTo(rm1User.getEmployeeCode());
        assertThat(p1Dto.path("employeeRole").asText()).isEqualTo("RM");
        assertThat(p1Dto.path("meetingWith").asText()).isEqualTo("SOMEONE_ELSE");
        assertThat(p1Dto.path("verifiedBy").asText()).isEqualTo(pcUser.getEmployeeCode());
        assertThat(p1Dto.path("verificationRemarks").asText()).isEqualTo("PC verified remark P1");
        assertThat(p1Dto.path("meetingRemarks").asText()).isEqualTo("Sales RM remark P1");

        // P2-04b: Date-only filter (fromDate/toDate without verification filter) keeps COMPLETED + ACTIVE only (excludes P2 & P5)
        MeetingSearchRequest dateOnlyReq = MeetingSearchRequest.builder()
                .keyword(batchTag)
                .fromDate(baseDate.plusDays(1))
                .toDate(baseDate.plusDays(5))
                .build();
        mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "0").param("size", "10")
                        .with(user(adminPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dateOnlyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3)); // P1, P3, P4 only

        // P2-01 + P2-02: Multi-select OR & cross-field AND + SC excluding PC_COORDINATOR
        MeetingSearchRequest multiReq = MeetingSearchRequest.builder()
                .keyword(batchTag)
                .employeeCodes(List.of(rm1User.getEmployeeCode(), rm2User.getEmployeeCode(), pcUser.getEmployeeCode()))
                .employeeRoles(List.of(SalesRole.RM, SalesRole.SC))
                .verificationStatuses(List.of(VerificationStatus.VERIFIED, VerificationStatus.PENDING))
                .meetingTypes(List.of(MeetingType.INTRO, MeetingType.FOLLOW_UP))
                .meetingConducted(List.of(MeetingConductStatus.CONDUCTED, MeetingConductStatus.NOT_CONDUCTED))
                .aloneWith(List.of("SELF", "SOMEONE_ELSE"))
                .nextPlanFromDate(baseDate.plusDays(9))
                .nextPlanToDate(baseDate.plusDays(21))
                .build();
        mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "0").param("size", "10")
                        .with(user(adminPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(multiReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2)); // P1 and P2

        // P2-09: IST verifiedAt half-open range: boundaryDate 23:59:59 (P1) included, boundaryDate+1 00:00:00 (P3) excluded
        MeetingSearchRequest verifiedRangeReq = MeetingSearchRequest.builder()
                .keyword(batchTag)
                .verifiedFromDate(boundaryDate)
                .verifiedToDate(boundaryDate)
                .build();
        mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "0").param("size", "10")
                        .with(user(adminPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifiedRangeReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].meetingCode").value("MTG-" + batchTag + "-P1"));

        // P2-05: Sorting by nullable verifiedAt retains P4 (verification == null) via LEFT JOIN!
        mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "0").param("size", "10")
                        .param("sort", "verifiedAt,desc")
                        .with(user(adminPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(baseReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.sort").value("verifiedAt: DESC,id: DESC"));

        // P2-06: Wildcard escaping ('%Tag' literal) & NO alternateNumber leak
        MeetingSearchRequest pctReq = MeetingSearchRequest.builder().keyword(batchTag + " Alpha%Tag").build();
        mockMvc.perform(post("/v1/meetings/search")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pctReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].meetingCode").value("MTG-" + batchTag + "-P1"));

        // Ensure '_' in keyword is treated literally (not matching 'Alpha%Tag' where 'AlphaX' could match '_')
        MeetingSearchRequest underReq = MeetingSearchRequest.builder()
                .keyword(batchTag + " Beta_Client")
                .verificationStatuses(List.of(VerificationStatus.PENDING))
                .build();
        mockMvc.perform(post("/v1/meetings/search")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(underReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].meetingCode").value("MTG-" + batchTag + "-P2"));

        MeetingSearchRequest altPhoneReq = MeetingSearchRequest.builder().keyword("8888888801").build();
        mockMvc.perform(post("/v1/meetings/search")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(altPhoneReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        // P2-08: Unregistered sort keys & invalid bounds -> 400 Bad Request (never 500)
        mockMvc.perform(post("/v1/meetings/search")
                        .param("sort", "assignedEmployee.fullName,asc")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(baseReq)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/v1/meetings/search")
                        .param("size", "101")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(baseReq)))
                .andExpect(status().isBadRequest());

        // P2-10: RBAC AND check: RM1 querying RM2's employeeCode returns 0 rows
        MeetingSearchRequest crossRmReq = MeetingSearchRequest.builder()
                .keyword(batchTag)
                .employeeCodes(List.of(rm2User.getEmployeeCode()))
                .build();
        mockMvc.perform(post("/v1/meetings/search")
                        .with(user(rm1Principal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(crossRmReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    @DisplayName("P2-01..P2-10: Client verification search filtering, SC!=PC, unsupported 400s, clientCode keyword & stats")
    void clientSearchPhase2Suite() throws Exception {
        // P2-02: SC filter MUST exclude PC_COORDINATOR (C4 owned by PC must NOT match employeeRoles=[SC])
        ClientMeetingVerificationSearchRequest scOnlyReq = ClientMeetingVerificationSearchRequest.builder()
                .keyword(batchTag)
                .employeeRoles(List.of(SalesRole.SC))
                .build();
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "0").param("size", "10")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scOnlyReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].meetingCode").value("CLM-" + batchTag + "-C2"));

        // P2-03: Explicit unsupported meetingTypes / meetingTitle must return HTTP 400
        String unsupportedJson = "{\"keyword\":\"" + batchTag + "\",\"meetingTypes\":[\"INTRO\"]}";
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(unsupportedJson))
                .andExpect(status().isBadRequest());

        String unsupportedTitleJson = "{\"keyword\":\"" + batchTag + "\",\"meetingTitle\":\"Review\"}";
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(unsupportedTitleJson))
                .andExpect(status().isBadRequest());

        // P2-06 + P2-07: clients.client_code keyword match + additive meetingRemarks/nextPlanDate/nextPlanTime + preserved remarks/nextFollowupDate
        ClientMeetingVerificationSearchRequest clientCodeReq = ClientMeetingVerificationSearchRequest.builder()
                .keyword("CLCODE_" + batchTag + "_1")
                .build();
        Statistics cStats = resetStats();
        MvcResult cRes = mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(clientCodeReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].attemptNumber").value(2))
                .andExpect(jsonPath("$.data.content[0].isCurrent").value(true))
                .andExpect(jsonPath("$.data.content[0].remarks").value("PC verification remark C1"))
                .andExpect(jsonPath("$.data.content[0].meetingRemarks").value("RM meeting remarks C1"))
                .andExpect(jsonPath("$.data.content[0].nextFollowupDate").value(baseDate.plusDays(20).toString()))
                .andExpect(jsonPath("$.data.content[0].nextPlanDate").value(baseDate.plusDays(20).toString()))
                .andExpect(jsonPath("$.data.content[0].nextPlanTime").value("11:30:00"))
                .andReturn();
        assertThat(cStats.getCollectionFetchCount()).isZero();
        assertThat(objectMapper.readTree(cRes.getResponse().getContentAsString()).path("data").path("sort").asText())
                .isEqualTo("createdAt: DESC,id: DESC");

        // P2-01 + P2-09: Multi-select OR across verificationStatuses + businessTypes (EXISTS without duplicates) + verifiedAt boundary
        ClientMeetingVerificationSearchRequest multiBizReq = ClientMeetingVerificationSearchRequest.builder()
                .keyword(batchTag)
                .verificationStatuses(List.of(VerificationStatus.VERIFIED, VerificationStatus.REJECTED))
                .businessTypes(List.of("SIP STP Start", "Term Insurance"))
                .employeeCodes(List.of(rm1User.getEmployeeCode(), rm2User.getEmployeeCode()))
                .verifiedFromDate(boundaryDate)
                .verifiedToDate(boundaryDate)
                .build();
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(multiBizReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1)) // C1 only (C3 verifiedAt=boundaryDate+1 00:00:00 excluded!)
                .andExpect(jsonPath("$.data.content[0].meetingCode").value("CLM-" + batchTag + "-C1"));

        // P2-05 + P2-01: aloneWith=SELF picks C2 via fallback to ClientMeeting.aloneWith + RM2 C3 + PC C4
        ClientMeetingVerificationSearchRequest selfReq = ClientMeetingVerificationSearchRequest.builder()
                .keyword(batchTag)
                .aloneWith(List.of("SELF"))
                .meetingConducted(List.of(MeetingConductStatus.CONDUCTED, MeetingConductStatus.NOT_CONDUCTED))
                .nextPlanFromDate(baseDate.plusDays(10))
                .nextPlanToDate(baseDate.plusDays(15))
                .build();
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("sort", "employeeName,asc")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(selfReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3)) // C2, C3, C4 (C1 is SOMEONE)
                .andExpect(jsonPath("$.data.sort").value("employeeName: ASC,id: DESC"));

        // P2-08: Unregistered nested/arbitrary sort key & list > 50 -> 400
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("sort", "client.panNumber,asc")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyword\":\"" + batchTag + "\"}"))
                .andExpect(status().isBadRequest());

        List<String> oversized = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            oversized.add("E" + i);
        }
        ClientMeetingVerificationSearchRequest overReq = ClientMeetingVerificationSearchRequest.builder()
                .employeeCodes(oversized).build();
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(overReq)))
                .andExpect(status().isBadRequest());

        // P2-10: RBAC check: SC cannot see RM1/RM2 client rows even when requesting RM1 employeeCode
        ClientMeetingVerificationSearchRequest scCrossReq = ClientMeetingVerificationSearchRequest.builder()
                .keyword(batchTag)
                .employeeCode(rm1User.getEmployeeCode())
                .build();
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(scPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scCrossReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));

        // SM blocked -> empty page
        UserDetails smPrincipal = customUserDetailsService.loadUserByUsername(smUser.getEmployeeCode());
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(smPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyword\":\"" + batchTag + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    private String newIsoTag() {
        return "ISO_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    }

    @Test
    @DisplayName("Closure-1: Prospect meetingTitles multi-value OR filtering and negative exclusion")
    void prospectMeetingTitlesFiltering() throws Exception {
        String isoTag = newIsoTag();
        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + isoTag + "-T1").meetingNumber(1).meetingType(MeetingType.INTRO)
                .meetingTitle("Annual Review " + isoTag)
                .lead(createLead(isoTag + "-T1", isoTag + " Lead T1", "9333000001", null, rm1User))
                .assignedEmployee(rm1User).meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate).meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE).build());
        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + isoTag + "-T2").meetingNumber(2).meetingType(MeetingType.FOLLOW_UP)
                .meetingTitle("Goal Planning " + isoTag)
                .lead(createLead(isoTag + "-T2", isoTag + " Lead T2", "9333000002", null, rm1User))
                .assignedEmployee(rm1User).meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate).meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE).build());
        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + isoTag + "-T3").meetingNumber(3).meetingType(MeetingType.INTRO)
                .meetingTitle("Tax Check " + isoTag)
                .lead(createLead(isoTag + "-T3", isoTag + " Lead T3", "9333000003", null, rm1User))
                .assignedEmployee(rm1User).meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate).meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE).build());

        MeetingSearchRequest titleReq = MeetingSearchRequest.builder()
                .keyword(isoTag)
                .meetingTitles(List.of("Annual Review", "Tax Check"))
                .build();
        MvcResult res = mockMvc.perform(post("/v1/meetings/search")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(titleReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andReturn();

        JsonNode content = objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("content");
        List<String> codes = new ArrayList<>();
        content.forEach(n -> codes.add(n.path("meetingCode").asText()));
        assertThat(codes).containsExactlyInAnyOrder("MTG-" + isoTag + "-T1", "MTG-" + isoTag + "-T3");
        assertThat(codes).doesNotContain("MTG-" + isoTag + "-T2");
    }

    @Test
    @DisplayName("Closure-2: Prospect SC vs PC_COORDINATOR role filter separation")
    void prospectScExcludesPcCoordinator() throws Exception {
        String isoTag = newIsoTag();
        Department salesDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_SALES).orElseThrow();
        Department crmDept = departmentRepository.findByCodeIgnoreCase(BootstrapConstants.DEPT_CRM).orElseThrow();

        User isoSc = createTestUser("SC_ISO_" + isoTag, "ScIso", "User",
                BootstrapConstants.ROLE_SALES_COORDINATOR, BootstrapConstants.DESIG_SC, salesDept, 4,
                "MEETING_READ");
        User isoPc = createTestUser("PC_ISO_" + isoTag, "PcIso", "User",
                BootstrapConstants.ROLE_PC_COORDINATOR, BootstrapConstants.DESIG_PC, crmDept, 4,
                "MEETING_READ", "MEETING_VERIFY");

        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + isoTag + "-SC").meetingNumber(1).meetingType(MeetingType.INTRO)
                .meetingTitle("SC Owned " + isoTag)
                .lead(createLead(isoTag + "-SC", isoTag + " SC Lead", "9333000011", null, isoSc))
                .assignedEmployee(isoSc).meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate).meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE).build());
        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + isoTag + "-PC").meetingNumber(2).meetingType(MeetingType.INTRO)
                .meetingTitle("PC Owned " + isoTag)
                .lead(createLead(isoTag + "-PC", isoTag + " PC Lead", "9333000012", null, isoPc))
                .assignedEmployee(isoPc).meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate).meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE).build());

        MeetingSearchRequest scFilterReq = MeetingSearchRequest.builder()
                .keyword(isoTag)
                .employeeRoles(List.of(SalesRole.SC))
                .build();
        mockMvc.perform(post("/v1/meetings/search")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(scFilterReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].meetingCode").value("MTG-" + isoTag + "-SC"));
    }

    @Test
    @DisplayName("Closure-3: Prospect aloneWith=SELF without verificationStatus handles null verification and VERIFIED override")
    void prospectAloneWithSelfWithoutVerificationStatusFilter() throws Exception {
        String isoTag = newIsoTag();

        // 1. verification == null, Meeting.aloneWith == SELF -> MUST MATCH
        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + isoTag + "-NULL-SELF").meetingNumber(1).meetingType(MeetingType.INTRO)
                .lead(createLead(isoTag + "-NS", isoTag + " NullSelf", "9333000021", null, rm1User))
                .assignedEmployee(rm1User).meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate).meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE)
                .aloneWith("SELF").build());

        // 2. verification == null, Meeting.aloneWith == SOMEONE -> MUST BE EXCLUDED
        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + isoTag + "-NULL-SOM").meetingNumber(2).meetingType(MeetingType.INTRO)
                .lead(createLead(isoTag + "-NM", isoTag + " NullSom", "9333000022", null, rm1User))
                .assignedEmployee(rm1User).meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate).meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE)
                .aloneWith("SOMEONE").personName("Partner").position("CFO").build());

        // 3. verification == VERIFIED overrides Meeting.aloneWith(SELF) with SOMEONE -> MUST BE EXCLUDED
        Meeting overridden = meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + isoTag + "-VER-OVR").meetingNumber(3).meetingType(MeetingType.INTRO)
                .lead(createLead(isoTag + "-VO", isoTag + " VerOvr", "9333000023", null, rm1User))
                .assignedEmployee(rm1User).meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate).meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE)
                .aloneWith("SELF").build());
        meetingVerificationRepository.save(MeetingVerification.builder()
                .meeting(overridden)
                .verificationStatus(VerificationStatus.VERIFIED)
                .verifiedBy(pcUser.getEmployeeCode())
                .verifiedAt(boundaryDate.atTime(12, 0))
                .aloneWith("SOMEONE")
                .personName("Advisor")
                .position("Advisor")
                .build());

        MeetingSearchRequest aloneReq = MeetingSearchRequest.builder()
                .keyword(isoTag)
                .aloneWith(List.of("SELF"))
                .build();
        mockMvc.perform(post("/v1/meetings/search")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(aloneReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].meetingCode").value("MTG-" + isoTag + "-NULL-SELF"));
    }

    @Test
    @DisplayName("Closure-4: Literal backslash wildcard escaping in Prospect and Client keyword searches")
    void literalBackslashEscapingInProspectAndClientKeywordSearch() throws Exception {
        String isoTag = newIsoTag();

        // Prospect: literal backslash vs non-backslash control
        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + isoTag + "-BS1").meetingNumber(1).meetingType(MeetingType.INTRO)
                .lead(createLead(isoTag + "-BS1", isoTag + " Alpha\\Beta", "9333000031", null, rm1User))
                .assignedEmployee(rm1User).meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate).meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE).build());
        meetingRepository.save(Meeting.builder()
                .meetingCode("MTG-" + isoTag + "-BS2").meetingNumber(2).meetingType(MeetingType.INTRO)
                .lead(createLead(isoTag + "-BS2", isoTag + " AlphaXBeta", "9333000032", null, rm1User))
                .assignedEmployee(rm1User).meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(baseDate).meetingStatus(MeetingStatus.COMPLETED)
                .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE).build());

        MeetingSearchRequest pBsReq = MeetingSearchRequest.builder().keyword(isoTag + " Alpha\\Beta").build();
        mockMvc.perform(post("/v1/meetings/search")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pBsReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].meetingCode").value("MTG-" + isoTag + "-BS1"));

        // Client: literal backslash vs non-backslash control
        Client cHit = clientRepository.save(Client.builder()
                .clientCode("CL-" + isoTag + "-BS1").clientName(isoTag + " Path\\One")
                .mobileNumber("9333000033").location("Delhi").clinicAddress("B1").clientStatus(ClientStatus.ACTIVE).salesPerson(rm1User).build());
        ClientMeeting cmHit = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("CLM-" + isoTag + "-BS1").meetingNumber(1).client(cHit).assignedEmployee(rm1User)
                .meetingMode(MeetingMode.PHYSICAL).meetingDate(baseDate).meetingTime(LocalTime.of(10, 0))
                .meetingStatus(MeetingStatus.COMPLETED).meetingConducted(MeetingConductStatus.CONDUCTED).verifiedByPc(false).build());
        clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(cmHit).attemptNumber(1).isCurrent(true).verificationStatus(VerificationStatus.PENDING).build());

        Client cMiss = clientRepository.save(Client.builder()
                .clientCode("CL-" + isoTag + "-BS2").clientName(isoTag + " Path1One")
                .mobileNumber("9333000034").location("Delhi").clinicAddress("B2").clientStatus(ClientStatus.ACTIVE).salesPerson(rm1User).build());
        ClientMeeting cmMiss = clientMeetingRepository.save(ClientMeeting.builder()
                .meetingCode("CLM-" + isoTag + "-BS2").meetingNumber(1).client(cMiss).assignedEmployee(rm1User)
                .meetingMode(MeetingMode.PHYSICAL).meetingDate(baseDate).meetingTime(LocalTime.of(10, 0))
                .meetingStatus(MeetingStatus.COMPLETED).meetingConducted(MeetingConductStatus.CONDUCTED).verifiedByPc(false).build());
        clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                .clientMeeting(cmMiss).attemptNumber(1).isCurrent(true).verificationStatus(VerificationStatus.PENDING).build());

        ClientMeetingVerificationSearchRequest cBsReq = ClientMeetingVerificationSearchRequest.builder()
                .keyword(isoTag + " Path\\One").build();
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cBsReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].meetingCode").value("CLM-" + isoTag + "-BS1"));
    }

    @Test
    @DisplayName("Closure-5,6,7: Unsupported singular/plural 400, inverted verified/nextPlan dates 400, invalid aloneWith 400")
    void validationEdgeCasesReturnHttp400() throws Exception {
        // 5a. Client singular meetingType -> 400
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"meetingType\":\"INTRO\"}"))
                .andExpect(status().isBadRequest());

        // 5b. Client plural meetingTitles -> 400
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"meetingTitles\":[\"Annual Review\"]}"))
                .andExpect(status().isBadRequest());

        // 5c. Explicit null unsupported fields -> 200
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyword\":\"" + batchTag + "\",\"meetingType\":null,\"meetingTypes\":null,\"meetingTitle\":null,\"meetingTitles\":null}"))
                .andExpect(status().isOk());

        // 6a. Prospect & Client inverted verifiedFromDate > verifiedToDate -> 400
        MeetingSearchRequest pBadVerified = MeetingSearchRequest.builder()
                .verifiedFromDate(LocalDate.of(2026, 11, 20))
                .verifiedToDate(LocalDate.of(2026, 11, 10)).build();
        mockMvc.perform(post("/v1/meetings/search")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pBadVerified)))
                .andExpect(status().isBadRequest());

        ClientMeetingVerificationSearchRequest cBadVerified = ClientMeetingVerificationSearchRequest.builder()
                .verifiedFromDate(LocalDate.of(2026, 11, 20))
                .verifiedToDate(LocalDate.of(2026, 11, 10)).build();
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cBadVerified)))
                .andExpect(status().isBadRequest());

        // 6b. Prospect & Client inverted nextPlanFromDate > nextPlanToDate -> 400
        MeetingSearchRequest pBadNext = MeetingSearchRequest.builder()
                .nextPlanFromDate(LocalDate.of(2026, 12, 10))
                .nextPlanToDate(LocalDate.of(2026, 12, 1)).build();
        mockMvc.perform(post("/v1/meetings/search")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pBadNext)))
                .andExpect(status().isBadRequest());

        ClientMeetingVerificationSearchRequest cBadNext = ClientMeetingVerificationSearchRequest.builder()
                .nextPlanFromDate(LocalDate.of(2026, 12, 10))
                .nextPlanToDate(LocalDate.of(2026, 12, 1)).build();
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cBadNext)))
                .andExpect(status().isBadRequest());

        // 7. Invalid aloneWith -> 400 (Prospect & Client)
        MeetingSearchRequest pBadAw = MeetingSearchRequest.builder().aloneWith(List.of("INVALID_ROLE")).build();
        mockMvc.perform(post("/v1/meetings/search")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pBadAw)))
                .andExpect(status().isBadRequest());

        ClientMeetingVerificationSearchRequest cBadAw = ClientMeetingVerificationSearchRequest.builder().aloneWith(List.of("FAMILY_FRIEND")).build();
        mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cBadAw)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Closure-8: Multi-filter pagination size=2 verifies COUNT query, stable tie-broken ordering, and exact totalElements")
    void multiFilterPaginationSize2AndCountQueryVerification() throws Exception {
        String isoTag = newIsoTag();

        // Seed 5 Prospect meetings with same meetingDate on two rows to exercise deterministic id DESC tie-breaker
        LocalDate[] pDates = {
                baseDate.plusDays(1),
                baseDate.plusDays(2),
                baseDate.plusDays(2), // tie on meetingDate with row #2 -> id DESC orders PG3 before PG2!
                baseDate.plusDays(3),
                baseDate.plusDays(4)
        };
        for (int i = 0; i < 5; i++) {
            Meeting m = meetingRepository.save(Meeting.builder()
                    .meetingCode("MTG-" + isoTag + "-PG" + (i + 1))
                    .meetingNumber(1).meetingType(MeetingType.INTRO)
                    .lead(createLead(isoTag + "-PG" + (i + 1), isoTag + " PageLead " + (i + 1), "933300010" + i, null, i % 2 == 0 ? rm1User : scUser))
                    .assignedEmployee(i % 2 == 0 ? rm1User : scUser).meetingMode(MeetingMode.PHYSICAL)
                    .meetingDate(pDates[i]).meetingStatus(MeetingStatus.COMPLETED)
                    .meetingConducted(MeetingConductStatus.CONDUCTED).status(Status.ACTIVE)
                    .aloneWith("SELF").build());
            meetingVerificationRepository.save(MeetingVerification.builder()
                    .meeting(m)
                    .verificationStatus(i % 2 == 0 ? VerificationStatus.VERIFIED : VerificationStatus.PENDING)
                    .aloneWith("SELF").build());
        }

        MeetingSearchRequest pPageReq = MeetingSearchRequest.builder()
                .keyword(isoTag)
                .employeeRoles(List.of(SalesRole.RM, SalesRole.SC))
                .verificationStatuses(List.of(VerificationStatus.VERIFIED, VerificationStatus.PENDING))
                .meetingConducted(List.of(MeetingConductStatus.CONDUCTED))
                .aloneWith(List.of("SELF"))
                .build();

        Statistics pStats = resetStats();
        MvcResult pPage0 = mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "0").param("size", "2").param("sort", "meetingDate,asc")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pPageReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.totalPages").value(3))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andExpect(jsonPath("$.data.sort").value("meetingDate: ASC,id: DESC"))
                .andReturn();
        // Page size 2 < totalElements 5 triggers both SELECT and COUNT queries!
        assertThat(pStats.getPrepareStatementCount()).isEqualTo(2L);
        assertThat(pStats.getEntityFetchCount()).isZero();

        MvcResult pPage1 = mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "1").param("size", "2").param("sort", "meetingDate,asc")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pPageReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andReturn();

        MvcResult pPage2 = mockMvc.perform(post("/v1/meetings/search")
                        .param("page", "2").param("size", "2").param("sort", "meetingDate,asc")
                        .with(user(adminPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pPageReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(5))
                .andExpect(jsonPath("$.data.last").value(true))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andReturn();

        JsonNode n0 = objectMapper.readTree(pPage0.getResponse().getContentAsString()).path("data").path("content");
        JsonNode n1 = objectMapper.readTree(pPage1.getResponse().getContentAsString()).path("data").path("content");
        JsonNode n2 = objectMapper.readTree(pPage2.getResponse().getContentAsString()).path("data").path("content");
        // Assert exact deterministic ordering: PG1 (d1), PG3 (d2, higher id), PG2 (d2, lower id), PG4 (d3), PG5 (d4)
        assertThat(List.of(
                n0.get(0).path("meetingCode").asText(),
                n0.get(1).path("meetingCode").asText(),
                n1.get(0).path("meetingCode").asText(),
                n1.get(1).path("meetingCode").asText(),
                n2.get(0).path("meetingCode").asText()
        )).containsExactly(
                "MTG-" + isoTag + "-PG1",
                "MTG-" + isoTag + "-PG3",
                "MTG-" + isoTag + "-PG2",
                "MTG-" + isoTag + "-PG4",
                "MTG-" + isoTag + "-PG5"
        );

        // Seed 3 Client verifications matching multi-filters and paginate with size=2 (triggers COUNT!)
        for (int i = 0; i < 3; i++) {
            Client c = clientRepository.save(Client.builder()
                    .clientCode("CL-" + isoTag + "-PG" + (i + 1)).clientName(isoTag + " ClPage " + (i + 1))
                    .mobileNumber("933300020" + i).location("Delhi").clinicAddress("P" + i)
                    .clientStatus(ClientStatus.ACTIVE).salesPerson(rm1User).build());
            ClientMeeting cm = clientMeetingRepository.save(ClientMeeting.builder()
                    .meetingCode("CLM-" + isoTag + "-PG" + (i + 1)).meetingNumber(1).client(c).assignedEmployee(rm1User)
                    .meetingMode(MeetingMode.PHYSICAL).meetingDate(baseDate.plusDays(i)).meetingTime(LocalTime.of(10, 0))
                    .meetingStatus(MeetingStatus.COMPLETED).meetingConducted(MeetingConductStatus.CONDUCTED)
                    .businessGenerated("YES").aloneWith("SELF").verifiedByPc(true).build());
            ClientMeetingVerification v = clientMeetingVerificationRepository.save(ClientMeetingVerification.builder()
                    .clientMeeting(cm).attemptNumber(1).isCurrent(true).verificationStatus(VerificationStatus.VERIFIED)
                    .aloneWith("SELF").businessGenerated("YES").verifiedBy(pcUser.getEmployeeCode())
                    .verifiedAt(boundaryDate.atTime(10, i)).build());
            businessItemRepository.save(ClientMeetingVerificationBusinessItem.builder()
                    .verification(v).businessType("SIP STP Start").amount(new BigDecimal("5000.00")).build());
        }

        ClientMeetingVerificationSearchRequest cPageReq = ClientMeetingVerificationSearchRequest.builder()
                .keyword(isoTag)
                .employeeRoles(List.of(SalesRole.RM))
                .verificationStatuses(List.of(VerificationStatus.VERIFIED))
                .businessTypes(List.of("SIP STP Start"))
                .aloneWith(List.of("SELF"))
                .build();

        Statistics cStats = resetStats();
        MvcResult cPage0 = mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "0").param("size", "2").param("sort", "meetingDate,asc")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cPageReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.totalPages").value(2))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andExpect(jsonPath("$.data.sort").value("meetingDate: ASC,id: DESC"))
                .andReturn();
        assertThat(cStats.getCollectionFetchCount()).isZero();
        // Must execute page query + COUNT query (plus caller/role/designation & batch businessItems)
        assertThat(cStats.getPrepareStatementCount()).isGreaterThanOrEqualTo(3L);

        MvcResult cPage1 = mockMvc.perform(post("/v1/client-meetings/verification/search")
                        .param("page", "1").param("size", "2").param("sort", "meetingDate,asc")
                        .with(user(pcPrincipal)).contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(cPageReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.last").value(true))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andReturn();

        JsonNode cn0 = objectMapper.readTree(cPage0.getResponse().getContentAsString()).path("data").path("content");
        JsonNode cn1 = objectMapper.readTree(cPage1.getResponse().getContentAsString()).path("data").path("content");
        assertThat(List.of(
                cn0.get(0).path("meetingCode").asText(),
                cn0.get(1).path("meetingCode").asText(),
                cn1.get(0).path("meetingCode").asText()
        )).containsExactly(
                "CLM-" + isoTag + "-PG1",
                "CLM-" + isoTag + "-PG2",
                "CLM-" + isoTag + "-PG3"
        );
    }
}
