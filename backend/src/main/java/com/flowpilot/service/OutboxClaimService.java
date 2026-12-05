package com.flowpilot.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.flowpilot.model.OutboxEvent;
import com.flowpilot.repository.OutboxEventRepository;

@Service
public class OutboxClaimService {

    private final OutboxEventRepository repository;

    public OutboxClaimService(OutboxEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public List<OutboxEvent> claimEvents() {

        List<OutboxEvent> events =
                repository.findEventsToPublish(
                        LocalDateTime.now(),
                        PageRequest.of(0, 20));

        for (OutboxEvent event : events) {
            event.markProcessing(60);
        }

        return events;
    }
}