package com.blueant_crm_erp.meeting.repository;

import com.blueant_crm_erp.meeting.entity.PcVerificationDraft;
import com.blueant_crm_erp.meeting.enums.PcVerificationDraftState;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PcVerificationDraftRepository extends JpaRepository<PcVerificationDraft, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM PcVerificationDraft d " +
           "WHERE d.activeLockKey = :activeLockKey " +
           "  AND d.deleted = false")
    Optional<PcVerificationDraft> findActiveByLockKeyForUpdate(@Param("activeLockKey") String activeLockKey);

    @Query("SELECT d FROM PcVerificationDraft d " +
           "WHERE d.activeLockKey = :activeLockKey " +
           "  AND d.deleted = false")
    Optional<PcVerificationDraft> findActiveByLockKey(@Param("activeLockKey") String activeLockKey);

    List<PcVerificationDraft> findByMeetingIdOrderByIdAsc(Long meetingId);

    List<PcVerificationDraft> findByClientMeetingIdOrderByIdAsc(Long clientMeetingId);

    long countByMeetingIdAndDraftState(Long meetingId, PcVerificationDraftState draftState);

    long countByClientMeetingIdAndDraftState(Long clientMeetingId, PcVerificationDraftState draftState);
}
