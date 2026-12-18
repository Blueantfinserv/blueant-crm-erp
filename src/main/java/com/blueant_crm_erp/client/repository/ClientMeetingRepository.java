package com.blueant_crm_erp.client.repository;

import com.blueant_crm_erp.client.entity.ClientMeeting;
import com.blueant_crm_erp.client.repository.projection.ClientLatestMeetingProjection;
import com.blueant_crm_erp.client.repository.projection.ClientMeetingCountProjection;
import com.blueant_crm_erp.meeting.enums.MeetingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ClientMeetingRepository extends JpaRepository<ClientMeeting, Long>, JpaSpecificationExecutor<ClientMeeting> {

    Optional<ClientMeeting> findByMeetingCode(String meetingCode);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM ClientMeeting m WHERE m.meetingCode = :meetingCode")
    Optional<ClientMeeting> findByMeetingCodeForUpdate(@Param("meetingCode") String meetingCode);

    Optional<ClientMeeting> findByMeetingCodeAndAssignedEmployeeId(String meetingCode, Long assignedEmployeeId);

    boolean existsByMeetingCode(String meetingCode);

    boolean existsByClientIdAndMeetingStatus(Long clientId, MeetingStatus meetingStatus);

    long countByClientIdAndMeetingStatus(Long clientId, MeetingStatus meetingStatus);

    java.util.List<ClientMeeting> findByClientIdInAndMeetingStatus(java.util.List<Long> clientIds, MeetingStatus meetingStatus);

    Optional<ClientMeeting> findTopByClientIdOrderByMeetingNumberDesc(Long clientId);

    Optional<ClientMeeting> findTopByClientIdAndMeetingStatusOrderByMeetingNumberDesc(Long clientId, MeetingStatus meetingStatus);

    Page<ClientMeeting> findByAssignedEmployeeId(Long employeeId, Pageable pageable);

    Page<ClientMeeting> findByAssignedEmployeeIdAndMeetingStatus(Long employeeId, MeetingStatus status, Pageable pageable);

    Page<ClientMeeting> findByClientId(Long clientId, Pageable pageable);

    @Query("SELECT MAX(CAST(SUBSTRING(m.meetingCode, 13) AS long)) FROM ClientMeeting m WHERE m.meetingCode LIKE 'BA-CLM-%'")
    Long findMaxClientMeetingCodeSequence();

    @Query("SELECT COUNT(m) > 0 FROM ClientMeeting m WHERE m.client.id = :clientId AND m.verifiedByPc = true AND UPPER(m.businessGenerated) = 'YES'")
    boolean hasVerifiedBusinessGeneratedMeeting(@org.springframework.data.repository.query.Param("clientId") Long clientId);

    @Query("SELECT m FROM ClientMeeting m " +
           "WHERE m.client.id IN :clientIds " +
           "  AND m.meetingStatus = :meetingStatus " +
           "  AND m.deleted = false")
    List<ClientMeeting> findActiveScheduledMeetings(
            @Param("clientIds") Collection<Long> clientIds,
            @Param("meetingStatus") MeetingStatus meetingStatus);

    @Query("SELECT m.client.id AS clientId, COUNT(m) AS totalCount " +
           "FROM ClientMeeting m " +
           "WHERE m.client.id IN :clientIds " +
           "  AND m.deleted = false " +
           "GROUP BY m.client.id")
    List<ClientMeetingCountProjection> countTotalMeetingsByClientIds(
            @Param("clientIds") Collection<Long> clientIds);

    @Query(value = "SELECT " +
                   "    cm.client_id AS clientId, " +
                   "    cm.meeting_date AS meetingDate, " +
                   "    cm.remarks AS remarks, " +
                   "    cm.next_plan_date AS nextPlanDate " +
                   "FROM (" +
                   "    SELECT " +
                   "        id, " +
                   "        ROW_NUMBER() OVER (" +
                   "            PARTITION BY client_id " +
                   "            ORDER BY meeting_sequence DESC, id DESC" +
                   "        ) AS rn " +
                   "    FROM client_meetings " +
                   "    WHERE client_id IN (:clientIds) " +
                   "      AND meeting_status IN ('COMPLETED', 'NOT_CONDUCTED') " +
                   "      AND is_deleted = 0" +
                   ") ranked " +
                   "JOIN client_meetings cm ON cm.id = ranked.id " +
                   "WHERE ranked.rn = 1",
           nativeQuery = true)
    List<ClientLatestMeetingProjection> findLatestSubmittedMeetingsByClientIds(
            @Param("clientIds") Collection<Long> clientIds);
}
