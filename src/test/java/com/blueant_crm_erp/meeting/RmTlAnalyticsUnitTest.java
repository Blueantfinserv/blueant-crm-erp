package com.blueant_crm_erp.meeting;

import com.blueant_crm_erp.bootstrap.constant.BootstrapConstants;
import com.blueant_crm_erp.client.enums.PcBusinessType;
import com.blueant_crm_erp.meeting.dto.request.RmTlAnalyticsRequest;
import com.blueant_crm_erp.meeting.repository.RmTlAnalyticsRepository;
import com.blueant_crm_erp.meeting.service.SalesHierarchyScopeResolver;
import com.blueant_crm_erp.meeting.service.SalesHierarchyScopeResolver.ResolvedHierarchyScope;
import com.blueant_crm_erp.meeting.service.impl.RmTlAnalyticsServiceImpl;
import com.blueant_crm_erp.user.dto.projection.HierarchyMemberProjection;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("RM_TL Analytics & Change of Broker Unit Tests")
class RmTlAnalyticsUnitTest {

    @Mock private SalesHierarchyScopeResolver scopeResolver;
    @Mock private RmTlAnalyticsRepository analyticsRepository;

    @Test
    @DisplayName("Decision C: CHANGE_OF_BROKER and legacy BROKER_CHANGE are monetary")
    void changeOfBrokerIsMonetary() {
        assertThat(PcBusinessType.CHANGE_OF_BROKER.isMonetary()).isTrue();
        assertThat(PcBusinessType.BROKER_CHANGE.isMonetary()).isTrue();
        assertThat(PcBusinessType.isMonetary("Change of Broker")).isTrue();
        assertThat(PcBusinessType.isMonetary("CHANGE_OF_BROKER")).isTrue();
        assertThat(PcBusinessType.isMonetary("BROKER_CHANGE")).isTrue();
        assertThat(PcBusinessType.isMonetary("KYC")).isFalse();
    }

    @Test
    @DisplayName("Atomic failure: repository exception propagates instead of returning partial totals")
    void repositoryFailurePropagatesAtomically() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-28T06:00:00Z"), ZoneId.of("Asia/Kolkata"));
        RmTlAnalyticsServiceImpl service = new RmTlAnalyticsServiceImpl(scopeResolver, analyticsRepository, fixedClock);

        HierarchyMemberProjection tl = new HierarchyMemberProjection(1L, "TL1", "RM", "TL", BootstrapConstants.ROLE_RM_TL, null);
        HierarchyMemberProjection rm = new HierarchyMemberProjection(2L, "RM1", "A", "RM", BootstrapConstants.ROLE_RELATIONSHIP_MANAGER, 1L);
        ResolvedHierarchyScope scope = new ResolvedHierarchyScope(
                tl, BootstrapConstants.ROLE_RM_TL,
                Set.of(1L, 2L), Set.of(1L, 2L),
                List.of(tl), List.of(tl),
                List.of(rm), List.of(rm),
                Map.of(1L, List.of(rm)),
                List.of(rm), List.of(rm),
                List.of(), List.of()
        );

        when(scopeResolver.resolveScope(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(scope);
        when(analyticsRepository.findAssignmentHistoryBaselineStats(any()))
                .thenReturn(new RmTlAnalyticsRepository.AssignmentHistoryBaselineStats(null, 0, 0, 0));
        when(analyticsRepository.aggregateMonthlyContactCoverage(any(), any(), any())).thenReturn(List.of());
        when(analyticsRepository.aggregateBusinessByMonthAndCategory(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("Simulated DB failure"));

        assertThatThrownBy(() -> service.getAnalytics(new RmTlAnalyticsRequest()))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Simulated DB failure");
    }

    @Test
    @DisplayName("Regression (MySQL 1271): aggregateConductedMeetingsMonthly normalizes charset & collation in both UNION ALL branches")
    void conductedMeetingsSqlNormalizesUnionCollations() {
        EntityManager entityManager = mock(EntityManager.class);
        Query query = mock(Query.class);
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(anyString(), any())).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());

        RmTlAnalyticsRepository repository = new RmTlAnalyticsRepository();
        ReflectionTestUtils.setField(repository, "entityManager", entityManager);

        repository.aggregateConductedMeetingsMonthly(
                Set.of(67L, 56L, 68L, 75L),
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 12, 28),
                List.of("PHYSICAL", "ONLINE", "PHONE")
        );

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(entityManager).createNativeQuery(sqlCaptor.capture());
        String sql = sqlCaptor.getValue();

        String[] parts = sql.split("UNION ALL");
        assertThat(parts).hasSize(2);
        for (String branch : parts) {
            assertThat(branch)
                    .contains("USING utf8mb4) COLLATE utf8mb4_unicode_ci AS month_key")
                    .contains("USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src")
                    .contains("USING utf8mb4) COLLATE utf8mb4_unicode_ci AS src_key");
        }
        assertThat(parts[0]).contains("FROM client_meetings cm");
        assertThat(parts[1]).contains("FROM meetings m").contains("m.status = 'ACTIVE'");
        assertThat(sql).contains("GROUP BY u.month_key").contains("ORDER BY u.month_key ASC");
    }
}
