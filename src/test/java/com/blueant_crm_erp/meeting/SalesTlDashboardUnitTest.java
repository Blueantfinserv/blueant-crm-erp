package com.blueant_crm_erp.meeting;

import com.blueant_crm_erp.lead.dto.request.TransferLeadRequest;
import com.blueant_crm_erp.lead.entity.Lead;
import com.blueant_crm_erp.lead.enums.DuplicateLeadStatus;
import com.blueant_crm_erp.lead.enums.LeadStage;
import com.blueant_crm_erp.lead.enums.LeadStatus;
import com.blueant_crm_erp.lead.mapper.LeadMapper;
import com.blueant_crm_erp.lead.repository.LeadRepository;
import com.blueant_crm_erp.lead.service.DuplicateTransferApprovalService;
import com.blueant_crm_erp.lead.service.LeadConversionHelper;
import com.blueant_crm_erp.lead.service.impl.LeadServiceImpl;
import com.blueant_crm_erp.lead.validator.LeadValidator;
import com.blueant_crm_erp.meeting.enums.MeetingMode;
import com.blueant_crm_erp.meeting.mapper.MeetingMapper;
import com.blueant_crm_erp.meeting.repository.MeetingRepository;
import com.blueant_crm_erp.meeting.specification.SalesDashboardCriteria;
import com.blueant_crm_erp.meeting.specification.SalesDashboardDateUtil;
import com.blueant_crm_erp.user.entity.User;
import com.blueant_crm_erp.user.repository.UserRepository;
import com.blueant_crm_erp.util.date.DateTimeUtil;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SalesTlDashboardUnitTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Test
    void dateTimeUtil_calendarWindowsAndOverdueCutoff_followIstRules() {
        // 2026-01-01T19:00:00Z == 2026-01-02 00:30:00 IST (already next calendar day in IST!)
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T19:00:00Z"), IST);
        LocalDate today = DateTimeUtil.today(clock);
        assertThat(today).isEqualTo(LocalDate.of(2026, 1, 2)); // Friday

        assertThat(DateTimeUtil.now(clock)).isEqualTo(LocalDateTime.of(2026, 1, 2, 0, 30));
        assertThat(DateTimeUtil.overdueCutoff15Days(today)).isEqualTo(LocalDate.of(2025, 12, 18));
        assertThat(DateTimeUtil.startOfWeekMonday(today)).isEqualTo(LocalDate.of(2025, 12, 29));
        assertThat(DateTimeUtil.endOfWeekSunday(today)).isEqualTo(LocalDate.of(2026, 1, 4));
        assertThat(DateTimeUtil.startOfLast30Days(today)).isEqualTo(LocalDate.of(2025, 12, 4));

        // Monday-to-Sunday exact edge cases
        LocalDate monday = LocalDate.of(2026, 12, 7);
        assertThat(DateTimeUtil.startOfWeekMonday(monday)).isEqualTo(monday);
        assertThat(DateTimeUtil.endOfWeekSunday(monday)).isEqualTo(LocalDate.of(2026, 12, 13));

        LocalDate sunday = LocalDate.of(2026, 12, 13);
        assertThat(DateTimeUtil.startOfWeekMonday(sunday)).isEqualTo(monday);
        assertThat(DateTimeUtil.endOfWeekSunday(sunday)).isEqualTo(sunday);

        // Year boundary 4-month trend: Jan 2026 -> [Oct 2025, Nov 2025, Dec 2025, Jan 2026]
        assertThat(DateTimeUtil.last4CalendarMonths(today)).containsExactly(
                YearMonth.of(2025, 10),
                YearMonth.of(2025, 11),
                YearMonth.of(2025, 12),
                YearMonth.of(2026, 1)
        );
    }

    @Test
    void salesDashboardCriteria_resolvesAllEligibleModesConsistently() {
        assertThat(SalesDashboardCriteria.resolveEligibleModes(null))
                .containsExactlyInAnyOrder(MeetingMode.PHYSICAL, MeetingMode.ONLINE, MeetingMode.PHONE);
        assertThat(SalesDashboardCriteria.resolveEligibleModeNames(null))
                .containsExactlyInAnyOrder("PHYSICAL", "ONLINE", "PHONE");
        assertThat(SalesDashboardCriteria.resolveEligibleModeNames(List.of(MeetingMode.ONLINE, MeetingMode.PHONE, MeetingMode.ONLINE)))
                .containsExactlyInAnyOrder("ONLINE", "PHONE");
        assertThat(SalesDashboardCriteria.resolveEligibleModeNames(Arrays.asList((MeetingMode) null)))
                .containsExactly("__NONE__");
    }

    @Test
    void leadConversionHelper_isIdempotentAndPreservesOriginalAttribution() {
        Clock firstClock = Clock.fixed(Instant.parse("2026-12-01T05:00:00Z"), IST);
        Clock laterClock = Clock.fixed(Instant.parse("2026-12-10T09:00:00Z"), IST);

        User sm1 = User.builder().employeeCode("SM_101").build();
        User sm2 = User.builder().employeeCode("SM_202").build();

        Lead lead = new Lead();
        lead.setLeadStatus(LeadStatus.WORK_IN_PROGRESS);
        lead.setAssignedSalesPerson(sm1);

        LeadConversionHelper helperFirst = new LeadConversionHelper(firstClock);
        helperFirst.markConvertedIfFirstTransition(lead, LeadStage.CLIENT_ONBOARDED, "Initial conversion");

        LocalDateTime firstConvertedAt = lead.getConvertedAt();
        assertThat(firstConvertedAt).isEqualTo(LocalDateTime.of(2026, 12, 1, 10, 30));
        assertThat(lead.getConvertedSalesPerson()).isSameAs(sm1);
        assertThat(lead.getLeadStatus()).isEqualTo(LeadStatus.CONVERTED);

        // Reassign later and re-run conversion path -> must NOT overwrite convertedAt or convertedSalesPerson
        lead.setAssignedSalesPerson(sm2);
        LeadConversionHelper helperLater = new LeadConversionHelper(laterClock);
        helperLater.markConvertedIfFirstTransition(lead, LeadStage.CLIENT_ONBOARDED, "Repeated save");

        assertThat(lead.getConvertedAt()).isEqualTo(firstConvertedAt);
        assertThat(lead.getConvertedSalesPerson()).isSameAs(sm1);

        // Legacy converted lead with null convertedAt must NOT have timestamp fabricated later
        Lead legacyConverted = new Lead();
        legacyConverted.setLeadStatus(LeadStatus.CONVERTED);
        legacyConverted.setAssignedSalesPerson(sm2);
        helperLater.markConvertedIfFirstTransition(legacyConverted, LeadStage.CLIENT_ONBOARDED, null);
        assertThat(legacyConverted.getConvertedAt()).isNull();
        assertThat(legacyConverted.getConvertedSalesPerson()).isNull();

        // Unassigned lead converting -> convertedSalesPerson remains null
        Lead unassigned = new Lead();
        unassigned.setLeadStatus(LeadStatus.NEW);
        helperFirst.markConvertedIfFirstTransition(unassigned, LeadStage.CLIENT_ONBOARDED, null);
        assertThat(unassigned.getConvertedAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 10, 30));
        assertThat(unassigned.getConvertedSalesPerson()).isNull();
    }

    @Test
    void leadServiceTransferLead_preservesOriginalConversionTimestampAndAttribution() {
        LeadRepository leadRepository = mock(LeadRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadValidator leadValidator = mock(LeadValidator.class);
        DuplicateTransferApprovalService approvalService = mock(DuplicateTransferApprovalService.class);
        MeetingRepository meetingRepository = mock(MeetingRepository.class);
        MeetingMapper meetingMapper = mock(MeetingMapper.class);
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        LeadConversionHelper conversionHelper = new LeadConversionHelper(
                Clock.fixed(Instant.parse("2026-12-01T05:00:00Z"), IST));

        User smA = User.builder().employeeCode("SM_A").build();
        User smB = User.builder().employeeCode("SM_B").build();
        LocalDateTime convTime = LocalDateTime.of(2026, 12, 1, 10, 30);

        Lead lead = Lead.builder()
                .uniqueLeadId("uid-123")
                .leadStatus(LeadStatus.CONVERTED)
                .leadStage(LeadStage.INVESTMENT_CONFIRMED)
                .duplicateLeadStatus(DuplicateLeadStatus.ORIGINAL)
                .assignedSalesPerson(smA)
                .convertedAt(convTime)
                .convertedSalesPerson(smA)
                .build();

        when(leadRepository.findById(10L)).thenReturn(Optional.of(lead));
        when(approvalService.isTransferApproved("uid-123")).thenReturn(true);
        when(userRepository.findById(20L)).thenReturn(Optional.of(smB));
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));

        LeadServiceImpl service = new LeadServiceImpl(
                leadRepository, userRepository, leadMapper, leadValidator, approvalService,
                meetingRepository, meetingMapper, eventPublisher, null, conversionHelper);

        TransferLeadRequest req = new TransferLeadRequest();
        req.setLeadId(10L);
        req.setNewAssignedUserId(20L);

        service.transferLead(req, "admin@blueant.com");

        assertThat(lead.getLeadStatus()).isEqualTo(LeadStatus.TRANSFERRED);
        assertThat(lead.getAssignedSalesPerson()).isSameAs(smB);
        assertThat(lead.getConvertedAt()).isEqualTo(convTime);
        assertThat(lead.getConvertedSalesPerson()).isSameAs(smA);
    }

    @Test
    void dateTimeUtil_previousWeekAndCalendarWeeksFromNov1_handlePartialWeeksAndIstBoundaries() {
        LocalDate midWeek = LocalDate.of(2026, 11, 18); // Wednesday
        assertThat(SalesDashboardDateUtil.previousWeekMonday(midWeek)).isEqualTo(LocalDate.of(2026, 11, 9));
        assertThat(SalesDashboardDateUtil.previousWeekSunday(midWeek)).isEqualTo(LocalDate.of(2026, 11, 15));

        LocalDate nov1 = SalesDashboardCriteria.WEEKLY_TREND_START_DATE; // 2026-11-01 (Sunday)
        assertThat(SalesDashboardDateUtil.calendarWeeksFrom(nov1, LocalDate.of(2026, 10, 31))).isEmpty();

        List<SalesDashboardDateUtil.WeekWindow> windows = SalesDashboardDateUtil.calendarWeeksFrom(nov1, midWeek);
        assertThat(windows).hasSize(4);
        // Week 1: partial single Sunday 2026-11-01..2026-11-01
        assertThat(windows.get(0).weekStart()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(windows.get(0).weekEnd()).isEqualTo(LocalDate.of(2026, 11, 1));
        // Week 2: full Mon-Sun 2026-11-02..2026-11-08
        assertThat(windows.get(1).weekStart()).isEqualTo(LocalDate.of(2026, 11, 2));
        assertThat(windows.get(1).weekEnd()).isEqualTo(LocalDate.of(2026, 11, 8));
        // Week 3: full Mon-Sun 2026-11-09..2026-11-15
        assertThat(windows.get(2).weekStart()).isEqualTo(LocalDate.of(2026, 11, 9));
        assertThat(windows.get(2).weekEnd()).isEqualTo(LocalDate.of(2026, 11, 15));
        // Week 4: partial current week 2026-11-16..2026-11-18
        assertThat(windows.get(3).weekStart()).isEqualTo(LocalDate.of(2026, 11, 16));
        assertThat(windows.get(3).weekEnd()).isEqualTo(LocalDate.of(2026, 11, 18));
    }

    @Test
    void salesDashboardDateUtil_dynamicNotMetAndLast2MonthsWindows_areExactInclusiveBounds() {
        LocalDate today = LocalDate.of(2026, 12, 26);

        assertThat(SalesDashboardCriteria.resolveNotMetWeeks(null)).isEqualTo(8);
        assertThat(SalesDashboardCriteria.resolveNotMetWeeks(4)).isEqualTo(4);
        assertThat(SalesDashboardCriteria.resolveNotMetWeeks(104)).isEqualTo(104);
        assertThatThrownBy(() -> SalesDashboardCriteria.resolveNotMetWeeks(0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SalesDashboardCriteria.resolveNotMetWeeks(105))
                .isInstanceOf(IllegalArgumentException.class);

        // 4w=28d (today - 27), 8w=56d (today - 55), 12w=84d (today - 83), 16w=112d (today - 111)
        assertThat(SalesDashboardDateUtil.notMetFromDate(today, 4)).isEqualTo(today.minusDays(27));
        assertThat(SalesDashboardDateUtil.notMetFromDate(today, 8)).isEqualTo(today.minusDays(55));
        assertThat(SalesDashboardDateUtil.notMetFromDate(today, 12)).isEqualTo(today.minusDays(83));
        assertThat(SalesDashboardDateUtil.notMetFromDate(today, 16)).isEqualTo(today.minusDays(111));
        assertThat(SalesDashboardDateUtil.last2MonthsStartDate(today)).isEqualTo(LocalDate.of(2026, 11, 1));
    }
}
