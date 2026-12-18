package com.blueant_crm_erp.meeting.workflow;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.dto.ClientBusinessItemDto;
import com.blueant_crm_erp.client.dto.request.ClientMeetingUpdateRequest;
import com.blueant_crm_erp.client.dto.response.ClientMeetingVerificationResponse;
import com.blueant_crm_erp.client.entity.Client;
import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.entity.ClientMeetingVerification;
import com.blueant_crm_erp.client.enums.ClientStatus;
import com.blueant_crm_erp.client.repository.ClientMeetingRepository;
import com.blueant_crm_erp.client.repository.ClientMeetingVerificationRepository;
import com.blueant_crm_erp.client.repository.ClientRepository;
import com.blueant_crm_erp.common.enums.Gender;
import com.blueant_crm_erp.common.enums.Status;
import com.blueant_crm_erp.lead.dto.request.CreateLeadRequest;
import com.blueant_crm_erp.lead.dto.response.LeadResponse;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.lead.enums.LeadSource;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.lead.repository.LeadRepository;
import com.blueant_crm_erp.lead.service.LeadService;
import com.blueant_crm_erp.meeting.dto.request.CreateMeetingRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingDashboardRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingVerificationRequest;
import com.blueant_crm_erp.meeting.dto.request.MeetingWorkflowRequest;
import com.blueant_crm_erp.meeting.dto.response.PcVerificationDraftResponse;
import com.blueant_crm_erp.meeting.entity.Meeting;
import com.blueant_crm_erp.meeting.entity.MeetingVerification;
import com.blueant_crm_erp.meeting.entity.PcVerificationDraft;
import com.blueant_crm_erp.meeting.enums.MeetingConductStatus;
import com.blueant_crm_erp.meeting.enums.MeetingLeadStatus;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import com.blueant_crm_erp.meeting.enums.PcVerificationDraftState;
import com.blueant_crm_erp.meeting.enums.PcVerificationWorkflowType;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.repository.MeetingVerificationRepository;
import com.blueant_crm_erp.meeting.repository.PcVerificationDraftRepository;
import com.blueant_crm_erp.meeting.service.MeetingScheduleService;
import com.blueant_crm_erp.meeting.service.MeetingService;
import com.blueant_crm_erp.meeting.service.PcVerificationDraftService;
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
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class PcVerificationDraftAndRejectedIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PermissionRepository permissionRepository;

    @Autowired
    private RolePermissionRepository rolePermissionRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private DesignationRepository designationRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private LeadService leadService;

    @Autowired
    private LeadRepository leadRepository;

    @Autowired
    private MeetingScheduleService meetingScheduleService;

    @Autowired
    private MeetingService meetingService;

    @Autowired
    private MeetingRepository meetingRepository;

    @Autowired
    private MeetingVerificationRepository meetingVerificationRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private ClientMeetingRepository clientMeetingRepository;

    @Autowired
    private ClientMeetingVerificationRepository clientMeetingVerificationRepository;

    @Autowired
    private PcVerificationDraftRepository pcVerificationDraftRepository;

    @Autowired
    private PcVerificationDraftService pcVerificationDraftService;

    @Autowired
    private UserDetailsService customUserDetailsService;

    private Department salesDept;
    private Department crmDept;
    private Team defaultTeam;

    private User tlA;
    private User smA;
    private User tlB;
    private User smB;
    private User rmA;
    private User rmB;
    private User pcUser;

    private UserDetails tlAPrincipal;
    private UserDetails smAPrincipal;
    private UserDetails tlBPrincipal;
    private UserDetails smBPrincipal;
    private UserDetails rmAPrincipal;
    private UserDetails rmBPrincipal;
    private UserDetails pcPrincipal;

    @BeforeEach
    void setUp() {
        salesDept = departmentRepository.findByCodeIgnoreCaseAndDeletedFalse(BootstrapConstants.DEPT_SALES)
                .orElseGet(() -> departmentRepository.save(Department.builder()
                        .name("Sales").code(BootstrapConstants.DEPT_SALES).status(Status.ACTIVE).build()));

        crmDept = departmentRepository.findByCodeIgnoreCaseAndDeletedFalse(BootstrapConstants.DEPT_CRM)
                .orElseGet(() -> departmentRepository.save(Department.builder()
                        .name("CRM").code(BootstrapConstants.DEPT_CRM).status(Status.ACTIVE).build()));

        defaultTeam = teamRepository.findAll().stream().findFirst().orElse(null);

        tlA = createTestUser("PCD_TLA", BootstrapConstants.ROLE_SM_TL, BootstrapConstants.DESIG_TL, salesDept, null,
                "MEETING_DASHBOARD_OWN", "MEETING_READ");
        smA = createTestUser("PCD_SMA", BootstrapConstants.ROLE_SALES_MANAGER, BootstrapConstants.DESIG_SM, salesDept, tlA,
                "LEAD_CREATE", "LEAD_READ", "MEETING_CREATE", "MEETING_READ", "MEETING_UPDATE");

        tlB = createTestUser("PCD_TLB", BootstrapConstants.ROLE_SM_TL, BootstrapConstants.DESIG_TL, salesDept, null,
                "MEETING_DASHBOARD_OWN", "MEETING_READ");
        smB = createTestUser("PCD_SMB", BootstrapConstants.ROLE_SALES_MANAGER, BootstrapConstants.DESIG_SM, salesDept, tlB,
                "LEAD_CREATE", "LEAD_READ", "MEETING_CREATE", "MEETING_READ", "MEETING_UPDATE");

        rmA = createTestUser("PCD_RMA", BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, BootstrapConstants.DESIG_RM, salesDept, null,
                "MEETING_UPDATE", "MEETING_READ");
        rmB = createTestUser("PCD_RMB", BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, BootstrapConstants.DESIG_RM, salesDept, null,
                "MEETING_UPDATE", "MEETING_READ");

        pcUser = createTestUser("PCD_PC", BootstrapConstants.ROLE_PC_COORDINATOR, BootstrapConstants.DESIG_PC, crmDept, null,
                "MEETING_VERIFY", "MEETING_READ");

        tlAPrincipal = customUserDetailsService.loadUserByUsername(tlA.getEmployeeCode());
        smAPrincipal = customUserDetailsService.loadUserByUsername(smA.getEmployeeCode());
        tlBPrincipal = customUserDetailsService.loadUserByUsername(tlB.getEmployeeCode());
        smBPrincipal = customUserDetailsService.loadUserByUsername(smB.getEmployeeCode());
        rmAPrincipal = customUserDetailsService.loadUserByUsername(rmA.getEmployeeCode());
        rmBPrincipal = customUserDetailsService.loadUserByUsername(rmB.getEmployeeCode());
        pcPrincipal = customUserDetailsService.loadUserByUsername(pcUser.getEmployeeCode());
    }

    private User createTestUser(String prefix, String roleCode, String desigCode, Department dept, User reportingManager, String... permissions) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        boolean[] createdRole = {false};
        Role role = roleRepository.findByCodeIgnoreCase(roleCode)
                .orElseGet(() -> {
                    createdRole[0] = true;
                    return roleRepository.save(Role.builder()
                            .code(roleCode).name(roleCode).status(Status.ACTIVE).systemRole(true).defaultRole(false).build());
                });

        if (createdRole[0]) {
            for (String permCode : permissions) {
                Permission perm = permissionRepository.findByCodeIgnoreCase(permCode)
                        .orElseGet(() -> permissionRepository.save(Permission.builder()
                                .code(permCode).name(permCode).module("TEST").displayOrder(1).status(Status.ACTIVE).build()));
                if (!rolePermissionRepository.existsByRoleIdAndPermissionId(role.getId(), perm.getId())) {
                    rolePermissionRepository.save(RolePermission.builder().role(role).permission(perm).build());
                }
            }
        }

        Designation desig = designationRepository.findByCodeIgnoreCase(desigCode)
                .orElseGet(() -> designationRepository.save(Designation.builder()
                        .code(desigCode).name(desigCode).department(dept).hierarchyLevel(4).status(Status.ACTIVE).build()));

        return userRepository.save(User.builder()
                .employeeCode(prefix + "_" + suffix)
                .email((prefix + "_" + suffix + "@blueant.test").toLowerCase())
                .password("$2a$10$dummyHashedPasswordForTestEnvironment")
                .firstName(prefix)
                .lastName("Test")
                .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                .status(Status.ACTIVE)
                .accountEnabled(true)
                .accountLocked(false)
                .role(role)
                .designation(desig)
                .department(dept)
                .team(defaultTeam)
                .reportingManager(reportingManager)
                .gender(Gender.MALE)
                .deleted(false)
                .build());
    }

    private Meeting createPendingLeadMeeting(User owner, UserDetails ownerPrincipal) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(ownerPrincipal, ownerPrincipal.getPassword(), ownerPrincipal.getAuthorities()));
        try {
            CreateLeadRequest leadReq = new CreateLeadRequest();
            leadReq.setClientName("Draft Test Client " + UUID.randomUUID().toString().substring(0, 6));
            leadReq.setMobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)));
            leadReq.setLeadSource(LeadSource.MANUAL);
            LeadResponse leadResp = leadService.createLead(leadReq, owner.getEmployeeCode());

            CreateMeetingRequest scheduleReq = CreateMeetingRequest.builder()
                    .leadId(UUID.fromString(leadResp.getUniqueLeadId()))
                    .meetingMode(MeetingMode.PHYSICAL)
                    .meetingDate(LocalDate.now().plusDays(1))
                    .meetingTime(LocalTime.of(10, 0))
                    .meetingLocation("Client Office")
                    .meetingStatus(MeetingStatus.SCHEDULED)
                    .build();
            var meetingResp = meetingScheduleService.scheduleMeeting(scheduleReq, owner.getEmployeeCode());

            MeetingWorkflowRequest workflowReq = MeetingWorkflowRequest.builder()
                    .meetingConducted(MeetingConductStatus.CONDUCTED)
                    .aloneWith("SELF")
                    .leadStatus(MeetingLeadStatus.WORK_IN_PROGRESS)
                    .remarks("Initial sales meeting completed")
                    .nextPlanDate(LocalDate.now().plusDays(10))
                    .nextPlanTime(LocalTime.of(15, 0))
                    .latitude(new BigDecimal("28.6139"))
                    .longitude(new BigDecimal("77.2090"))
                    .accuracy(10.0)
                    .build();
            meetingService.processMeetingUpdateWorkflow(meetingResp.getMeetingCode(), workflowReq, owner.getEmployeeCode());
            return meetingRepository.findByMeetingCode(meetingResp.getMeetingCode()).orElseThrow();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private Client createTestClient(User owner) {
        String clientCode = "BA-CL-DRF-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return clientRepository.save(Client.builder()
                .clientCode(clientCode)
                .clientName("Draft Client " + clientCode)
                .mobileNumber("9" + String.format("%09d", Math.abs(UUID.randomUUID().hashCode() % 1000000000L)))
                .location("Delhi")
                .clinicAddress("Clinic 1")
                .clientStatus(ClientStatus.ACTIVE)
                .salesPerson(owner)
                .relationshipManager(owner)
                .build());
    }

    private String submitClientMeetingUpdate(Client client, UserDetails ownerPrincipal, String aloneWith) throws Exception {
        ClientMeetingUpdateRequest updateReq = ClientMeetingUpdateRequest.builder()
                .meetingConducted(MeetingConductStatus.CONDUCTED)
                .meetingMode(MeetingMode.PHYSICAL)
                .meetingDate(LocalDate.now())
                .aloneWith(aloneWith)
                .businessGenerated("NO")
                .remarks("Client meeting submitted by RM")
                .nextPlanDate(LocalDate.now().plusDays(15))
                .latitude(new BigDecimal("28.6139"))
                .longitude(new BigDecimal("77.2090"))
                .accuracy(10.0)
                .build();

        String resp = mockMvc.perform(post("/v1/clients/" + client.getClientCode() + "/meetings/update")
                        .with(user(ownerPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(resp).path("data").path("meetingCode").asText();
    }

    private long getTlVerifiedMeetingsCount(UserDetails tlPrincipal) throws Exception {
        String resp = mockMvc.perform(post("/v1/meetings/dashboard/summary")
                        .with(user(tlPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new MeetingDashboardRequest())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(resp).path("data").path("verifiedMeetings").asLong();
    }

    @Test
    @DisplayName("Lead Meeting DRAFT: partial saves, explicit-null clearing, aloneWith=SELF cleanup, omit retention, merge & VERIFIED")
    void testLeadMeeting_DraftLifecycleExplicitNullAndVerifyMerge() throws Exception {
        Meeting meeting = createPendingLeadMeeting(smA, smAPrincipal);
        String code = meeting.getMeetingCode();

        // 0. No draft initially
        mockMvc.perform(get("/v1/meetings/verification/" + code + "/draft")
                        .with(user(pcPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasDraft").value(false))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.draftData").value(nullValue()));

        long verifiedBefore = getTlVerifiedMeetingsCount(tlAPrincipal);

        // 1. Save partial draft #1 (omits required meetingTiming)
        ObjectNode draft1 = objectMapper.createObjectNode();
        draft1.put("remarks", "Draft remark v1");
        draft1.put("aloneWith", "SOMEONE");
        draft1.put("personName", "Amit");
        draft1.put("position", "Director");
        draft1.put("clientAge", 35);
        draft1.put("meetingDate", LocalDate.now().toString());
        draft1.put("meetingWith", "SELF");

        mockMvc.perform(post("/v1/meetings/verification/" + code + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasDraft").value(true))
                .andExpect(jsonPath("$.draftState").value("ACTIVE"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.draftData.personName").value("Amit"))
                .andExpect(jsonPath("$.draftData.position").value("Director"));

        // Verify PENDING untouched & verifiedMeetings count unchanged
        MeetingVerification mvAfterDraft1 = meetingVerificationRepository.findByMeetingId(meeting.getId()).orElseThrow();
        assertThat(mvAfterDraft1.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);
        assertThat(getTlVerifiedMeetingsCount(tlAPrincipal)).isEqualTo(verifiedBefore);
        assertThat(pcVerificationDraftRepository.countByMeetingIdAndDraftState(meeting.getId(), PcVerificationDraftState.ACTIVE)).isEqualTo(1);

        // 2. Save draft #2: explicitly clear personName with null, omit position, add profession
        ObjectNode draft2 = objectMapper.createObjectNode();
        draft2.putNull("personName");
        draft2.put("profession", "SALARIED_EMPLOYEE");

        mockMvc.perform(post("/v1/meetings/verification/" + code + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.draftData.personName").value(nullValue()))
                .andExpect(jsonPath("$.draftData.position").value("Director"))
                .andExpect(jsonPath("$.draftData.profession").value("SALARIED_EMPLOYEE"))
                .andExpect(jsonPath("$.draftData.remarks").value("Draft remark v1"));

        // Still strictly 1 ACTIVE row
        assertThat(pcVerificationDraftRepository.countByMeetingIdAndDraftState(meeting.getId(), PcVerificationDraftState.ACTIVE)).isEqualTo(1);

        // 3. Save draft #3: switch aloneWith to SELF (clears stale position automatically)
        ObjectNode draft3 = objectMapper.createObjectNode();
        draft3.put("aloneWith", "SELF");

        mockMvc.perform(post("/v1/meetings/verification/" + code + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.draftData.aloneWith").value("SELF"))
                .andExpect(jsonPath("$.draftData.position").value(nullValue()))
                .andExpect(jsonPath("$.draftData.profession").value("SALARIED_EMPLOYEE"));

        // 4. Finalize VERIFY with only missing required meetingTiming
        ObjectNode finalizeReq = objectMapper.createObjectNode();
        finalizeReq.put("meetingTiming", "11:30:00");

        mockMvc.perform(post("/v1/meetings/verification/" + code + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(finalizeReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));

        MeetingVerification verifiedMv = meetingVerificationRepository.findByMeetingId(meeting.getId()).orElseThrow();
        Meeting updatedMeeting = meetingRepository.findById(meeting.getId()).orElseThrow();
        assertThat(verifiedMv.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(updatedMeeting.getVerificationRemarks()).isEqualTo("Draft remark v1");
        assertThat(verifiedMv.getProfession()).isEqualTo("SALARIED_EMPLOYEE");
        assertThat(verifiedMv.getMeetingTiming()).isEqualTo(LocalTime.of(11, 30));
        assertThat(getTlVerifiedMeetingsCount(tlAPrincipal)).isEqualTo(verifiedBefore + 1);

        assertThat(pcVerificationDraftRepository.countByMeetingIdAndDraftState(meeting.getId(), PcVerificationDraftState.ACTIVE)).isEqualTo(0);
        List<PcVerificationDraft> drafts = pcVerificationDraftRepository.findByMeetingIdOrderByIdAsc(meeting.getId());
        assertThat(drafts).hasSize(1);
        assertThat(drafts.get(0).getDraftState()).isEqualTo(PcVerificationDraftState.FINALIZED_VERIFIED);
        assertThat(drafts.get(0).getActiveLockKey()).isNull();

        // Active draft lookup now returns hasDraft=false
        mockMvc.perform(get("/v1/meetings/verification/" + code + "/draft")
                        .with(user(pcPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasDraft").value(false))
                .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));
    }

    @Test
    @DisplayName("Lead Meeting atomicity & backward compatibility: invalid finalize rolls back keeping ACTIVE draft; full payload without draft works")
    void testLeadMeeting_RollbackOnIncompleteFinalization_AndFullPayloadCompat() throws Exception {
        Meeting meetingA = createPendingLeadMeeting(smA, smAPrincipal);
        String codeA = meetingA.getMeetingCode();

        // Without draft, missing required meetingTiming returns 400
        mockMvc.perform(post("/v1/meetings/verification/" + codeA + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Save draft without meetingTiming
        ObjectNode partial = objectMapper.createObjectNode();
        partial.put("remarks", "Keep intact on rollback");
        mockMvc.perform(post("/v1/meetings/verification/" + codeA + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(partial)))
                .andExpect(status().isOk());

        // Attempt verify without meetingTiming -> 400 AND rollback preserves ACTIVE draft & PENDING status
        mockMvc.perform(post("/v1/meetings/verification/" + codeA + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"Temp override should rollback\"}"))
                .andExpect(status().isBadRequest());

        MeetingVerification mvAfterFail = meetingVerificationRepository.findByMeetingId(meetingA.getId()).orElseThrow();
        assertThat(mvAfterFail.getVerificationStatus()).isEqualTo(VerificationStatus.PENDING);

        mockMvc.perform(get("/v1/meetings/verification/" + codeA + "/draft")
                        .with(user(pcPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasDraft").value(true))
                .andExpect(jsonPath("$.draftState").value("ACTIVE"))
                .andExpect(jsonPath("$.draftData.remarks").value("Keep intact on rollback"));

        // Backward-compatible full-payload verify WITHOUT prior draft
        Meeting meetingB = createPendingLeadMeeting(smA, smAPrincipal);
        MeetingVerificationRequest fullReq = MeetingVerificationRequest.builder()
                .meetingDate(LocalDate.now())
                .meetingTiming(LocalTime.of(12, 0))
                .meetingWith("SELF")
                .remarks("Full payload backward compatible verify")
                .build();

        mockMvc.perform(post("/v1/meetings/verification/" + meetingB.getMeetingCode() + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(fullReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));

        assertThat(pcVerificationDraftRepository.findByMeetingIdOrderByIdAsc(meetingB.getId())).isEmpty();
    }

    @Test
    @DisplayName("Lead Meeting REJECTED: uses draft rejectionReason fallback, archives draft FINALIZED_REJECTED, zero verified count & no CRM/followup side effects")
    void testLeadMeeting_RejectWithDraftFallbackAndZeroVerifiedCount() throws Exception {
        Meeting meeting = createPendingLeadMeeting(smA, smAPrincipal);
        String code = meeting.getMeetingCode();
        Long leadId = meeting.getLead().getId();
        Lead leadBefore = leadRepository.findById(leadId).orElseThrow();
        LeadStatus statusBefore = leadBefore.getLeadStatus();
        LeadStage stageBefore = leadBefore.getLeadStage();
        long verifiedBefore = getTlVerifiedMeetingsCount(tlAPrincipal);

        ObjectNode draftReq = objectMapper.createObjectNode();
        draftReq.put("remarks", "Saved draft notes");
        draftReq.put("rejectionReason", "Client contact details unverified");

        mockMvc.perform(post("/v1/meetings/verification/" + code + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draftReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rejectionReason").value("Client contact details unverified"));

        // Blank reason with no fallback should fail on a separate meeting; here omitted reason falls back to saved draft reason
        mockMvc.perform(post("/v1/meetings/verification/" + code + "/reject")
                        .with(user(pcPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("REJECTED"));

        MeetingVerification mv = meetingVerificationRepository.findByMeetingId(meeting.getId()).orElseThrow();
        assertThat(mv.getVerificationStatus()).isEqualTo(VerificationStatus.REJECTED);
        assertThat(mv.getRejectionReason()).isEqualTo("Client contact details unverified");

        Lead leadAfter = leadRepository.findById(leadId).orElseThrow();
        assertThat(leadAfter.getLeadStatus()).isEqualTo(statusBefore);
        assertThat(leadAfter.getLeadStage()).isEqualTo(stageBefore);
        assertThat(getTlVerifiedMeetingsCount(tlAPrincipal)).isEqualTo(verifiedBefore);

        List<PcVerificationDraft> drafts = pcVerificationDraftRepository.findByMeetingIdOrderByIdAsc(meeting.getId());
        assertThat(drafts).hasSize(1);
        assertThat(drafts.get(0).getDraftState()).isEqualTo(PcVerificationDraftState.FINALIZED_REJECTED);
        assertThat(drafts.get(0).getActiveLockKey()).isNull();
    }

    @Test
    @DisplayName("Client Meeting DRAFT: businessItems omit retention, explicit replacement, empty clear, and finalization")
    void testClientMeeting_DraftCollectionSemanticsAndVerifyMerge() throws Exception {
        Client client = createTestClient(rmA);
        String code = submitClientMeetingUpdate(client, rmAPrincipal, "SOMEONE");
        ClientMeeting cm = clientMeetingRepository.findByMeetingCode(code).orElseThrow();

        // 1. Draft with 2 businessItems + aloneWith + remarks (omitting meetingTime -> should stay PENDING)
        ObjectNode node1 = objectMapper.createObjectNode();
        node1.put("aloneWith", "SELF");
        node1.put("businessGenerated", "YES");
        node1.put("remarks", "Client draft 1");
        node1.set("businessItems", objectMapper.valueToTree(List.of(
                ClientBusinessItemDto.builder().businessType("KYC").amount(new BigDecimal("1000")).build(),
                ClientBusinessItemDto.builder().businessType("REDEEM").amount(new BigDecimal("2500")).build()
        )));

        mockMvc.perform(post("/v1/client-meetings/verification/" + code + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(node1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasDraft").value(true))
                .andExpect(jsonPath("$.data.verificationAttemptNumber").value(1))
                .andExpect(jsonPath("$.data.draftData.businessItems.length()").value(2));

        // 2. Draft omitting businessItems retains the 2 items
        ObjectNode node2 = objectMapper.createObjectNode();
        node2.put("remarks", "Client draft 2 - kept items");

        mockMvc.perform(post("/v1/client-meetings/verification/" + code + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(node2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.remarks").value("Client draft 2 - kept items"))
                .andExpect(jsonPath("$.data.draftData.businessItems.length()").value(2));

        // 3. Draft with explicit replacement businessItems replaces list with 1 item
        ObjectNode node3 = objectMapper.createObjectNode();
        node3.set("businessItems", objectMapper.valueToTree(List.of(
                ClientBusinessItemDto.builder().businessType("SIP_STP_START").amount(new BigDecimal("5000")).build()
        )));

        mockMvc.perform(post("/v1/client-meetings/verification/" + code + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(node3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.businessItems.length()").value(1))
                .andExpect(jsonPath("$.data.draftData.businessItems[0].businessType").value("SIP_STP_START"));

        // 4. Finalize VERIFY supplying only meetingTime & blueantAppUsed
        ObjectNode verifyBody = objectMapper.createObjectNode();
        verifyBody.put("meetingTime", "14:15:00");
        verifyBody.put("blueantAppUsed", "YES");

        mockMvc.perform(post("/v1/client-meetings/verification/" + code + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verifyBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.remarks").value("Client draft 2 - kept items"))
                .andExpect(jsonPath("$.data.businessItems.length()").value(1))
                .andExpect(jsonPath("$.data.businessItems[0].businessType").value("SIP_STP_START"));

        assertThat(pcVerificationDraftRepository.countByClientMeetingIdAndDraftState(cm.getId(), PcVerificationDraftState.ACTIVE)).isEqualTo(0);

        // 5. Explicit empty businessItems + NO clears items on separate meeting
        String codeClear = submitClientMeetingUpdate(client, rmAPrincipal, "SELF");
        ObjectNode clearStep1 = objectMapper.createObjectNode();
        clearStep1.put("businessGenerated", "YES");
        clearStep1.set("businessItems", objectMapper.valueToTree(List.of(
                ClientBusinessItemDto.builder().businessType("KYC").amount(new BigDecimal("500")).build()
        )));
        mockMvc.perform(post("/v1/client-meetings/verification/" + codeClear + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(clearStep1)))
                .andExpect(status().isOk());

        // 5a. Explicit empty [] clears businessItems while businessGenerated remains YES
        ObjectNode clearItemsOnly = objectMapper.createObjectNode();
        clearItemsOnly.putArray("businessItems");
        mockMvc.perform(post("/v1/client-meetings/verification/" + codeClear + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(clearItemsOnly)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.businessItems.length()").value(0));

        // 5b. Switching businessGenerated=NO clears dependent businessItems to null
        ObjectNode clearStep2 = objectMapper.createObjectNode();
        clearStep2.put("businessGenerated", "NO");
        clearStep2.putArray("businessItems");
        mockMvc.perform(post("/v1/client-meetings/verification/" + codeClear + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(clearStep2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.businessItems").value(nullValue()));
    }

    @Test
    @DisplayName("Client Meeting stale-attempt isolation: Attempt 1 draft never reused on Attempt 2 and stale ACTIVE draft becomes SUPERSEDED")
    void testClientMeeting_StaleAttemptDraftIsolation() throws Exception {
        Client client = createTestClient(rmA);
        String code = submitClientMeetingUpdate(client, rmAPrincipal, "SELF");
        ClientMeeting cm = clientMeetingRepository.findByMeetingCode(code).orElseThrow();

        // Save draft on Attempt 1 and leave it REJECTED via explicit reject
        ObjectNode draftAttempt1 = objectMapper.createObjectNode();
        draftAttempt1.put("remarks", "Attempt 1 secret notes");
        mockMvc.perform(post("/v1/client-meetings/verification/" + code + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draftAttempt1)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/v1/client-meetings/verification/" + code + "/reject")
                        .with(user(pcPrincipal))
                        .param("reason", "Attempt 1 rejected by PC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("REJECTED"));

        // Submit Attempt 2
        String code2 = submitClientMeetingUpdate(client, rmAPrincipal, "SELF");
        ClientMeetingVerification attempt1Verif = clientMeetingVerificationRepository.findByClientMeetingIdOrderByAttemptNumberAsc(cm.getId()).get(0);
        ClientMeetingVerification attempt2Verif = clientMeetingVerificationRepository.findByClientMeetingIdAndIsCurrentTrue(cm.getId()).orElseThrow();
        assertThat(attempt2Verif.getAttemptNumber()).isEqualTo(2);

        // Even if a stale ACTIVE draft existed referencing Attempt 1, Attempt 2 GET /draft must ignore it
        PcVerificationDraft staleActive = pcVerificationDraftRepository.saveAndFlush(PcVerificationDraft.builder()
                .workflowType(PcVerificationWorkflowType.CLIENT_MEETING)
                .clientMeeting(cm)
                .clientMeetingVerification(attempt1Verif)
                .verificationAttemptNumber(attempt1Verif.getAttemptNumber())
                .meetingCode(code2)
                .draftState(PcVerificationDraftState.ACTIVE)
                .activeLockKey("CLIENT_MEETING:" + cm.getId())
                .payloadJson("{\"remarks\":\"Stale Attempt 1 ACTIVE\"}")
                .savedBy(pcUser.getEmployeeCode())
                .savedAt(LocalDateTime.now())
                .build());

        mockMvc.perform(get("/v1/client-meetings/verification/" + code2 + "/draft")
                        .with(user(pcPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationAttemptNumber").value(2))
                .andExpect(jsonPath("$.data.hasDraft").value(false));

        // Attempt 2 verify without meetingTime must NOT pull remarks from stale Attempt 1 draft
        ObjectNode attempt2PartialVerify = objectMapper.createObjectNode();
        attempt2PartialVerify.put("blueantAppUsed", "YES");
        mockMvc.perform(post("/v1/client-meetings/verification/" + code2 + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(attempt2PartialVerify)))
                .andExpect(status().isBadRequest());

        // Saving draft on Attempt 2 supersedes stale Attempt 1 ACTIVE draft cleanly
        ObjectNode attempt2Draft = objectMapper.createObjectNode();
        attempt2Draft.put("remarks", "Attempt 2 clean draft");
        mockMvc.perform(post("/v1/client-meetings/verification/" + code2 + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(attempt2Draft)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationAttemptNumber").value(2))
                .andExpect(jsonPath("$.data.draftData.remarks").value("Attempt 2 clean draft"));

        PcVerificationDraft refreshedStale = pcVerificationDraftRepository.findById(staleActive.getId()).orElseThrow();
        assertThat(refreshedStale.getDraftState()).isEqualTo(PcVerificationDraftState.SUPERSEDED);
        assertThat(refreshedStale.getActiveLockKey()).isNull();
        assertThat(pcVerificationDraftRepository.countByClientMeetingIdAndDraftState(cm.getId(), PcVerificationDraftState.ACTIVE)).isEqualTo(1);
    }

    @Test
    @DisplayName("Draft Authorization: SM/TL/RM blocked from POST draft; GET draft enforces meeting-level ownership & hierarchy")
    void testDraftAuthorization_MeetingLevelAndRoleChecks() throws Exception {
        Meeting leadMeetingA = createPendingLeadMeeting(smA, smAPrincipal);
        String leadCodeA = leadMeetingA.getMeetingCode();

        // Non-PC users denied POST draft
        mockMvc.perform(post("/v1/meetings/verification/" + leadCodeA + "/draft")
                        .with(user(smAPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"Unauthorized\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/v1/meetings/verification/" + leadCodeA + "/draft")
                        .with(user(tlAPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"Unauthorized\"}"))
                .andExpect(status().isForbidden());

        // PC saves Lead draft
        mockMvc.perform(post("/v1/meetings/verification/" + leadCodeA + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"Visible to owning hierarchy\"}"))
                .andExpect(status().isOk());

        // Owning SM and owning SM_TL can GET draft
        mockMvc.perform(get("/v1/meetings/verification/" + leadCodeA + "/draft")
                        .with(user(smAPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasDraft").value(true));

        mockMvc.perform(get("/v1/meetings/verification/" + leadCodeA + "/draft")
                        .with(user(tlAPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasDraft").value(true));

        // Cross-hierarchy SM_B and TL_B denied (403)
        mockMvc.perform(get("/v1/meetings/verification/" + leadCodeA + "/draft")
                        .with(user(smBPrincipal)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/v1/meetings/verification/" + leadCodeA + "/draft")
                        .with(user(tlBPrincipal)))
                .andExpect(status().isForbidden());

        // Client Meeting authorization
        Client clientA = createTestClient(rmA);
        String clientCodeA = submitClientMeetingUpdate(clientA, rmAPrincipal, "SELF");

        mockMvc.perform(post("/v1/client-meetings/verification/" + clientCodeA + "/draft")
                        .with(user(rmAPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"Unauthorized\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/v1/client-meetings/verification/" + clientCodeA + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remarks\":\"RM A draft\"}"))
                .andExpect(status().isOk());

        // Owning RM can GET draft
        mockMvc.perform(get("/v1/client-meetings/verification/" + clientCodeA + "/draft")
                        .with(user(rmAPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasDraft").value(true));

        // Cross-RM denied (403)
        mockMvc.perform(get("/v1/client-meetings/verification/" + clientCodeA + "/draft")
                        .with(user(rmBPrincipal)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Concurrency: parallel draft saves yield 1 ACTIVE row; parallel double-verify succeeds once and rejects duplicate")
    void testConcurrency_ParallelDraftSavesAndDoubleVerifyAtomicity() throws Exception {
        Meeting leadMeeting = createPendingLeadMeeting(smA, smAPrincipal);
        String leadCode = leadMeeting.getMeetingCode();

        // Part A: 4 parallel draft saves serialize cleanly under PESSIMISTIC_WRITE with 1 ACTIVE draft
        ExecutorService draftPool = Executors.newFixedThreadPool(4);
        CountDownLatch draftReady = new CountDownLatch(4);
        CountDownLatch draftStart = new CountDownLatch(1);
        List<Future<PcVerificationDraftResponse<MeetingVerificationRequest>>> draftFutures = new ArrayList<>();

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            draftFutures.add(draftPool.submit(() -> {
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(pcPrincipal, pcPrincipal.getPassword(), pcPrincipal.getAuthorities()));
                try {
                    draftReady.countDown();
                    draftStart.await(5, TimeUnit.SECONDS);
                    ObjectNode node = objectMapper.createObjectNode();
                    node.put("remarks", "Concurrent draft " + idx);
                    node.put("meetingDate", LocalDate.now().toString());
                    node.put("meetingTiming", "16:00:00");
                    return pcVerificationDraftService.saveLeadMeetingDraft(leadCode, node, pcUser.getEmployeeCode());
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }));
        }
        assertThat(draftReady.await(5, TimeUnit.SECONDS)).isTrue();
        draftStart.countDown();
        for (Future<PcVerificationDraftResponse<MeetingVerificationRequest>> future : draftFutures) {
            assertThat(future.get(15, TimeUnit.SECONDS).isHasDraft()).isTrue();
        }
        draftPool.shutdown();
        assertThat(pcVerificationDraftRepository.countByMeetingIdAndDraftState(leadMeeting.getId(), PcVerificationDraftState.ACTIVE))
                .isEqualTo(1);

        // Part B: 2 concurrent Lead final verify calls -> exactly 1 succeeds, 1 fails
        long verifiedBefore = getTlVerifiedMeetingsCount(tlAPrincipal);
        ExecutorService verifyPool = Executors.newFixedThreadPool(2);
        CountDownLatch verifyReady = new CountDownLatch(2);
        CountDownLatch verifyStart = new CountDownLatch(1);
        List<Future<Boolean>> verifyOutcomes = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            verifyOutcomes.add(verifyPool.submit((Callable<Boolean>) () -> {
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(pcPrincipal, pcPrincipal.getPassword(), pcPrincipal.getAuthorities()));
                try {
                    verifyReady.countDown();
                    verifyStart.await(5, TimeUnit.SECONDS);
                    pcVerificationDraftService.finalizeLeadMeetingVerify(leadCode, objectMapper.createObjectNode(), pcUser.getEmployeeCode());
                    return true;
                } catch (Exception ex) {
                    return false;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }));
        }
        assertThat(verifyReady.await(5, TimeUnit.SECONDS)).isTrue();
        verifyStart.countDown();
        int successes = 0;
        for (Future<Boolean> f : verifyOutcomes) {
            if (Boolean.TRUE.equals(f.get(15, TimeUnit.SECONDS))) {
                successes++;
            }
        }
        verifyPool.shutdown();
        assertThat(successes).isEqualTo(1);
        assertThat(getTlVerifiedMeetingsCount(tlAPrincipal)).isEqualTo(verifiedBefore + 1);
        assertThat(pcVerificationDraftRepository.countByMeetingIdAndDraftState(leadMeeting.getId(), PcVerificationDraftState.ACTIVE)).isEqualTo(0);

        // Part C: 2 concurrent Client Meeting final verify calls -> exactly 1 succeeds, 1 fails
        Client client = createTestClient(rmA);
        String clientCode = submitClientMeetingUpdate(client, rmAPrincipal, "SELF");
        ClientMeeting cm = clientMeetingRepository.findByMeetingCode(clientCode).orElseThrow();

        ExecutorService clientPool = Executors.newFixedThreadPool(2);
        CountDownLatch clientReady = new CountDownLatch(2);
        CountDownLatch clientStart = new CountDownLatch(1);
        int clientSuccess = 0;
        List<Future<Boolean>> clientBools = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            clientBools.add(clientPool.submit(() -> {
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(pcPrincipal, pcPrincipal.getPassword(), pcPrincipal.getAuthorities()));
                try {
                    clientReady.countDown();
                    clientStart.await(5, TimeUnit.SECONDS);
                    ObjectNode body = objectMapper.createObjectNode();
                    body.put("meetingTime", "17:00:00");
                    body.put("blueantAppUsed", "YES");
                    body.put("aloneWith", "SELF");
                    body.put("remarks", "Concurrent client verify");
                    ClientMeetingVerificationResponse res = pcVerificationDraftService.finalizeClientMeetingVerify(
                            clientCode, body, pcUser.getEmployeeCode());
                    return "VERIFIED".equals(res.getVerificationStatus());
                } catch (Exception ex) {
                    return false;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            }));
        }
        assertThat(clientReady.await(5, TimeUnit.SECONDS)).isTrue();
        clientStart.countDown();
        for (Future<Boolean> f : clientBools) {
            if (Boolean.TRUE.equals(f.get(15, TimeUnit.SECONDS))) {
                clientSuccess++;
            }
        }
        clientPool.shutdown();
        assertThat(clientSuccess).isEqualTo(1);
        ClientMeetingVerification finalVerif = clientMeetingVerificationRepository.findByClientMeetingIdAndIsCurrentTrue(cm.getId()).orElseThrow();
        assertThat(finalVerif.getVerificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    }

    @Test
    @DisplayName("Fix 1: businessGenerated=NO clears all dependent business fields (omitted, null, [] businessItems) without touching unrelated fields")
    void testClientMeeting_BusinessGeneratedNoCleanupAllVariants() throws Exception {
        // Variant A: YES -> NO with businessItems omitted (verifies investmentAmount, businessTypes, investmentType, businessItems all cleared)
        String codeOmitted = submitClientMeetingUpdate(createTestClient(rmA), rmAPrincipal, "SELF");
        ObjectNode seedA = objectMapper.createObjectNode();
        seedA.put("aloneWith", "SELF");
        seedA.put("blueantAppUsed", "YES");
        seedA.put("remarks", "Keep unrelated remarks A");
        seedA.put("businessGenerated", "YES");
        seedA.set("businessTypes", objectMapper.valueToTree(List.of("KYC")));
        seedA.put("investmentType", "KYC");
        seedA.put("investmentAmount", 7500);
        mockMvc.perform(post("/v1/client-meetings/verification/" + codeOmitted + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(seedA)))
                .andExpect(status().isOk());

        ObjectNode switchNoOmitted = objectMapper.createObjectNode();
        switchNoOmitted.put("businessGenerated", "NO");
        mockMvc.perform(post("/v1/client-meetings/verification/" + codeOmitted + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(switchNoOmitted)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.businessGenerated").value("NO"))
                .andExpect(jsonPath("$.data.draftData.businessItems").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.businessTypes").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.investmentType").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.investmentAmount").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.remarks").value("Keep unrelated remarks A"))
                .andExpect(jsonPath("$.data.draftData.blueantAppUsed").value("YES"));

        // Variant B: YES -> NO with businessItems explicitly null
        String codeNull = submitClientMeetingUpdate(createTestClient(rmA), rmAPrincipal, "SELF");
        ObjectNode seedB = objectMapper.createObjectNode();
        seedB.put("aloneWith", "SELF");
        seedB.put("blueantAppUsed", "YES");
        seedB.put("remarks", "Keep unrelated remarks B");
        seedB.put("businessGenerated", "YES");
        seedB.set("businessItems", objectMapper.valueToTree(List.of(
                ClientBusinessItemDto.builder().businessType("REDEEM").amount(new BigDecimal("12000")).build()
        )));
        seedB.put("investmentAmount", 12000);
        mockMvc.perform(post("/v1/client-meetings/verification/" + codeNull + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(seedB)))
                .andExpect(status().isOk());

        ObjectNode switchNoNull = objectMapper.createObjectNode();
        switchNoNull.put("businessGenerated", "NO");
        switchNoNull.putNull("businessItems");
        mockMvc.perform(post("/v1/client-meetings/verification/" + codeNull + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(switchNoNull)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.businessGenerated").value("NO"))
                .andExpect(jsonPath("$.data.draftData.businessItems").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.businessTypes").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.investmentType").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.investmentAmount").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.remarks").value("Keep unrelated remarks B"));

        // Variant C: YES -> NO with businessItems explicit [] clears stale investmentAmount & businessTypes, then verifies cleanly
        String codeEmpty = submitClientMeetingUpdate(createTestClient(rmA), rmAPrincipal, "SELF");
        ObjectNode seedC = objectMapper.createObjectNode();
        seedC.put("aloneWith", "SELF");
        seedC.put("blueantAppUsed", "NO");
        seedC.put("remarks", "Keep unrelated remarks C");
        seedC.put("businessGenerated", "YES");
        seedC.set("businessTypes", objectMapper.valueToTree(List.of("SIP_STP_START")));
        seedC.put("investmentAmount", 15000);
        mockMvc.perform(post("/v1/client-meetings/verification/" + codeEmpty + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(seedC)))
                .andExpect(status().isOk());

        ObjectNode switchNoEmpty = objectMapper.createObjectNode();
        switchNoEmpty.put("businessGenerated", "NO");
        switchNoEmpty.putArray("businessItems");
        mockMvc.perform(post("/v1/client-meetings/verification/" + codeEmpty + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(switchNoEmpty)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.businessGenerated").value("NO"))
                .andExpect(jsonPath("$.data.draftData.businessItems").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.businessTypes").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.investmentType").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.investmentAmount").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.remarks").value("Keep unrelated remarks C"));

        // Final verify supplying only meetingTime retains unrelated fields and commits NO with null business fields
        ObjectNode finalVerifyNo = objectMapper.createObjectNode();
        finalVerifyNo.put("meetingTime", "11:45:00");
        mockMvc.perform(post("/v1/client-meetings/verification/" + codeEmpty + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(finalVerifyNo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.businessGenerated").value("NO"))
                .andExpect(jsonPath("$.data.businessItems").isEmpty())
                .andExpect(jsonPath("$.data.investmentType").value(nullValue()))
                .andExpect(jsonPath("$.data.investmentAmount").value(nullValue()))
                .andExpect(jsonPath("$.data.remarks").value("Keep unrelated remarks C"));
    }

    @Test
    @DisplayName("Fix 2: businessTypes vs investmentType precedence, compatibility, conflict rollback, explicit null & full-payload regression")
    void testClientMeeting_BusinessTypesVsInvestmentTypePrecedenceAndCompatibility() throws Exception {
        // Case 5: Saved businessTypes followed by incompatible investmentType -> clears stale businessTypes; verifies with new investmentType
        String code5 = submitClientMeetingUpdate(createTestClient(rmA), rmAPrincipal, "SELF");
        ObjectNode draft5a = objectMapper.createObjectNode();
        draft5a.put("aloneWith", "SELF");
        draft5a.put("blueantAppUsed", "YES");
        draft5a.put("remarks", "Case 5");
        draft5a.put("businessGenerated", "YES");
        draft5a.set("businessTypes", objectMapper.valueToTree(List.of("KYC")));
        mockMvc.perform(post("/v1/client-meetings/verification/" + code5 + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft5a)))
                .andExpect(status().isOk());

        ObjectNode draft5b = objectMapper.createObjectNode();
        draft5b.put("investmentType", "REDEEM");
        draft5b.put("investmentAmount", 4000);
        mockMvc.perform(post("/v1/client-meetings/verification/" + code5 + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft5b)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.businessTypes").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.investmentType").value("REDEEM"));

        mockMvc.perform(post("/v1/client-meetings/verification/" + code5 + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"meetingTime\":\"12:15:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.businessItems.length()").value(1))
                .andExpect(jsonPath("$.data.businessItems[0].businessType").value("REDEEM"));

        // Case 6: Saved investmentType followed by incompatible businessTypes -> clears stale investmentType; compatible update retains partner
        String code6 = submitClientMeetingUpdate(createTestClient(rmA), rmAPrincipal, "SELF");
        ObjectNode draft6a = objectMapper.createObjectNode();
        draft6a.put("aloneWith", "SELF");
        draft6a.put("blueantAppUsed", "YES");
        draft6a.put("remarks", "Case 6");
        draft6a.put("businessGenerated", "YES");
        draft6a.put("investmentType", "KYC");
        mockMvc.perform(post("/v1/client-meetings/verification/" + code6 + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft6a)))
                .andExpect(status().isOk());

        // Compatible explicit businessTypes keeps compatible investmentType
        ObjectNode draft6Compat = objectMapper.createObjectNode();
        draft6Compat.set("businessTypes", objectMapper.valueToTree(List.of("KYC")));
        mockMvc.perform(post("/v1/client-meetings/verification/" + code6 + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft6Compat)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.investmentType").value("KYC"))
                .andExpect(jsonPath("$.data.draftData.businessTypes[0]").value("KYC"));

        // Incompatible explicit businessTypes clears stale investmentType
        ObjectNode draft6Incompat = objectMapper.createObjectNode();
        draft6Incompat.set("businessTypes", objectMapper.valueToTree(List.of("REDEEM")));
        mockMvc.perform(post("/v1/client-meetings/verification/" + code6 + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft6Incompat)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.investmentType").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.businessTypes[0]").value("REDEEM"));

        // Case 7: Both fields supplied together with compatible values (display alias vs canonical enum, different order)
        ObjectNode draft7CompatBoth = objectMapper.createObjectNode();
        draft7CompatBoth.set("businessTypes", objectMapper.valueToTree(List.of("KYC", "SIP STP Start")));
        draft7CompatBoth.put("investmentType", "SIP_STP_START, KYC");
        draft7CompatBoth.put("investmentAmount", 8000);
        mockMvc.perform(post("/v1/client-meetings/verification/" + code6 + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft7CompatBoth)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.businessTypes.length()").value(2))
                .andExpect(jsonPath("$.data.draftData.investmentType").value("SIP_STP_START, KYC"));

        // Case 8: Both fields supplied together with conflicting values -> 400 and rollback preserves existing ACTIVE draft
        ObjectNode draft8Conflict = objectMapper.createObjectNode();
        draft8Conflict.set("businessTypes", objectMapper.valueToTree(List.of("KYC")));
        draft8Conflict.put("investmentType", "REDEEM");
        mockMvc.perform(post("/v1/client-meetings/verification/" + code6 + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft8Conflict)))
                .andExpect(status().isBadRequest());

        ObjectNode verify8Conflict = objectMapper.createObjectNode();
        verify8Conflict.put("meetingTime", "13:00:00");
        verify8Conflict.set("businessTypes", objectMapper.valueToTree(List.of("KYC")));
        verify8Conflict.put("investmentType", "REDEEM");
        mockMvc.perform(post("/v1/client-meetings/verification/" + code6 + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(verify8Conflict)))
                .andExpect(status().isBadRequest());

        // Active draft on code6 remained preserved across both failed 400 requests
        mockMvc.perform(get("/v1/client-meetings/verification/" + code6 + "/draft")
                        .with(user(pcPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasDraft").value(true))
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.draftData.businessTypes.length()").value(2))
                .andExpect(jsonPath("$.data.draftData.investmentType").value("SIP_STP_START, KYC"));

        // Case 9: Explicit null clearing of businessTypes and investmentType
        ObjectNode draft9ClearNull = objectMapper.createObjectNode();
        draft9ClearNull.putNull("businessTypes");
        draft9ClearNull.putNull("investmentType");
        draft9ClearNull.putNull("investmentAmount");
        mockMvc.perform(post("/v1/client-meetings/verification/" + code6 + "/draft")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(draft9ClearNull)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftData.businessTypes").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.investmentType").value(nullValue()))
                .andExpect(jsonPath("$.data.draftData.investmentAmount").value(nullValue()));

        // Case 10: Existing full-payload Client verification without prior draft succeeds cleanly with compatible legacy fields
        String code10 = submitClientMeetingUpdate(createTestClient(rmA), rmAPrincipal, "SELF");
        ClientMeeting cm10 = clientMeetingRepository.findByMeetingCode(code10).orElseThrow();
        ObjectNode fullLegacyVerify = objectMapper.createObjectNode();
        fullLegacyVerify.put("meetingTime", "15:20:00");
        fullLegacyVerify.put("blueantAppUsed", "YES");
        fullLegacyVerify.put("aloneWith", "SELF");
        fullLegacyVerify.put("businessGenerated", "YES");
        fullLegacyVerify.set("businessTypes", objectMapper.valueToTree(List.of("SIP STP Start")));
        fullLegacyVerify.put("investmentType", "SIP STP Start");
        fullLegacyVerify.put("investmentAmount", 25000);
        fullLegacyVerify.put("remarks", "Full payload regression");
        mockMvc.perform(post("/v1/client-meetings/verification/" + code10 + "/verify")
                        .with(user(pcPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(fullLegacyVerify)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.businessItems.length()").value(1))
                .andExpect(jsonPath("$.data.businessItems[0].businessType").value("SIP_STP_START"));

        assertThat(pcVerificationDraftRepository.findByClientMeetingIdOrderByIdAsc(cm10.getId())).isEmpty();
    }
}
