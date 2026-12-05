package com.flowpilot.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.flowpilot.model.OutboxEvent;
import com.flowpilot.repository.OutboxEventRepository;

@Service
public class OutboxStatusService {

    private final OutboxEventRepository repository;

    public OutboxStatusService(OutboxEventRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void markPublished(UUID eventId) {
        OutboxEvent event = repository.findById(eventId)
                .orElseThrow(() -> new IllegalStateException(
                        "Outbox event not found: " + eventId));

        event.markPublished();
    }

    @Transactional
    public void markFailed(UUID eventId, String errorMessage) {
        OutboxEvent event = repository.findById(eventId)
                .orElseThrow(() -> new IllegalStateException(
                        "Outbox event not found: " + eventId));

        event.markFailed(errorMessage);
    }
}