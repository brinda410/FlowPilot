package com.flowpilot.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.flowpilot.model.OutboxEvent;

import jakarta.persistence.LockModeType;

@Repository
public interface OutboxEventRepository
        extends JpaRepository<OutboxEvent, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT e
        FROM OutboxEvent e
        WHERE
            (e.status = 'PENDING'
                AND e.nextAttemptAt <= :now)
            OR
            (e.status = 'PROCESSING'
                AND e.lockedUntil < :now)
        ORDER BY e.createdAt ASC
    """)
    List<OutboxEvent> findEventsToPublish(
            @Param("now") LocalDateTime now,
            Pageable pageable
    );

    long countByStatus(String status);
}
